package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.catalog.BillerNotFoundException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;

class BillerAdapterFactoryTest {

  static class FakeAdapter implements BillerAdapter {
    private final String code;

    FakeAdapter(String code) {
      this.code = code;
    }

    @Override
    public String billerCode() {
      return code;
    }

    @Override
    public InquiryResult inquire(InquiryRequest request) {
      return null;
    }

    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
      return BillerPaymentResult.confirmed(request.reference(), "X");
    }

    @Override
    public BillerPaymentResult queryPayment(String reference) {
      return BillerPaymentResult.unknown(reference, "NA", "NA");
    }
  }

  @Test
  void newAdapterIsFoundByCodeIgnoringCase() {
    var factory =
        new BillerAdapterFactory(List.of(new FakeAdapter("ELECTROCO"), new FakeAdapter("NEWCO")));
    assertThat(factory.forBiller("newco").billerCode()).isEqualTo("NEWCO");
  }

  @Test
  void unknownBillerIsNotFound() {
    var factory = new BillerAdapterFactory(List.of(new FakeAdapter("ELECTROCO")));
    assertThatThrownBy(() -> factory.forBiller("GHOST"))
        .isInstanceOf(BillerNotFoundException.class);
  }

  @Test
  void twoAdaptersForOneBillerFailAtStartup() {
    List<BillerAdapter> duplicates = List.of(new FakeAdapter("A"), new FakeAdapter("a"));
    assertThatThrownBy(() -> new BillerAdapterFactory(duplicates))
        .isInstanceOf(IllegalStateException.class);
  }
}
