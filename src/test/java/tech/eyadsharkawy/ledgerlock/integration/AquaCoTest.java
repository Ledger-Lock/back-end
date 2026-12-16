package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;

class AquaCoTest extends AbstractV1MockServerTest {

  private static final String AQUACO = "AQUACO";
  private static final String WATER = "WATER";
  private static final Map<String, String> CUSTOMER = Map.of("customerNumber", "55555555");

  private BillerPaymentRequest payment(String ref, String amount) {
    return new BillerPaymentRequest(ref, AQUACO, WATER, CUSTOMER, new BigDecimal(amount));
  }

  @Test
  void inquiryParsesTheXmlAnswer() {
    InquiryResult result = integration.inquire(new InquiryRequest(AQUACO, WATER, CUSTOMER));
    assertThat(result.amountDue()).isEqualByComparingTo("120.50");
    assertThat(result.billReference()).isEqualTo("AQ-55555555");
  }

  @Test
  void unknownCustomerGivesAClearRejection() {
    var request = new InquiryRequest(AQUACO, WATER, Map.of("customerNumber", "55550000"));
    assertThatThrownBy(() -> integration.inquire(request))
        .isInstanceOfSatisfying(
            BillerRejectedException.class,
            ex -> {
              assertThat(ex.errorCode()).isEqualTo("AQ-101");
              assertThat(ex.getMessage()).contains("not found");
            });
  }

  @Test
  void paymentOfTheBillAmountIsConfirmed() {
    BillerPaymentResult result = integration.pay(payment(newReference(), "120.50"));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.CONFIRMED);
    assertThat(result.billerReference()).startsWith("AQ-TX-");
  }

  @Test
  void paymentAboveTheBillIsRefusedWithAClearReason() {
    BillerPaymentResult result = integration.pay(payment(newReference(), "500.00"));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.REFUSED);
    assertThat(result.errorCode()).isEqualTo("AQ-102");
    assertThat(result.message()).contains("higher than the bill");
  }

  @Test
  void slowAquaCoInsideTheTimeoutStillWorks() {
    control.set(AQUACO, new Behavior(600, false, null, false));
    assertThat(integration.pay(payment(newReference(), "120.50")).status())
        .isEqualTo(BillerPaymentStatus.CONFIRMED);
  }

  @Test
  void aquaCoSlowerThanTheTimeoutIsUnknown() {
    control.set(AQUACO, new Behavior(2500, false, null, false));
    BillerPaymentResult result = integration.pay(payment(newReference(), "120.50"));
    assertThat(result.status()).isEqualTo(BillerPaymentStatus.UNKNOWN);
  }

  @Test
  void statusQueryFindsAPaidPayment() {
    String ref = newReference();
    integration.pay(payment(ref, "120.50"));
    assertThat(integration.queryStatus(AQUACO, ref).status())
        .isEqualTo(BillerPaymentStatus.CONFIRMED);
    assertThat(integration.queryStatus(AQUACO, newReference()).status())
        .isEqualTo(BillerPaymentStatus.UNKNOWN);
  }
}
