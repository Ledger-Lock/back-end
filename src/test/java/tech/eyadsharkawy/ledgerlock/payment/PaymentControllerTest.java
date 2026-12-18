package tech.eyadsharkawy.ledgerlock.payment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentInquiryResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class PaymentControllerTest {

  private static final Instant NOW = Instant.parse("2026-12-17T12:30:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private PaymentOrchestrationService orchestrationService;
  private PaymentQueryService queryService;
  private PaymentExecutionService executionService;
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    orchestrationService = mock(PaymentOrchestrationService.class);
    queryService = mock(PaymentQueryService.class);
    executionService = mock(PaymentExecutionService.class);
    PaymentController controller =
        new PaymentController(
            orchestrationService, queryService, executionService, new SecurityActorProvider());
    mvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new PaymentExceptionHandler())
            .build();
  }

  @AfterEach
  void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void executesInquiryPaymentAndStatusCodes() throws Exception {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_CUSTOMER");

    when(orchestrationService.inquire(any(), anyBoolean()))
        .thenReturn(
            new PaymentInquiryResponse(
                "ELECTROCO",
                "ELECTRICITY",
                "BILL-1",
                "Eyad",
                new BigDecimal("100.00"),
                new BigDecimal("2.50"),
                new BigDecimal("102.50"),
                "EGP"));

    mvc.perform(
            post("/api/v1/payments/inquiries")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"billerCode":"ELECTROCO","serviceCode":"ELECTRICITY","fields":{"meterNumber":"12345678"}}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalAmount").value(102.50));

    when(orchestrationService.executePayment(any(), eq("idem-1")))
        .thenReturn(view("LL-1", PaymentStatus.COMPLETED, false, null));
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.paymentReference").value("LL-1"));

    when(orchestrationService.executePayment(any(), eq("idem-async")))
        .thenReturn(view("LL-2", PaymentStatus.UNKNOWN, false, null));
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-async")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isAccepted());

    when(orchestrationService.executePayment(any(), eq("idem-replay")))
        .thenReturn(view("LL-1", PaymentStatus.COMPLETED, true, null));
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-replay")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.duplicate").value(true));

    when(orchestrationService.executePayment(any(), eq("idem-rej")))
        .thenReturn(view("LL-3", PaymentStatus.REJECTED, false, "DAILY_LIMIT_EXCEEDED"));
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-rej")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.rejectionCode").value("DAILY_LIMIT_EXCEEDED"));
  }

  @Test
  void handlesLookupRefundLifecycleAndProblemDetailsErrors() throws Exception {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_SUPPORT");

    PaymentView completedView = view("LL-9", PaymentStatus.COMPLETED, false, null);
    when(queryService.getPaymentView("LL-9")).thenReturn(completedView);
    mvc.perform(get("/api/v1/payments/LL-9"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paymentReference").value("LL-9"));

    when(queryService.getPaymentView("LL-MISSING"))
        .thenThrow(new NoSuchElementException("Payment not found"));
    mvc.perform(get("/api/v1/payments/LL-MISSING")).andExpect(status().isNotFound());

    Payment requested =
        new Payment(
            completedView.id(),
            "LL-9",
            "idem-9",
            new PaymentAmounts(new BigDecimal("100.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
            FIXED_CLOCK);
    requested.transitionTo(PaymentStatus.FUNDS_HELD, "Hold");
    requested.transitionTo(PaymentStatus.SENT_TO_BILLER, "Sent");
    requested.transitionTo(PaymentStatus.COMPLETED, "Done");
    when(executionService.requestRefund(completedView.id(), "Wrong meter")).thenReturn(requested);
    when(queryService.getPaymentView("LL-9"))
        .thenReturn(view("LL-9", PaymentStatus.REFUND_REQUESTED, false, null));

    mvc.perform(
            post("/api/v1/payments/LL-9/refund-requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Wrong meter\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUND_REQUESTED"));

    when(executionService.refundCompleted(completedView.id(), "Approved"))
        .thenReturn(new PaymentExecutionResult(requested, false, java.util.Optional.empty()));
    when(queryService.getPaymentView("LL-9"))
        .thenReturn(view("LL-9", PaymentStatus.REFUNDED, false, null));
    mvc.perform(
            post("/api/v1/payments/LL-9/refund-approve")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Approved\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUNDED"));

    when(executionService.rejectRefundRequest(any(), eq("Service delivered")))
        .thenThrow(
            new InvalidPaymentTransitionException(PaymentStatus.REFUNDED, PaymentStatus.COMPLETED));
    mvc.perform(
            post("/api/v1/payments/LL-9/refund-reject")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Service delivered\"}"))
        .andExpect(status().isConflict());

    when(orchestrationService.executePayment(any(), eq("idem-conflict")))
        .thenThrow(new IdempotencyKeyConflictException());
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-conflict")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isConflict());

    when(orchestrationService.executePayment(any(), eq("idem-denied")))
        .thenThrow(new AccessDeniedException("Role required"));
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-denied")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(actorId)))
        .andExpect(status().isForbidden());
  }

  private static PaymentView view(
      String ref, PaymentStatus status, boolean duplicate, String rejectionCode) {
    return new PaymentView(
        UUID.randomUUID(),
        ref,
        "idem-" + ref,
        UUID.randomUUID(),
        UUID.randomUUID(),
        "ELECTROCO",
        ServiceCategory.ELECTRICITY,
        "12345678",
        new BigDecimal("100.00"),
        new BigDecimal("2.50"),
        new BigDecimal("102.50"),
        BigDecimal.ZERO.setScale(2),
        status,
        null,
        0,
        null,
        duplicate,
        rejectionCode,
        rejectionCode == null ? null : "Rejected",
        List.of(),
        List.of());
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }

  @Test
  void listsPaymentsScopedByRoleAndFilters() throws Exception {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    PaymentSummary summary =
        new PaymentSummary(
            UUID.randomUUID(),
            "LL-LIST-1",
            customerId,
            customerId,
            "ELECTROCO",
            ServiceCategory.ELECTRICITY,
            "12345678",
            new BigDecimal("100.00"),
            new BigDecimal("2.50"),
            new BigDecimal("102.50"),
            PaymentStatus.COMPLETED,
            NOW,
            NOW);
    when(queryService.searchPayments(
            customerId, PaymentStatus.COMPLETED, "ELECTROCO", "LL-LIST", PageRequest.of(0, 20)))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 20), 1));

    mvc.perform(
            get("/api/v1/payments")
                .param("status", "COMPLETED")
                .param("billerCode", "ELECTROCO")
                .param("query", "LL-LIST"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].paymentReference").value("LL-LIST-1"))
        .andExpect(jsonPath("$.totalElements").value(1));

    authenticate(UUID.randomUUID(), "ROLE_SUPPORT");
    when(queryService.searchPayments(
            null, PaymentStatus.REFUND_REQUESTED, null, null, PageRequest.of(0, 10)))
        .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 10), 1));

    mvc.perform(
            get("/api/v1/payments")
                .param("status", "REFUND_REQUESTED")
                .param("page", "0")
                .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].paymentReference").value("LL-LIST-1"));
  }
}
