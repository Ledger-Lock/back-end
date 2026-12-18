package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import java.time.Clock;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.BillerPaymentResultEvent;

/** Handles TopUpNet webhook callbacks with idempotent deduplication and event publication. */
@Service
public class TopUpNetCallbackService {

  /** Outcome of processing an incoming TopUpNet webhook callback. */
  public enum Outcome {
    ACCEPTED,
    DUPLICATE_IGNORED
  }

  /** Read-only summary view of a persisted callback attempt. */
  public record CallbackRecord(String reference, String status, boolean duplicate) {}

  private static final Logger log = LoggerFactory.getLogger(TopUpNetCallbackService.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String MDC_BILLER_CODE = "billerCode";

  private final BillerCallbackRepository repository;
  private final ApplicationEventPublisher publisher;
  private final Clock clock;

  TopUpNetCallbackService(
      BillerCallbackRepository repository, ApplicationEventPublisher publisher, Clock clock) {
    this.repository = repository;
    this.publisher = publisher;
    this.clock = clock;
  }

  /** Processes a TopUpNet callback once per reference and logs/ignores duplicate deliveries. */
  public Outcome handle(TopUpNetCallback callback) {
    return withMdc(callback.reference(), () -> handleWithMdc(callback));
  }

  private Outcome handleWithMdc(TopUpNetCallback callback) {
    BillerPaymentStatus status = parseCallbackStatus(callback.status());
    String key = TopUpNetAdapter.CODE + ":" + callback.reference();
    String payload =
        callback.status()
            + "|"
            + callback.topupId()
            + "|"
            + callback.errorCode()
            + "|"
            + callback.message();

    if (repository.existsByDedupeKey(key)) {
      return duplicate(callback, payload);
    }
    try {
      repository.saveAndFlush(
          new BillerCallbackEntity(
              TopUpNetAdapter.CODE,
              callback.reference(),
              callback.status(),
              payload,
              key,
              false,
              clock));
    } catch (DataIntegrityViolationException _) {
      return duplicate(callback, payload);
    }
    publishResult(callback, status);
    return Outcome.ACCEPTED;
  }

  private static BillerPaymentStatus parseCallbackStatus(String rawStatus) {
    return switch (rawStatus.toLowerCase()) {
      case "success" -> BillerPaymentStatus.CONFIRMED;
      case "failed" -> BillerPaymentStatus.REFUSED;
      default -> throw new BillerValidationException("Unknown callback status: " + rawStatus);
    };
  }

  /** Lists persisted callback attempts (original and duplicates) for a payment reference. */
  public List<CallbackRecord> findByReference(String reference) {
    return repository.findByReference(reference).stream()
        .map(entity -> new CallbackRecord(entity.reference(), entity.status(), entity.duplicate()))
        .toList();
  }

  private Outcome duplicate(TopUpNetCallback callback, String payload) {
    String dedupeKey = TopUpNetAdapter.CODE + ":" + callback.reference();
    boolean sameAsOriginal =
        repository
            .findByDedupeKey(dedupeKey)
            .map(original -> payload.equals(original.payload()))
            .orElse(false);
    log.warn(
        "Duplicate TopUpNet callback ignored for reference {} (status {})",
        callback.reference(),
        callback.status());
    repository.save(
        new BillerCallbackEntity(
            TopUpNetAdapter.CODE,
            callback.reference(),
            callback.status(),
            payload,
            null,
            true,
            clock));
    if (sameAsOriginal) {
      publishResult(callback, parseCallbackStatus(callback.status()));
    }
    return Outcome.DUPLICATE_IGNORED;
  }

  private void publishResult(TopUpNetCallback callback, BillerPaymentStatus status) {
    publisher.publishEvent(
        new BillerPaymentResultEvent(
            callback.reference(),
            TopUpNetAdapter.CODE,
            status,
            callback.topupId(),
            callback.errorCode(),
            callback.message(),
            "CALLBACK"));
  }

  private static <T> T withMdc(String paymentReference, Supplier<T> action) {
    String previousRef = MDC.get(MDC_PAYMENT_REFERENCE);
    String previousBiller = MDC.get(MDC_BILLER_CODE);
    MDC.put(MDC_PAYMENT_REFERENCE, paymentReference);
    MDC.put(MDC_BILLER_CODE, TopUpNetAdapter.CODE);
    try {
      return action.get();
    } finally {
      restoreMdc(MDC_PAYMENT_REFERENCE, previousRef);
      restoreMdc(MDC_BILLER_CODE, previousBiller);
    }
  }

  private static void restoreMdc(String key, String previousValue) {
    if (previousValue == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, previousValue);
    }
  }
}
