package tech.eyadsharkawy.ledgerlock.reconciliation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationReportView;

class ReconciliationControllerTest {

  @Test
  void uploadsListsGetsAndMapsErrorsAsProblemDetail() throws Exception {
    ReconciliationService service = mock(ReconciliationService.class);
    ReconciliationController controller = new ReconciliationController(service);
    MockMvc mvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new ReconciliationExceptionHandler())
            .build();

    UUID reportId = UUID.randomUUID();
    ReconciliationReportView view =
        new ReconciliationReportView(
            reportId,
            UUID.randomUUID(),
            "ELECTROCO",
            LocalDate.of(2026, 12, 17),
            2,
            2,
            0,
            List.of(),
            Instant.parse("2026-12-17T23:00:00Z"));

    when(service.reconcile(eq("ELECTROCO"), eq(LocalDate.of(2026, 12, 17)), any()))
        .thenReturn(view);
    when(service.listReports(null, null)).thenReturn(List.of(view));
    when(service.getReport(reportId)).thenReturn(view);

    mvc.perform(
            post("/api/v1/reconciliation/reports")
                .param("billerCode", "ELECTROCO")
                .param("settlementDate", "2026-12-17")
                .contentType("text/csv")
                .content("reference,amount,status,billerTransactionId\nLL-1,100.00,SETTLED,ELC-1"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.matchedCount").value(2));

    mvc.perform(get("/api/v1/reconciliation/reports"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(reportId.toString()));

    mvc.perform(get("/api/v1/reconciliation/reports/" + reportId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(reportId.toString()));

    UUID missingId = UUID.randomUUID();
    when(service.getReport(missingId)).thenThrow(new NoSuchElementException("Not found"));
    mvc.perform(get("/api/v1/reconciliation/reports/" + missingId))
        .andExpect(status().isNotFound());

    when(service.reconcile(eq("AQUACO"), eq(LocalDate.of(2026, 12, 17)), any()))
        .thenThrow(new AccessDeniedException("SUPPORT or ADMIN required"));
    mvc.perform(
            post("/api/v1/reconciliation/reports")
                .param("billerCode", "AQUACO")
                .param("settlementDate", "2026-12-17")
                .contentType("text/csv")
                .content("reference,amount,status\nLL-2,10.00,SETTLED"))
        .andExpect(status().isForbidden());
  }
}
