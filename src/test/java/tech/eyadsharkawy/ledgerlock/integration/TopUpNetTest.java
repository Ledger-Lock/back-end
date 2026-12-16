package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService.CallbackRecord;

class TopUpNetTest extends AbstractV1MockServerTest {

  private static final String TOPUPNET = "TOPUPNET";

  @Autowired private TopUpNetCallbackService callbackService;

  private BillerPaymentRequest topup(String ref) {
    return new BillerPaymentRequest(
        ref,
        TOPUPNET,
        "MOBILE_TOPUP",
        Map.of("phoneNumber", "01012345678"),
        new BigDecimal("50.00"));
  }

  @Test
  void acceptedIsPendingThenTheCallbackConfirms() {
    String ref = newReference();
    BillerPaymentResult result = integration.pay(topup(ref));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.PENDING);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              var list = events.forReference(ref);
              assertThat(list).hasSize(1);
              assertThat(list.getFirst().status()).isEqualTo(BillerPaymentStatus.CONFIRMED);
              assertThat(list.getFirst().source()).isEqualTo("CALLBACK");
            });
  }

  @Test
  void failedCallbackBecomesARefusalEvent() {
    control.set(TOPUPNET, new Behavior(0, true, "TU-NO-BALANCE", false));
    String ref = newReference();
    integration.pay(topup(ref));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              var list = events.forReference(ref);
              assertThat(list).hasSize(1);
              assertThat(list.getFirst().status()).isEqualTo(BillerPaymentStatus.REFUSED);
              assertThat(list.getFirst().errorCode()).isEqualTo("TU-NO-BALANCE");
            });
  }

  @Test
  void duplicateCallbackCompletesOnceAndTheSecondIsLogged() {
    control.set(TOPUPNET, new Behavior(0, false, null, true));
    String ref = newReference();
    integration.pay(topup(ref));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(callbackService.findByReference(ref)).hasSize(2));
    assertThat(events.forReference(ref)).hasSize(1);
    assertThat(callbackService.findByReference(ref))
        .filteredOn(CallbackRecord::duplicate)
        .hasSize(1);
  }

  @Test
  void statusQueryReportsTheFinalState() {
    String ref = newReference();
    integration.pay(topup(ref));
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(integration.queryStatus(TOPUPNET, ref).status())
                    .isEqualTo(BillerPaymentStatus.CONFIRMED));
  }
}
