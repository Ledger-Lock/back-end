package tech.eyadsharkawy.ledgerlock.integration;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Test event listener capturing published {@link BillerPaymentResultEvent} instances. */
@Component
public class EventCollector {

  private final List<BillerPaymentResultEvent> events = new CopyOnWriteArrayList<>();

  @EventListener
  void on(BillerPaymentResultEvent event) {
    events.add(event);
  }

  /** Returns all captured events matching {@code reference}. */
  public List<BillerPaymentResultEvent> forReference(String reference) {
    return events.stream().filter(event -> event.reference().equals(reference)).toList();
  }
}
