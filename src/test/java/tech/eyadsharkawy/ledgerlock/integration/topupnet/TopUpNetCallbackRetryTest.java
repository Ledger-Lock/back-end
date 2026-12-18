package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import tech.eyadsharkawy.ledgerlock.integration.BillerPaymentResultEvent;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService.Outcome;

class TopUpNetCallbackRetryTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC);

  @Test
  void republishesMatchingDuplicateToRetryPaymentSettlement() {
    BillerCallbackRepository repository = mock(BillerCallbackRepository.class);
    ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    TopUpNetCallbackService service = new TopUpNetCallbackService(repository, publisher, CLOCK);
    TopUpNetCallback callback =
        new TopUpNetCallback("LL-CALLBACK-RETRY", "success", "TU-1", null, null);
    String dedupeKey = "TOPUPNET:" + callback.reference();
    BillerCallbackEntity original =
        new BillerCallbackEntity(
            "TOPUPNET",
            callback.reference(),
            "success",
            "success|TU-1|null|null",
            dedupeKey,
            false,
            CLOCK);

    when(repository.existsByDedupeKey(dedupeKey)).thenReturn(false, true);
    when(repository.findByDedupeKey(dedupeKey)).thenReturn(Optional.of(original));

    service.handle(callback);
    Outcome duplicateOutcome = service.handle(callback);

    org.assertj.core.api.Assertions.assertThat(duplicateOutcome)
        .isEqualTo(Outcome.DUPLICATE_IGNORED);
    verify(publisher, times(2)).publishEvent(any(BillerPaymentResultEvent.class));
  }

  @Test
  void doesNotRepublishConflictingDuplicateOutcome() {
    BillerCallbackRepository repository = mock(BillerCallbackRepository.class);
    ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    TopUpNetCallbackService service = new TopUpNetCallbackService(repository, publisher, CLOCK);
    TopUpNetCallback originalCallback =
        new TopUpNetCallback("LL-CALLBACK-CONFLICT", "success", "TU-1", null, null);
    TopUpNetCallback conflictingCallback =
        new TopUpNetCallback("LL-CALLBACK-CONFLICT", "failed", "TU-1", null, null);
    String dedupeKey = "TOPUPNET:" + originalCallback.reference();
    BillerCallbackEntity original =
        new BillerCallbackEntity(
            "TOPUPNET",
            originalCallback.reference(),
            "success",
            "success|TU-1|null|null",
            dedupeKey,
            false,
            CLOCK);

    when(repository.existsByDedupeKey(dedupeKey)).thenReturn(false, true);
    when(repository.findByDedupeKey(dedupeKey)).thenReturn(Optional.of(original));

    service.handle(originalCallback);
    service.handle(conflictingCallback);

    verify(publisher).publishEvent(any(BillerPaymentResultEvent.class));
  }
}
