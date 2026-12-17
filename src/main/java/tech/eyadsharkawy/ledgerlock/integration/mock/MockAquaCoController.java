package tech.eyadsharkawy.ledgerlock.integration.mock;

import static tech.eyadsharkawy.ledgerlock.integration.aquaco.SoapXml.el;
import static tech.eyadsharkawy.ledgerlock.integration.aquaco.SoapXml.envelope;

import io.swagger.v3.oas.annotations.Hidden;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.w3c.dom.Document;
import tech.eyadsharkawy.ledgerlock.integration.aquaco.SoapXml;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;

@Hidden
@RestController
@RequestMapping("/mock/aquaco")
@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")
class MockAquaCoController {

  private static final String CODE = "AQUACO";
  private static final BigDecimal BILL = new BigDecimal("120.50");

  private final MockBillerControl control;
  private final Map<String, String> payments = new ConcurrentHashMap<>();
  private final AtomicLong txn = new AtomicLong();

  MockAquaCoController(MockBillerControl control) {
    this.control = control;
  }

  @PostMapping(value = "/soap", produces = MediaType.TEXT_XML_VALUE)
  ResponseEntity<String> soap(@RequestBody String xml) {
    Document doc = SoapXml.parse(xml);

    if (SoapXml.has(doc, "BillInquiryRequest")) {
      return handleBillInquiry(doc);
    }
    if (SoapXml.has(doc, "PaymentRequest")) {
      return handlePayment(doc);
    }
    if (SoapXml.has(doc, "PaymentStatusRequest")) {
      return handlePaymentStatus(doc);
    }
    return fault("AQ-400", "Unknown operation");
  }

  private ResponseEntity<String> handleBillInquiry(Document doc) {
    control.apply(CODE);
    String cust = SoapXml.text(doc, "CustNo");
    if (cust == null || cust.endsWith("0000")) {
      return fault("AQ-101", "Customer not found");
    }
    return ok(
        envelope(
            "<aq:BillInquiryResponse>"
                + el("CustNo", cust)
                + el("CustName", "Ahmed Ali")
                + el("AmountDue", "120.50")
                + el("BillNo", "AQ-" + cust)
                + "</aq:BillInquiryResponse>"));
  }

  private ResponseEntity<String> handlePayment(Document doc) {
    Behavior behavior = control.apply(CODE);
    if (behavior.refuse()) {
      String code = behavior.errorCode() != null ? behavior.errorCode() : "AQ-103";
      return fault(code, "Payment refused");
    }
    BigDecimal amount = new BigDecimal(SoapXml.text(doc, "Amount"));
    if (amount.compareTo(BILL) > 0) {
      return fault("AQ-102", "Amount exceeds bill");
    }
    String id =
        payments.computeIfAbsent(
            SoapXml.text(doc, "TxnRef"), ignored -> "AQ-TX-" + txn.incrementAndGet());
    return ok(
        envelope(
            "<aq:PaymentResponse>"
                + el("ResultCode", "00")
                + el("AquaTxnId", id)
                + "</aq:PaymentResponse>"));
  }

  private ResponseEntity<String> handlePaymentStatus(Document doc) {
    String id = payments.get(SoapXml.text(doc, "TxnRef"));
    return ok(
        envelope(
            "<aq:PaymentStatusResponse>"
                + el("ResultCode", id != null ? "00" : "NF")
                + (id != null ? el("AquaTxnId", id) : "")
                + "</aq:PaymentStatusResponse>"));
  }

  private static ResponseEntity<String> ok(String body) {
    return ResponseEntity.ok(body);
  }

  private static ResponseEntity<String> fault(String code, String message) {
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .contentType(MediaType.TEXT_XML)
        .body(
            envelope(
                "<soap:Fault><faultcode>"
                    + code
                    + "</faultcode><faultstring>"
                    + message
                    + "</faultstring></soap:Fault>"));
  }
}
