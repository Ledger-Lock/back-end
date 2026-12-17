package tech.eyadsharkawy.ledgerlock.notifications;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;

class NotificationControllerTest {

  @Test
  void listsNotificationsAndReturnsBadRequestForBlankReference() throws Exception {
    NotificationService service = mock(NotificationService.class);
    NotificationController controller = new NotificationController(service);
    MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

    Instant now = Instant.parse("2026-12-17T15:00:00Z");
    when(service.findByPaymentReference("LL-NOTIF-1"))
        .thenReturn(
            List.of(
                new NotificationView(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "LL-NOTIF-1",
                    "PAYMENT_COMPLETED",
                    NotificationChannel.SMS,
                    NotificationStatus.SENT,
                    1,
                    null,
                    null,
                    "Payment LL-NOTIF-1 completed",
                    now,
                    now)));

    mvc.perform(get("/api/v1/notifications").param("paymentReference", "LL-NOTIF-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].channel").value("SMS"))
        .andExpect(jsonPath("$[0].status").value("SENT"));

    when(service.findByPaymentReference(" "))
        .thenThrow(new IllegalArgumentException("paymentReference must not be blank"));
    mvc.perform(get("/api/v1/notifications").param("paymentReference", " "))
        .andExpect(status().isBadRequest());
  }
}
