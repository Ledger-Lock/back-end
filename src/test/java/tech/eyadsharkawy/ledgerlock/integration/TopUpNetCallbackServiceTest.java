package tech.eyadsharkawy.ledgerlock.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallback;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService.CallbackRecord;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService.Outcome;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TopUpNetCallbackServiceTest {

  @Autowired private TopUpNetCallbackService service;
  @Autowired private EventCollector events;

  private static TopUpNetCallback cb(String ref, String status) {
    return new TopUpNetCallback(ref, status, "TU-1", null, null);
  }

  @Test
  void secondSuccessCallbackIsIgnoredAndLogged() {
    String ref = "CB-" + UUID.randomUUID();
    assertThat(service.handle(cb(ref, "success"))).isEqualTo(Outcome.ACCEPTED);
    assertThat(service.handle(cb(ref, "success"))).isEqualTo(Outcome.DUPLICATE_IGNORED);

    assertThat(events.forReference(ref)).hasSize(1);
    assertThat(service.findByReference(ref))
        .hasSize(2)
        .filteredOn(CallbackRecord::duplicate)
        .hasSize(1);
  }

  @Test
  void lateFailedCallbackCannotOverturnASuccess() {
    String ref = "CB-" + UUID.randomUUID();
    service.handle(cb(ref, "success"));
    assertThat(service.handle(cb(ref, "failed"))).isEqualTo(Outcome.DUPLICATE_IGNORED);
    assertThat(events.forReference(ref))
        .singleElement()
        .satisfies(event -> assertThat(event.status()).isEqualTo(BillerPaymentStatus.CONFIRMED));
  }

  @Test
  void unknownStatusIsAValidationError() {
    TopUpNetCallback invalid = cb("CB-X", "maybe");
    assertThatThrownBy(() -> service.handle(invalid)).isInstanceOf(BillerValidationException.class);
  }
}
