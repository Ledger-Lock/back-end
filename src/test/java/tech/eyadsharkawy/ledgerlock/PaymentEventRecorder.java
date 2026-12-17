package tech.eyadsharkawy.ledgerlock;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.payment.PaymentCompletedEvent;
import tech.eyadsharkawy.ledgerlock.payment.PaymentFailedEvent;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRefundedEvent;

/** Test event listener capturing after-commit payment lifecycle domain events. */
@Component
public class PaymentEventRecorder {

  private final List<PaymentCompletedEvent> completed = new CopyOnWriteArrayList<>();
  private final List<PaymentFailedEvent> failed = new CopyOnWriteArrayList<>();
  private final List<PaymentRefundedEvent> refunded = new CopyOnWriteArrayList<>();

  @EventListener
  void onCompleted(PaymentCompletedEvent event) {
    completed.add(event);
  }

  @EventListener
  void onFailed(PaymentFailedEvent event) {
    failed.add(event);
  }

  @EventListener
  void onRefunded(PaymentRefundedEvent event) {
    refunded.add(event);
  }

  /** Returns captured completion events. */
  public List<PaymentCompletedEvent> completed() {
    return List.copyOf(completed);
  }

  /** Returns captured failure events. */
  public List<PaymentFailedEvent> failed() {
    return List.copyOf(failed);
  }

  /** Returns captured refund events. */
  public List<PaymentRefundedEvent> refunded() {
    return List.copyOf(refunded);
  }

  /** Clears recorded events between test methods. */
  public void clear() {
    completed.clear();
    failed.clear();
    refunded.clear();
  }
}
