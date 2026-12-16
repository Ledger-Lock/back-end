package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;

abstract class ElectroCoContractTest extends AbstractMockServerTest {

  private static final String ELECTROCO = "ELECTROCO";
  private static final String ELECTRICITY = "ELECTRICITY";
  private static final Map<String, String> METER = Map.of("meterNumber", "12345678");

  private BillerPaymentRequest payment(String ref) {
    return new BillerPaymentRequest(ref, ELECTROCO, ELECTRICITY, METER, new BigDecimal("350.00"));
  }

  @Test
  void inquiryReturnsAmountInPounds() {
    InquiryResult result = integration.inquire(new InquiryRequest(ELECTROCO, ELECTRICITY, METER));
    assertThat(result.amountDue()).isEqualByComparingTo("350.00");
    assertThat(result.currency()).isEqualTo("EGP");
    assertThat(result.customerName()).isEqualTo("Sara Ahmed");
  }

  @Test
  void inquiryForMeterWithoutBillIsRejected() {
    var request = new InquiryRequest(ELECTROCO, ELECTRICITY, Map.of("meterNumber", "12340000"));
    assertThatThrownBy(() -> integration.inquire(request))
        .isInstanceOfSatisfying(
            BillerRejectedException.class,
            ex -> assertThat(ex.errorCode()).isEqualTo("BILL_NOT_FOUND"));
  }

  @Test
  void paymentIsConfirmed() {
    BillerPaymentResult result = integration.pay(payment(newReference()));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.CONFIRMED);
    assertThat(result.billerReference()).startsWith("EL-TX-");
  }

  @Test
  void sameReferenceTwiceGivesTheSameBillerTransaction() {
    String ref = newReference();
    BillerPaymentResult first = integration.pay(payment(ref));
    BillerPaymentResult second = integration.pay(payment(ref));
    assertThat(second.billerReference()).isEqualTo(first.billerReference());
  }

  @Test
  void refusalIsReportedWithTheBillerCode() {
    control.set(ELECTROCO, new Behavior(0, true, "EL-FUNDS", false));
    BillerPaymentResult result = integration.pay(payment(newReference()));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.REFUSED);
    assertThat(result.errorCode()).isEqualTo("EL-FUNDS");
  }

  @Test
  void slowBillerMakesPaymentUnknownAndItCanBeRequeried() {
    control.set(ELECTROCO, new Behavior(2500, false, null, false));
    String ref = newReference();

    BillerPaymentResult result = integration.pay(payment(ref));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.UNKNOWN);
    assertThat(result.errorCode()).isEqualTo("TIMEOUT");

    control.reset();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () ->
                assertThat(integration.queryStatus(ELECTROCO, ref).status())
                    .isEqualTo(BillerPaymentStatus.CONFIRMED));
  }

  @Test
  void paymentOutsideServiceLimitsIsRejectedBeforeCallingTheBiller() {
    var tooBig =
        new BillerPaymentRequest(
            newReference(), ELECTROCO, ELECTRICITY, METER, new BigDecimal("10000.01"));
    assertThatThrownBy(() -> integration.pay(tooBig)).isInstanceOf(BillerValidationException.class);
  }
}
