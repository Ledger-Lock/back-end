package tech.eyadsharkawy.ledgerlock.integration.mock;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.annotation.PreDestroy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;

@Hidden
@RestController
@RequestMapping("/mock/topupnet")
@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")
class MockTopUpNetController {

  private static final Logger log = LoggerFactory.getLogger(MockTopUpNetController.class);
  private static final String CODE = "TOPUPNET";
  private static final String KEY_STATUS = "status";
  private static final String KEY_TOPUP_ID = "topup_id";

  private final MockBillerControl control;
  private final long callbackDelayMs;
  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
  private final RestClient http = RestClient.create();
  private final Map<String, Map<String, Object>> topups = new ConcurrentHashMap<>();
  private final AtomicLong ids = new AtomicLong();

  MockTopUpNetController(
      MockBillerControl control,
      @Value("${ledgerlock.mock.topup-callback-delay-ms:300}") long callbackDelayMs) {
    this.control = control;
    this.callbackDelayMs = callbackDelayMs;
  }

  @PostMapping("/v1/topups")
  ResponseEntity<Map<String, Object>> topup(@RequestBody Map<String, Object> body) {
    String reference = (String) body.get("reference");
    Map<String, Object> existing = topups.get(reference);
    if (existing != null) {
      return ResponseEntity.status(HttpStatus.ACCEPTED)
          .body(Map.of(KEY_STATUS, "accepted", KEY_TOPUP_ID, existing.get(KEY_TOPUP_ID)));
    }

    final Behavior behavior = control.apply(CODE);
    String topupId = "TU-" + ids.incrementAndGet();
    Map<String, Object> state = new ConcurrentHashMap<>();
    state.put(KEY_TOPUP_ID, topupId);
    state.put(KEY_STATUS, "pending");
    topups.put(reference, state);

    String callbackUrl = (String) body.get("callback_url");
    scheduler.schedule(
        () -> dispatchCallback(behavior, reference, callbackUrl, topupId, state),
        callbackDelayMs,
        TimeUnit.MILLISECONDS);

    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(Map.of(KEY_STATUS, "accepted", KEY_TOPUP_ID, topupId));
  }

  @GetMapping("/v1/topups/{reference}")
  ResponseEntity<Map<String, Object>> status(@PathVariable String reference) {
    Map<String, Object> state = topups.get(reference);
    if (state == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "NOT_FOUND"));
    }
    return ResponseEntity.ok(
        Map.of(KEY_STATUS, state.get(KEY_STATUS), KEY_TOPUP_ID, state.get(KEY_TOPUP_ID)));
  }

  private void dispatchCallback(
      Behavior behavior,
      String reference,
      String callbackUrl,
      String topupId,
      Map<String, Object> state) {
    boolean failed = behavior.refuse();
    String terminalStatus = failed ? "failed" : "success";
    state.put(KEY_STATUS, terminalStatus);
    Map<String, Object> callback = new LinkedHashMap<>();
    callback.put("reference", reference);
    callback.put(KEY_STATUS, terminalStatus);
    callback.put(KEY_TOPUP_ID, topupId);
    if (failed) {
      callback.put(
          "error_code", behavior.errorCode() != null ? behavior.errorCode() : "TU-DECLINED");
      callback.put("message", "Top-up declined");
    }
    sendCallback(callbackUrl, callback);
    if (behavior.duplicateCallback()) {
      sendCallback(callbackUrl, callback);
    }
  }

  private void sendCallback(String url, Map<String, Object> payload) {
    try {
      http.post()
          .uri(url)
          .contentType(MediaType.APPLICATION_JSON)
          .body(payload)
          .retrieve()
          .toBodilessEntity();
    } catch (Exception ex) {
      log.warn("Mock TopUpNet callback failed: {}", ex.getMessage());
    }
  }

  @PreDestroy
  void stop() {
    scheduler.shutdownNow();
  }
}
