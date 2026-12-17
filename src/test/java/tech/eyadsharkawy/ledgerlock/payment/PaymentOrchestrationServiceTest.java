package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerProtocol;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerSummary;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.FieldDto;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;
import tech.eyadsharkawy.ledgerlock.fees.FeeBreakdown;
import tech.eyadsharkawy.ledgerlock.fees.FeeCalculator;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejection;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejectionCode;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerIntegrationService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ExecutePaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentInquiryResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class PaymentOrchestrationServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private BillerCatalogService catalogService;
  private BillerIntegrationService integrationService;
  private FeeCalculator feeCalculator;
  private PaymentExecutionService executionService;
  private PaymentLifecycleService lifecycleService;
  private PaymentQueryService queryService;
  private PaymentOrchestrationService orchestrationService;

  @BeforeEach
  void setUp() {
    catalogService = mock(BillerCatalogService.class);
    integrationService = mock(BillerIntegrationService.class);
    feeCalculator = mock(FeeCalculator.class);
    executionService = mock(PaymentExecutionService.class);
    lifecycleService = mock(PaymentLifecycleService.class);
    queryService = mock(PaymentQueryService.class);
    orchestrationService =
        new PaymentOrchestrationService(
            catalogService,
            integrationService,
            feeCalculator,
            executionService,
            lifecycleService,
            queryService,
            new SecurityActorProvider());
  }

  @AfterEach
  void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void inquireReturnsBillerAmountWithCalculatedFeeAndTotal() {
    InquiryRequest request =
        new InquiryRequest("ELECTROCO", "ELECTRICITY", Map.of("meterNumber", "12345678"));
    when(integrationService.inquire(request))
        .thenReturn(
            new InquiryResult("ELECTROCO", "BILL-101", "Eyad", new BigDecimal("100.00"), "EGP"));
    when(feeCalculator.calculate(
            "ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("100.00"), false))
        .thenReturn(
            new FeeBreakdown(
                new BigDecimal("100.00"), new BigDecimal("2.50"), BigDecimal.ZERO, false));

    PaymentInquiryResponse response = orchestrationService.inquire(request, false);

    assertEquals("ELECTROCO", response.billerCode());
    assertEquals("ELECTRICITY", response.serviceCode());
    assertEquals(new BigDecimal("100.00"), response.billAmount());
    assertEquals(new BigDecimal("2.50"), response.serviceFee());
    assertEquals(new BigDecimal("102.50"), response.totalAmount());
  }

  @Test
  void executePaymentCompletesAndStoresBillerTransactionIdOnConfirmation() {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_CUSTOMER");
    when(catalogService.rules("ELECTROCO", "ELECTRICITY")).thenReturn(electroCoRules());

    Payment held = heldPayment("LL-OK");
    when(executionService.startPayment(any()))
        .thenReturn(new PaymentExecutionResult(held, false, Optional.empty()));
    when(executionService.markSentToBiller(held.id())).thenReturn(held);
    when(integrationService.pay(any(BillerPaymentRequest.class)))
        .thenReturn(BillerPaymentResult.confirmed("LL-OK", "ELC-TX-99"));

    Payment completed = heldPayment("LL-OK");
    completed.transitionTo(PaymentStatus.SENT_TO_BILLER, "Dispatched");
    completed.transitionTo(PaymentStatus.COMPLETED, "Biller confirmed payment");
    when(executionService.complete(held.id(), "Biller confirmed payment"))
        .thenReturn(new PaymentExecutionResult(completed, false, Optional.empty()));
    when(queryService.getPaymentView("LL-OK"))
        .thenReturn(viewFor("LL-OK", PaymentStatus.COMPLETED, "ELC-TX-99"));

    PaymentView view =
        orchestrationService.executePayment(
            new ExecutePaymentRequest(
                "idem-ok",
                actorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678",
                Map.of(),
                "LL-OK"),
            null);

    verify(lifecycleService).recordBillerTransactionId(held.id(), "ELC-TX-99");
    verify(executionService).complete(held.id(), "Biller confirmed payment");
    assertEquals(PaymentStatus.COMPLETED, view.status());
    assertEquals("ELC-TX-99", view.billerTransactionId());
    assertFalse(view.duplicate());
  }

  @Test
  void executePaymentFailsOnBillerRefusalAndMarksUnknownOnTimeout() {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_CUSTOMER");
    when(catalogService.rules("ELECTROCO", "ELECTRICITY")).thenReturn(electroCoRules());

    Payment refusedPayment = heldPayment("LL-REFUSED");
    when(executionService.startPayment(any()))
        .thenReturn(new PaymentExecutionResult(refusedPayment, false, Optional.empty()));
    when(executionService.markSentToBiller(refusedPayment.id())).thenReturn(refusedPayment);
    when(integrationService.pay(any()))
        .thenReturn(BillerPaymentResult.refused("LL-REFUSED", "INVALID_METER", "Meter unknown"));
    when(executionService.fail(refusedPayment.id(), "INVALID_METER: Meter unknown"))
        .thenReturn(new PaymentExecutionResult(refusedPayment, false, Optional.empty()));
    when(queryService.getPaymentView("LL-REFUSED"))
        .thenReturn(viewFor("LL-REFUSED", PaymentStatus.REFUNDED, null));

    PaymentView refusedView =
        orchestrationService.executePayment(
            new ExecutePaymentRequest(
                "idem-refused",
                actorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678",
                Map.of(),
                "LL-REFUSED"),
            null);
    assertEquals(PaymentStatus.REFUNDED, refusedView.status());

    Payment unknownPayment = heldPayment("LL-UNK");
    when(executionService.startPayment(any()))
        .thenReturn(new PaymentExecutionResult(unknownPayment, false, Optional.empty()));
    when(executionService.markSentToBiller(unknownPayment.id())).thenReturn(unknownPayment);
    when(integrationService.pay(any()))
        .thenReturn(BillerPaymentResult.unknown("LL-UNK", "TIMEOUT", "Biller timed out"));
    when(executionService.markUnknown(unknownPayment.id(), "TIMEOUT: Biller timed out"))
        .thenReturn(unknownPayment);
    when(queryService.getPaymentView("LL-UNK"))
        .thenReturn(viewFor("LL-UNK", PaymentStatus.UNKNOWN, null));

    PaymentView unknownView =
        orchestrationService.executePayment(
            new ExecutePaymentRequest(
                "idem-unk",
                actorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678",
                Map.of(),
                "LL-UNK"),
            null);
    assertEquals(PaymentStatus.UNKNOWN, unknownView.status());
  }

  @Test
  void executePaymentLeavesPendingInSentToBillerAndSkipsBillerOnReplayOrRejection() {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_CUSTOMER");
    when(catalogService.rules("ELECTROCO", "ELECTRICITY")).thenReturn(electroCoRules());

    Payment pendingPayment = heldPayment("LL-PEND");
    when(executionService.startPayment(any()))
        .thenReturn(new PaymentExecutionResult(pendingPayment, false, Optional.empty()));
    when(executionService.markSentToBiller(pendingPayment.id())).thenReturn(pendingPayment);
    when(integrationService.pay(any()))
        .thenReturn(BillerPaymentResult.pending("LL-PEND", "TOP-123"));
    when(queryService.getPaymentView("LL-PEND"))
        .thenReturn(viewFor("LL-PEND", PaymentStatus.SENT_TO_BILLER, "TOP-123"));

    PaymentView pendingView =
        orchestrationService.executePayment(
            new ExecutePaymentRequest(
                "idem-pend",
                actorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                null,
                Map.of("meterNumber", "12345678"),
                "LL-PEND"),
            null);
    verify(lifecycleService).recordBillerTransactionId(pendingPayment.id(), "TOP-123");
    verify(executionService, never()).complete(any(), anyString());
    assertEquals(PaymentStatus.SENT_TO_BILLER, pendingView.status());

    Payment replayPayment = heldPayment("LL-REPLAY");
    when(executionService.startPayment(any()))
        .thenReturn(
            new PaymentExecutionResult(
                replayPayment,
                true,
                Optional.of(
                    new FraudRejection(
                        FraudRejectionCode.DAILY_LIMIT_EXCEEDED, "Limit exceeded"))));
    when(queryService.getPaymentView("LL-REPLAY"))
        .thenReturn(viewFor("LL-REPLAY", PaymentStatus.REJECTED, null));

    PaymentView replayView =
        orchestrationService.executePayment(
            new ExecutePaymentRequest(
                null,
                actorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678",
                Map.of(),
                "LL-REPLAY"),
            "idem-header");
    assertTrue(replayView.duplicate());
    assertEquals("DAILY_LIMIT_EXCEEDED", replayView.rejectionCode());
    verify(executionService, never()).markSentToBiller(replayPayment.id());
  }

  @Test
  void executePaymentRejectsInvalidFieldPatternBeforeCallingExecutionService() {
    UUID actorId = UUID.randomUUID();
    authenticate(actorId, "ROLE_CUSTOMER");
    when(catalogService.rules("ELECTROCO", "ELECTRICITY")).thenReturn(electroCoRules());

    ExecutePaymentRequest invalidRequest =
        new ExecutePaymentRequest(
            "idem-bad-field",
            actorId,
            "ELECTROCO",
            ServiceCategory.ELECTRICITY,
            new BigDecimal("50.00"),
            "abc",
            Map.of(),
            "LL-BAD");

    assertThrows(
        BillerValidationException.class,
        () -> orchestrationService.executePayment(invalidRequest, null));
    verify(executionService, never()).startPayment(any());
    verify(feeCalculator, never()).calculate(anyString(), any(), any(), anyBoolean());
  }

  private static ServiceRules electroCoRules() {
    return new ServiceRules(
        UUID.randomUUID(),
        new BillerSummary("ELECTROCO", BillerProtocol.REST_JSON, true),
        "ELECTRICITY",
        true,
        new BigDecimal("5.00"),
        new BigDecimal("10000.00"),
        List.of(new FieldDto("meterNumber", "Meter number", "^[0-9]{6,12}$", true)));
  }

  private static Payment heldPayment(String reference) {
    Payment payment =
        new Payment(
            UUID.randomUUID(),
            reference,
            "idem-" + reference,
            new PaymentAmounts(new BigDecimal("100.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
            FIXED_CLOCK);
    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds held");
    return payment;
  }

  private static PaymentView viewFor(
      String reference, PaymentStatus status, String billerTransactionId) {
    return new PaymentView(
        UUID.randomUUID(),
        reference,
        "idem-" + reference,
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
        billerTransactionId,
        0,
        null,
        false,
        null,
        null,
        List.of(),
        List.of());
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
