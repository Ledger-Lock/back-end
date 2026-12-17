package tech.eyadsharkawy.ledgerlock.payment;

import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.integration.BillerPaymentResultEvent;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

/** Translates async biller callback and batch result events into payment lifecycle settlements. */
@Component
class BillerPaymentResultListener {

  private static final Logger log = LoggerFactory.getLogger(BillerPaymentResultListener.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String MDC_BILLER_CODE = "billerCode";

  private final PaymentLifecycleService paymentLifecycleService;
  private final PaymentExecutionService paymentExecutionService;
  private final SecurityActorProvider actorProvider;

  BillerPaymentResultListener(
      PaymentLifecycleService paymentLifecycleService,
      PaymentExecutionService paymentExecutionService,
      SecurityActorProvider actorProvider) {
    this.paymentLifecycleService = paymentLifecycleService;
    this.paymentExecutionService = paymentExecutionService;
    this.actorProvider = actorProvider;
  }

  @EventListener
  public void onBillerPaymentResult(BillerPaymentResultEvent event) {
    withMdc(
        event.reference(),
        event.billerCode(),
        () -> {
          Optional<Payment> maybePayment =
              paymentLifecycleService.findByPaymentReference(event.reference());
          if (maybePayment.isEmpty()) {
            log.debug(
                "Ignoring biller result for reference {} because no wallet payment record exists",
                event.reference());
            return null;
          }
          Payment payment = maybePayment.get();
          actorProvider.runAsSystem(
              () -> {
                switch (event.status()) {
                  case CONFIRMED -> {
                    if (event.billerReference() != null && !event.billerReference().isBlank()) {
                      paymentLifecycleService.recordBillerTransactionId(
                          payment.id(), event.billerReference());
                    }
                    paymentExecutionService.complete(
                        payment.id(), "Biller confirmed payment via " + event.source());
                  }
                  case REFUSED ->
                      paymentExecutionService.fail(payment.id(), buildFailureReason(event));
                  default ->
                      log.debug(
                          "No settlement action for biller result status {} on {}",
                          event.status(),
                          event.reference());
                }
                return null;
              });
          return null;
        });
  }

  private static String buildFailureReason(BillerPaymentResultEvent event) {
    boolean hasCode = event.errorCode() != null && !event.errorCode().isBlank();
    boolean hasMessage = event.message() != null && !event.message().isBlank();
    if (hasCode && hasMessage) {
      return event.errorCode() + ": " + event.message();
    }
    if (hasMessage) {
      return event.message();
    }
    if (hasCode) {
      return event.errorCode();
    }
    return "Biller refused payment via " + event.source();
  }

  private static void withMdc(String paymentReference, String billerCode, Supplier<Void> action) {
    String prevRef = MDC.get(MDC_PAYMENT_REFERENCE);
    String prevBiller = MDC.get(MDC_BILLER_CODE);
    setOrRemove(MDC_PAYMENT_REFERENCE, paymentReference);
    setOrRemove(MDC_BILLER_CODE, billerCode);
    try {
      action.get();
    } finally {
      setOrRemove(MDC_PAYMENT_REFERENCE, prevRef);
      setOrRemove(MDC_BILLER_CODE, prevBiller);
    }
  }

  private static void setOrRemove(String key, String value) {
    if (value == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, value);
    }
  }
}
