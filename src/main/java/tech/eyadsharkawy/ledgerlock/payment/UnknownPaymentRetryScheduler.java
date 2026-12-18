package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerIntegrationService;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

/** Periodically re-queries UNKNOWN payments against upstream billers using configured backoff. */
@Component
@ConditionalOnProperty(
    name = "ledgerlock.payment.retry-scheduler.enabled",
    havingValue = "true",
    matchIfMissing = true)
public class UnknownPaymentRetryScheduler {

  private static final Logger log = LoggerFactory.getLogger(UnknownPaymentRetryScheduler.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String MDC_BILLER_CODE = "billerCode";

  private final PaymentRepository paymentRepository;
  private final PaymentIntentRepository intentRepository;
  private final BillerIntegrationService integrationService;
  private final PaymentExecutionService executionService;
  private final PaymentLifecycleService lifecycleService;
  private final PaymentLifecycleProperties properties;
  private final SecurityActorProvider actorProvider;
  private final Clock clock;

  UnknownPaymentRetryScheduler(
      PaymentRepository paymentRepository,
      PaymentIntentRepository intentRepository,
      BillerIntegrationService integrationService,
      PaymentExecutionService executionService,
      PaymentLifecycleService lifecycleService,
      PaymentLifecycleProperties properties,
      SecurityActorProvider actorProvider,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.intentRepository = intentRepository;
    this.integrationService = integrationService;
    this.executionService = executionService;
    this.lifecycleService = lifecycleService;
    this.properties = properties;
    this.actorProvider = actorProvider;
    this.clock = clock;
  }

  /** Re-queries all due UNKNOWN payments once; returns the count of payments checked. */
  @Scheduled(fixedDelayString = "${ledgerlock.payment.retry-scheduler.poll-interval:30s}")
  public int retryDueUnknownPayments() {
    List<PaymentEntity> duePayments =
        paymentRepository
            .findByStatusAndNextRetryAtLessThanEqualAndRetryCountLessThanOrderByNextRetryAtAsc(
                PaymentStatus.UNKNOWN, Instant.now(clock), properties.unknownMaxRetries());
    int processed = 0;
    for (PaymentEntity entity : duePayments) {
      PaymentIntentEntity intent = intentRepository.findByPaymentId(entity.id()).orElse(null);
      if (intent != null) {
        retrySingle(entity, intent);
        processed++;
      }
    }
    return processed;
  }

  private void retrySingle(PaymentEntity entity, PaymentIntentEntity intent) {
    String reference = entity.paymentReference();
    String billerCode = intent.billerCode();
    String prevRef = MDC.get(MDC_PAYMENT_REFERENCE);
    String prevBiller = MDC.get(MDC_BILLER_CODE);
    MDC.put(MDC_PAYMENT_REFERENCE, reference);
    MDC.put(MDC_BILLER_CODE, billerCode);
    try {
      BillerPaymentResult result = integrationService.queryStatus(billerCode, reference);
      actorProvider.runAsSystem(
          () -> {
            switch (result.status()) {
              case CONFIRMED -> {
                if (result.billerReference() != null && !result.billerReference().isBlank()) {
                  lifecycleService.recordBillerTransactionId(entity.id(), result.billerReference());
                }
                executionService.complete(
                    entity.id(), "Resolved UNKNOWN payment via scheduled re-query");
              }
              case REFUSED -> executionService.fail(entity.id(), reasonFrom(result));
              case PENDING, UNKNOWN ->
                  executionService.markUnknown(entity.id(), reasonFrom(result));
              default -> throw new IllegalStateException("Unexpected status: " + result.status());
            }
            return null;
          });
    } catch (RuntimeException ex) {
      log.warn("Failed scheduled re-query for UNKNOWN payment {}", reference, ex);
      try {
        actorProvider.runAsSystem(
            () -> {
              executionService.markUnknown(
                  entity.id(), "Biller status re-query failed; retry scheduled");
              return null;
            });
      } catch (RuntimeException retrySchedulingException) {
        log.error(
            "Could not schedule the next UNKNOWN payment retry for {}",
            reference,
            retrySchedulingException);
      }
    } finally {
      restoreMdc(MDC_PAYMENT_REFERENCE, prevRef);
      restoreMdc(MDC_BILLER_CODE, prevBiller);
    }
  }

  private static String reasonFrom(BillerPaymentResult result) {
    boolean hasCode = result.errorCode() != null && !result.errorCode().isBlank();
    boolean hasMessage = result.message() != null && !result.message().isBlank();
    if (hasCode && hasMessage) {
      return result.errorCode() + ": " + result.message();
    }
    if (hasMessage) {
      return result.message();
    }
    if (hasCode) {
      return result.errorCode();
    }
    return "Re-query inconclusive";
  }

  private static void restoreMdc(String key, String previousValue) {
    if (previousValue == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, previousValue);
    }
  }
}
