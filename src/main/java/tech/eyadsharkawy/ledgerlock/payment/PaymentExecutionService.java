package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceRules;
import tech.eyadsharkawy.ledgerlock.fees.FeeBreakdown;
import tech.eyadsharkawy.ledgerlock.fees.FeeCalculator;
import tech.eyadsharkawy.ledgerlock.fraud.FraudCheckChain;
import tech.eyadsharkawy.ledgerlock.fraud.FraudPolicyProvider;
import tech.eyadsharkawy.ledgerlock.fraud.FraudProperties;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejection;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejectionCode;
import tech.eyadsharkawy.ledgerlock.fraud.PaymentRiskContext;
import tech.eyadsharkawy.ledgerlock.fraud.ServiceAmountBounds;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentLifecycleService.LockedCompletionOutcome;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRiskDataRepository.RiskMetrics;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStateTransition;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

/** Coordinates payment initiation, fraud checks, holds, settlement, and refunds. */
@Service
public class PaymentExecutionService {

  private static final String PAYMENT_NOT_FOUND = "Payment intent not found: ";
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String MDC_BILLER_CODE = "billerCode";
  private static final String ROLE_CUSTOMER = "CUSTOMER";
  private static final String ROLE_AGENT = "AGENT";
  private static final String ROLE_SUPPORT = "SUPPORT";
  private static final String ROLE_ADMIN = "ADMIN";
  private static final String ENTITY_TYPE_PAYMENT = "PAYMENT";
  private static final String AUDIT_REFUND_REQUESTED = "PAYMENT_REFUND_REQUESTED";
  private static final String AUDIT_REFUND_REJECTED = "PAYMENT_REFUND_REJECTED";
  private static final String AUDIT_REFUND_APPROVED = "PAYMENT_REFUND_APPROVED";

  private final AccountsService accountsService;
  private final PaymentLifecycleService paymentLifecycleService;
  private final PaymentIntentRepository intentRepository;
  private final PaymentRiskDataRepository riskDataRepository;
  private final BillerCatalogService billerCatalogService;
  private final FeeCalculator feeCalculator;
  private final FraudCheckChain fraudCheckChain;
  private final FraudPolicyProvider fraudPolicyProvider;
  private final SecurityActorProvider actorProvider;
  private final AuditService auditService;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  PaymentExecutionService(
      AccountsService accountsService,
      PaymentLifecycleService paymentLifecycleService,
      PaymentIntentRepository intentRepository,
      PaymentRiskDataRepository riskDataRepository,
      BillerCatalogService billerCatalogService,
      FeeCalculator feeCalculator,
      FraudCheckChain fraudCheckChain,
      FraudPolicyProvider fraudPolicyProvider,
      SecurityActorProvider actorProvider,
      AuditService auditService,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.accountsService = accountsService;
    this.paymentLifecycleService = paymentLifecycleService;
    this.intentRepository = intentRepository;
    this.riskDataRepository = riskDataRepository;
    this.billerCatalogService = billerCatalogService;
    this.feeCalculator = feeCalculator;
    this.fraudCheckChain = fraudCheckChain;
    this.fraudPolicyProvider = fraudPolicyProvider;
    this.actorProvider = actorProvider;
    this.auditService = auditService;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Starts an idempotent payment, places a hold when risk checks pass, and transitions newly held
   * payments to {@code SENT_TO_BILLER} in a single database transaction.
   */
  @Transactional
  public PaymentExecutionResult startAndMarkSentToBiller(PaymentRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    return withMdc(
        request.paymentReference(),
        request.billerCode(),
        () -> startPaymentInTransaction(request, true));
  }

  /**
   * Creates an idempotent payment, rejects risky requests before a hold, and holds the total only
   * after every fraud rule passes.
   */
  @Transactional
  public PaymentExecutionResult startPayment(PaymentRequest request) {
    Objects.requireNonNull(request, "request must not be null");
    return withMdc(
        request.paymentReference(),
        request.billerCode(),
        () -> startPaymentInTransaction(request, false));
  }

  /** Advances a held payment once the biller adapter has dispatched the request. */
  @Transactional
  public Payment markSentToBiller(UUID paymentId) {
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    actorProvider.requireActorOrRole(intent.initiatedByUserId(), ROLE_ADMIN, ROLE_SUPPORT);
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> {
          if (payment.status() == PaymentStatus.SENT_TO_BILLER) {
            return payment;
          }
          return paymentLifecycleService.transitionPayment(
              paymentId, PaymentStatus.SENT_TO_BILLER, "Payment request dispatched to biller");
        });
  }

  /** Moves an in-flight payment into UNKNOWN while keeping its wallet hold intact. */
  @Transactional
  public Payment markUnknown(UUID paymentId, String reason) {
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    actorProvider.requireActorOrRole(intent.initiatedByUserId(), ROLE_ADMIN, ROLE_SUPPORT);
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> paymentLifecycleService.transitionPayment(paymentId, PaymentStatus.UNKNOWN, reason));
  }

  /** Captures a settled payment and posts its fee revenue and agent commission exactly once. */
  @Transactional
  public PaymentExecutionResult complete(UUID paymentId, String reason) {
    return completeLocked(paymentId, reason, null);
  }

  /** Persists the optional biller reference and captures a settled payment in one transaction. */
  @Transactional
  public PaymentExecutionResult complete(
      UUID paymentId, String reason, String billerTransactionId) {
    return completeLocked(paymentId, reason, billerTransactionId);
  }

  @Transactional
  PaymentView completeAndBuildView(UUID paymentId, String reason, String billerTransactionId) {
    PaymentIntentEntity intent = requireIntent(paymentId);
    PaymentExecutionResult execution =
        completeLockedWithIntent(paymentId, intent, reason, billerTransactionId);
    Payment payment = execution.payment();
    List<LedgerEntry> entries =
        accountsService.getEntriesForPaymentReference(payment.paymentReference());
    return PaymentQueryServiceImpl.toPaymentView(payment, intent, entries);
  }

  private PaymentExecutionResult completeLocked(
      UUID paymentId, String reason, String billerTransactionId) {
    PaymentIntentEntity intent = requireIntent(paymentId);
    return completeLockedWithIntent(paymentId, intent, reason, billerTransactionId);
  }

  private PaymentExecutionResult completeLockedWithIntent(
      UUID paymentId, PaymentIntentEntity intent, String reason, String billerTransactionId) {
    LockedCompletionOutcome outcome =
        paymentLifecycleService.completePayment(
            paymentId,
            billerTransactionId,
            reason,
            p ->
                p.status() == PaymentStatus.COMPLETED
                    || p.status() == PaymentStatus.REFUND_REQUESTED,
            _ ->
                actorProvider.requireActorOrRole(
                    intent.initiatedByUserId(), ROLE_ADMIN, ROLE_SUPPORT));
    Payment payment = outcome.payment();
    if (outcome.alreadyCompleted()) {
      return result(payment, true, null);
    }
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> {
          postCompletionMovements(payment, intent);
          publishAfterCommit(
              new PaymentCompletedEvent(payment.paymentReference(), intent.payerUserId()));
          return result(payment, false, null);
        });
  }

  /** Releases held funds after an explicit biller failure; UNKNOWN is never auto-refunded. */
  @Transactional
  public PaymentExecutionResult fail(UUID paymentId, String reason) {
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    actorProvider.requireActorOrRole(intent.initiatedByUserId(), ROLE_ADMIN, ROLE_SUPPORT);
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> failInTransaction(payment, intent, reason));
  }

  /** Records a payer's refund request for a settled payment without moving funds. */
  @Transactional
  public Payment requestRefund(UUID paymentId, String reason) {
    actorProvider.requireRole(ROLE_CUSTOMER);
    UUID actorId = actorProvider.requireActorId();
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    if (!intent.payerUserId().equals(actorId)) {
      throw new AccessDeniedException("Only the payment payer can request a refund");
    }
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> {
          requireNonBlankReason(reason, "Refund request reason must not be blank");
          if (payment.status() == PaymentStatus.REFUND_REQUESTED) {
            PaymentStateTransition latest = payment.stateHistory().getLast();
            if (latest.fromStatus() == PaymentStatus.COMPLETED && latest.reason().equals(reason)) {
              return payment;
            }
            throw new InvalidPaymentTransitionException(
                payment.status(), PaymentStatus.REFUND_REQUESTED, "A refund request is pending");
          }
          Payment requested =
              paymentLifecycleService.transitionPayment(
                  paymentId, PaymentStatus.REFUND_REQUESTED, reason);
          auditService.log(
              AUDIT_REFUND_REQUESTED, ENTITY_TYPE_PAYMENT, payment.paymentReference(), reason);
          publishAfterCommit(
              new PaymentRefundRequestedEvent(
                  payment.paymentReference(), intent.payerUserId(), reason));
          return requested;
        });
  }

  /** Rejects a pending refund request and restores the payment to its completed state. */
  @Transactional
  public Payment rejectRefundRequest(UUID paymentId, String reason) {
    actorProvider.requireRole(ROLE_SUPPORT);
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> {
          if (payment.status() != PaymentStatus.REFUND_REQUESTED) {
            throw new InvalidPaymentTransitionException(payment.status(), PaymentStatus.COMPLETED);
          }
          requireNonBlankReason(reason, "Refund rejection reason must not be blank");
          Payment rejected =
              paymentLifecycleService.transitionPayment(paymentId, PaymentStatus.COMPLETED, reason);
          auditService.log(
              AUDIT_REFUND_REJECTED, ENTITY_TYPE_PAYMENT, payment.paymentReference(), reason);
          publishAfterCommit(
              new PaymentRefundRejectedEvent(
                  payment.paymentReference(), intent.payerUserId(), reason));
          return rejected;
        });
  }

  /**
   * Approves a pending refund request, reverses its financial postings, and records the outcome.
   */
  @Transactional
  public PaymentExecutionResult refundCompleted(UUID paymentId, String reason) {
    actorProvider.requireRole(ROLE_SUPPORT);
    Payment payment = paymentLifecycleService.getPaymentForUpdate(paymentId);
    PaymentIntentEntity intent = requireIntent(paymentId);
    return withMdc(
        payment.paymentReference(),
        intent.billerCode(),
        () -> refundInTransaction(payment, intent, reason));
  }

  private PaymentExecutionResult startPaymentInTransaction(
      PaymentRequest request, boolean markSentToBiller) {
    UUID actorId = actorProvider.requireActorId();
    if (!actorId.equals(request.initiatedByUserId())) {
      throw new AccessDeniedException("Initiator must match the authenticated actor");
    }
    Optional<Payment> existing =
        paymentLifecycleService.findByIdempotencyKey(request.idempotencyKey());
    if (existing.isPresent()) {
      return replayExisting(request, existing.get());
    }

    LockedParticipants participants =
        lockParticipants(request.payerUserId(), request.initiatedByUserId());
    AccountProfile payer = participants.payer();
    AccountProfile initiator = participants.initiator();
    validateParticipants(request, payer, initiator);

    ServiceRules serviceRules = requireActiveService(request);
    boolean agentInitiated = initiator.role() == AccountRole.AGENT;
    FeeBreakdown fee =
        feeCalculator.calculate(
            request.billerCode(), request.serviceCategory(), request.billAmount(), agentInitiated);

    Instant now = clock.instant();
    FraudProperties fraudProperties = fraudPolicyProvider.currentPolicy();
    PaymentAccountingDay accountingDay =
        PaymentAccountingDay.containing(now, fraudProperties.accountingZone());
    RiskMetrics riskMetrics =
        riskDataRepository.fetchRiskMetrics(
            request.payerUserId(),
            request.initiatedByUserId(),
            accountingDay.startInclusive(),
            accountingDay.endExclusive(),
            now.minus(fraudProperties.velocityWindow()));
    PaymentRiskContext context =
        new PaymentRiskContext(
            request.payerUserId(),
            fee.billAmount(),
            riskMetrics.dailyPrincipalTotal(),
            riskMetrics.recentAttemptCount(),
            payer.verificationLevel(),
            payer.active() && initiator.active(),
            payer.manuallyBlocked() || initiator.manuallyBlocked(),
            laterBlock(payer.velocityBlockedUntil(), initiator.velocityBlockedUntil()),
            now,
            new ServiceAmountBounds(serviceRules.minAmount(), serviceRules.maxAmount()));

    Payment payment =
        new Payment(
            UUID.randomUUID(),
            request.paymentReference(),
            request.idempotencyKey(),
            new PaymentAmounts(fee.billAmount(), fee.serviceFee(), fee.agentCommission()),
            clock);

    Optional<FraudRejection> rejection = fraudCheckChain.evaluate(context);
    if (rejection.isPresent()) {
      FraudRejection fraudRejection = rejection.get();
      if (fraudRejection.code() == FraudRejectionCode.VELOCITY_LIMIT_EXCEEDED) {
        accountsService.blockForVelocity(
            request.initiatedByUserId(),
            now.plus(fraudPolicyProvider.currentPolicy().velocityBlockDuration()),
            fraudRejection.message());
      }
      payment.transitionTo(PaymentStatus.REJECTED, fraudRejection.message());
      return result(
          persistWithIntent(payment, request, serviceRules.serviceId(), now),
          false,
          fraudRejection);
    }

    if (!accountsService.tryPlaceHold(
        request.payerUserId(),
        fee.totalAmount(),
        request.paymentReference(),
        "Reserve bill amount and service fee")) {
      FraudRejection insufficientFunds =
          new FraudRejection(
              FraudRejectionCode.INSUFFICIENT_FUNDS, "Wallet has insufficient available funds");
      payment.transitionTo(PaymentStatus.REJECTED, insufficientFunds.message());
      return result(
          persistWithIntent(payment, request, serviceRules.serviceId(), now),
          false,
          insufficientFunds);
    }

    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds held before biller request");
    if (markSentToBiller) {
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Payment request dispatched to biller");
    }
    return result(persistWithIntent(payment, request, serviceRules.serviceId(), now), false, null);
  }

  private Payment persistWithIntent(
      Payment payment, PaymentRequest request, UUID serviceId, Instant now) {
    Payment persisted = paymentLifecycleService.persistNewPayment(payment, request, serviceId);
    intentRepository.save(PaymentIntentEntity.create(request, persisted.id(), now));
    return persisted;
  }

  private void postCompletionMovements(Payment payment, PaymentIntentEntity intent) {
    boolean hasAgentCommission =
        payment.agentCommission().signum() > 0
            && !intent.initiatedByUserId().equals(intent.payerUserId());
    if (hasAgentCommission) {
      accountsService.lockAccount(intent.initiatedByUserId());
    }
    accountsService.captureHold(
        intent.payerUserId(),
        payment.totalAmount(),
        payment.paymentReference(),
        "Capture held amount after biller confirmation");
    if (payment.serviceFee().signum() > 0) {
      accountsService.recordFeeRevenue(
          payment.serviceFee(), payment.paymentReference(), "Recognize completed payment fee");
    }
    if (hasAgentCommission) {
      accountsService.creditAgentCommission(
          intent.initiatedByUserId(),
          payment.agentCommission(),
          payment.paymentReference(),
          "Pay agent commission after payment completion");
    }
  }

  private PaymentExecutionResult failInTransaction(
      Payment payment, PaymentIntentEntity intent, String reason) {
    if (payment.status() == PaymentStatus.REFUNDED) {
      return result(payment, true, null);
    }
    Payment failed =
        paymentLifecycleService.transitionPayment(payment.id(), PaymentStatus.FAILED, reason);
    accountsService.releaseHold(
        intent.payerUserId(),
        payment.totalAmount(),
        payment.paymentReference(),
        "Release held funds after confirmed biller failure");
    Payment refunded =
        paymentLifecycleService.transitionPayment(
            failed.id(), PaymentStatus.REFUNDED, "Failed payment hold released");
    publishAfterCommit(new PaymentFailedEvent(payment.paymentReference(), intent.payerUserId()));
    return result(refunded, false, null);
  }

  private PaymentExecutionResult refundInTransaction(
      Payment payment, PaymentIntentEntity intent, String reason) {
    if (payment.status() == PaymentStatus.REFUNDED) {
      if (wasRefundedFromRequest(payment)) {
        return result(payment, true, null);
      }
      throw new InvalidPaymentTransitionException(payment.status(), PaymentStatus.REFUNDED);
    }
    if (payment.status() != PaymentStatus.REFUND_REQUESTED) {
      throw new InvalidPaymentTransitionException(payment.status(), PaymentStatus.REFUNDED);
    }
    requireNonBlankReason(reason, "Refund reason must not be blank");
    boolean hasAgentCommission =
        payment.agentCommission().signum() > 0
            && !intent.initiatedByUserId().equals(intent.payerUserId());
    if (hasAgentCommission) {
      accountsService.lockAccount(intent.initiatedByUserId());
    }
    accountsService.creditRefund(
        intent.payerUserId(), payment.totalAmount(), payment.paymentReference(), reason);
    if (payment.serviceFee().signum() > 0) {
      accountsService.reverseFeeRevenue(payment.serviceFee(), payment.paymentReference(), reason);
    }
    if (hasAgentCommission) {
      accountsService.reverseAgentCommission(
          intent.initiatedByUserId(),
          payment.agentCommission(),
          payment.paymentReference(),
          reason);
    }
    Payment refunded =
        paymentLifecycleService.transitionPayment(payment.id(), PaymentStatus.REFUNDED, reason);
    auditService.log(
        AUDIT_REFUND_APPROVED, ENTITY_TYPE_PAYMENT, payment.paymentReference(), reason);
    publishAfterCommit(new PaymentRefundedEvent(payment.paymentReference(), intent.payerUserId()));
    return result(refunded, false, null);
  }

  private PaymentExecutionResult replayExisting(PaymentRequest request, Payment payment) {
    PaymentIntentEntity intent = requireIntent(payment.id());
    return replayExisting(request, payment, intent);
  }

  private PaymentExecutionResult replayExisting(
      PaymentRequest request, Payment payment, PaymentIntentEntity intent) {
    if (!intent.matches(request) || payment.billAmount().compareTo(request.billAmount()) != 0) {
      throw new IdempotencyKeyConflictException();
    }
    return result(payment, true, null);
  }

  private void validateParticipants(
      PaymentRequest request, AccountProfile payer, AccountProfile initiator) {
    if (payer.role() != AccountRole.CUSTOMER) {
      throw new IllegalArgumentException("Payment payer must have the CUSTOMER role");
    }
    if (request.payerUserId().equals(request.initiatedByUserId())) {
      actorProvider.requireRole(ROLE_CUSTOMER);
    } else {
      actorProvider.requireRole(ROLE_AGENT);
      if (initiator.role() != AccountRole.AGENT) {
        throw new IllegalArgumentException("Payment initiator must have the AGENT role");
      }
    }
  }

  private ServiceRules requireActiveService(PaymentRequest request) {
    ServiceRules serviceRules =
        billerCatalogService.rules(request.billerCode(), request.serviceCategory().name());
    if (!serviceRules.billerActive() || !serviceRules.serviceActive()) {
      throw new BillerValidationException(
          "Biller or service is inactive: "
              + request.billerCode()
              + "/"
              + request.serviceCategory());
    }
    return serviceRules;
  }

  private LockedParticipants lockParticipants(UUID payerUserId, UUID initiatedByUserId) {
    if (payerUserId.equals(initiatedByUserId)) {
      AccountProfile actor = accountsService.lockAccount(payerUserId);
      return new LockedParticipants(actor, actor);
    }
    if (payerUserId.compareTo(initiatedByUserId) < 0) {
      AccountProfile payer = accountsService.lockAccount(payerUserId);
      AccountProfile initiator = accountsService.lockAccount(initiatedByUserId);
      return new LockedParticipants(payer, initiator);
    }
    AccountProfile initiator = accountsService.lockAccount(initiatedByUserId);
    AccountProfile payer = accountsService.lockAccount(payerUserId);
    return new LockedParticipants(payer, initiator);
  }

  private record LockedParticipants(AccountProfile payer, AccountProfile initiator) {}

  private PaymentIntentEntity requireIntent(UUID paymentId) {
    return intentRepository
        .findByPaymentId(paymentId)
        .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND + paymentId));
  }

  private static PaymentExecutionResult result(
      Payment payment, boolean duplicate, FraudRejection rejection) {
    return new PaymentExecutionResult(payment, duplicate, Optional.ofNullable(rejection));
  }

  private static Instant laterBlock(Instant first, Instant second) {
    if (first == null) {
      return second;
    }
    if (second == null || first.isAfter(second)) {
      return first;
    }
    return second;
  }

  private void publishAfterCommit(Object event) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      eventPublisher.publishEvent(event);
      return;
    }
    String paymentReference = MDC.get(MDC_PAYMENT_REFERENCE);
    String billerCode = MDC.get(MDC_BILLER_CODE);
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            if (paymentReference == null || billerCode == null) {
              eventPublisher.publishEvent(event);
              return;
            }
            withMdc(
                paymentReference,
                billerCode,
                () -> {
                  eventPublisher.publishEvent(event);
                  return null;
                });
          }
        });
  }

  private static <T> T withMdc(String paymentReference, String billerCode, Supplier<T> action) {
    String previousReference = MDC.get(MDC_PAYMENT_REFERENCE);
    String previousBiller = MDC.get(MDC_BILLER_CODE);
    MDC.put(MDC_PAYMENT_REFERENCE, paymentReference);
    MDC.put(MDC_BILLER_CODE, billerCode);
    try {
      return action.get();
    } finally {
      restoreMdc(MDC_PAYMENT_REFERENCE, previousReference);
      restoreMdc(MDC_BILLER_CODE, previousBiller);
    }
  }

  private static void requireNonBlankReason(String reason, String message) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException(message);
    }
  }

  private static boolean wasRefundedFromRequest(Payment payment) {
    return !payment.stateHistory().isEmpty()
        && payment.stateHistory().getLast().fromStatus() == PaymentStatus.REFUND_REQUESTED;
  }

  private static void restoreMdc(String key, String value) {
    if (value == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, value);
    }
  }
}
