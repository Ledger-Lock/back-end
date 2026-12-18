package tech.eyadsharkawy.ledgerlock.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDispatcher.DispatchPayload;

class SimulatedEmailDispatcherTest {

  @Test
  void dispatchesEmailWhenGatewayIsHealthyAndThrowsDuringOutage() {
    SimulatedEmailDispatcher dispatcher = new SimulatedEmailDispatcher();
    assertEquals(NotificationChannel.EMAIL, dispatcher.channel());

    DispatchPayload payload =
        new DispatchPayload(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "LL-EMAIL-1",
            "PAYMENT_COMPLETED",
            "Payment LL-EMAIL-1 completed");

    dispatcher.send(payload);

    dispatcher.setSimulateOutage(true);
    assertThrows(IllegalStateException.class, () -> dispatcher.send(payload));

    dispatcher.setSimulateOutage(false);
    dispatcher.send(payload);
  }
}
