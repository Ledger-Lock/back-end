package tech.eyadsharkawy.ledgerlock.integration.mock;

import io.swagger.v3.oas.annotations.Hidden;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.integration.BillersProperties;
import tech.eyadsharkawy.ledgerlock.integration.electroco.HmacSigner;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Hidden
@RestController
@RequestMapping("/mock/electroco")
@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")
class MockElectroCoController {

  private static final String CODE = "ELECTROCO";
  private static final BigDecimal BILL = new BigDecimal("350.00");
  private static final String KEY_ERROR = "error";
  private static final String KEY_STATUS = "status";
  private static final String KEY_RESULT = "result";
  private static final String HEADER_TIMESTAMP = "X-Timestamp";
  private static final String HEADER_SIGNATURE = "X-Signature";

  private final MockBillerControl control;
  private final ObjectMapper mapper;
  private final String hmacKey;
  private final Map<String, String> payments = new ConcurrentHashMap<>();
  private final AtomicLong txn = new AtomicLong();

  MockElectroCoController(MockBillerControl control, ObjectMapper mapper, BillersProperties props) {
    this.control = control;
    this.mapper = mapper;
    this.hmacKey = props.electroco().hmacKey();
  }

  private static boolean hasBill(String meter) {
    return meter != null && !meter.endsWith("0000");
  }

  @PostMapping("/v1/inquiry")
  ResponseEntity<Map<String, Object>> inquiryV1(@RequestBody Map<String, Object> body) {
    control.apply(CODE);
    String meter = (String) body.get("meterNumber");
    if (!hasBill(meter)) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(KEY_ERROR, "NO_BILL"));
    }
    return ResponseEntity.ok(
        Map.of(
            "meterNumber",
            meter,
            "customerName",
            "Sara Ahmed",
            "amountDue",
            BILL,
            "billId",
            "EL-" + meter));
  }

  @PostMapping("/v1/payment")
  Map<String, Object> payV1(@RequestBody Map<String, Object> body) {
    Behavior behavior = control.apply(CODE);
    if (behavior.refuse()) {
      return rejectedV1(behavior);
    }
    String id =
        payments.computeIfAbsent(
            (String) body.get("reference"), ignored -> "EL-TX-" + txn.incrementAndGet());
    return Map.of(KEY_STATUS, "PAID", "transactionId", id);
  }

  @GetMapping("/v1/payment/{reference}")
  ResponseEntity<Map<String, Object>> queryV1(@PathVariable String reference) {
    String id = payments.get(reference);
    if (id == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(KEY_ERROR, "NOT_FOUND"));
    }
    return ResponseEntity.ok(Map.of(KEY_STATUS, "PAID", "transactionId", id));
  }

  private static Map<String, Object> rejectedV1(Behavior behavior) {
    String errorCode = behavior.errorCode() != null ? behavior.errorCode() : "EL-REJECTED";
    return Map.of(KEY_STATUS, "REJECTED", "errorCode", errorCode, "message", "Payment rejected");
  }

  @PostMapping("/v2/inquiry")
  ResponseEntity<Map<String, Object>> inquiryV2(
      @RequestBody String raw,
      @RequestHeader(value = HEADER_TIMESTAMP, required = false) String ts,
      @RequestHeader(value = HEADER_SIGNATURE, required = false) String sig) {
    if (!HmacSigner.verify(hmacKey, ts + "." + raw, sig)) {
      return badSignature();
    }
    control.apply(CODE);
    String meter = mapper.readTree(raw).path("meter_no").asString();
    if (!hasBill(meter)) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(KEY_ERROR, "NO_BILL"));
    }
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("meter_no", meter);
    out.put("customer_name", "Sara Ahmed");
    out.put("amount_piasters", 35000L);
    out.put("bill_id", "EL-" + meter);
    return ResponseEntity.ok(out);
  }

  @PostMapping("/v2/payments")
  ResponseEntity<Map<String, Object>> payV2(
      @RequestBody String raw,
      @RequestHeader(value = HEADER_TIMESTAMP, required = false) String ts,
      @RequestHeader(value = HEADER_SIGNATURE, required = false) String sig) {
    if (!HmacSigner.verify(hmacKey, ts + "." + raw, sig)) {
      return badSignature();
    }
    Behavior behavior = control.apply(CODE);
    if (behavior.refuse()) {
      String errorCode = behavior.errorCode() != null ? behavior.errorCode() : "EL-REJECTED";
      return ResponseEntity.ok(
          Map.of(KEY_RESULT, "DECLINED", "error_code", errorCode, "error_msg", "Payment declined"));
    }
    JsonNode json = mapper.readTree(raw);
    String id =
        payments.computeIfAbsent(
            json.path("ref").asString(), ignored -> "EL-TX-" + txn.incrementAndGet());
    return ResponseEntity.ok(Map.of(KEY_RESULT, "SUCCESS", "txn_id", id));
  }

  @GetMapping("/v2/payments/{reference}")
  ResponseEntity<Map<String, Object>> queryV2(
      @PathVariable String reference,
      @RequestHeader(value = HEADER_TIMESTAMP, required = false) String ts,
      @RequestHeader(value = HEADER_SIGNATURE, required = false) String sig) {
    if (!HmacSigner.verify(hmacKey, ts + "./v2/payments/" + reference, sig)) {
      return badSignature();
    }
    String id = payments.get(reference);
    if (id == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(KEY_ERROR, "NOT_FOUND"));
    }
    return ResponseEntity.ok(Map.of(KEY_RESULT, "SUCCESS", "txn_id", id));
  }

  private static ResponseEntity<Map<String, Object>> badSignature() {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(Map.of(KEY_ERROR, "INVALID_SIGNATURE"));
  }
}
