package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentLedgerView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentTransitionView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Service
class PaymentQueryServiceImpl implements PaymentQueryService {

  private static final String PAYMENT_NOT_FOUND = "Payment not found: ";

  private final PaymentRepository paymentRepository;
  private final PaymentIntentRepository intentRepository;
  private final AccountsService accountsService;
  private final Clock clock;

  PaymentQueryServiceImpl(
      PaymentRepository paymentRepository,
      PaymentIntentRepository intentRepository,
      AccountsService accountsService,
      Clock clock) {
    this.paymentRepository = paymentRepository;
    this.intentRepository = intentRepository;
    this.accountsService = accountsService;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public PaymentView getPaymentView(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference must not be blank");
    }
    PaymentEntity entity =
        paymentRepository
            .findByPaymentReference(paymentReference)
            .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND + paymentReference));
    PaymentIntentEntity intent =
        intentRepository
            .findByPaymentId(entity.id())
            .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND + entity.id()));
    Payment payment = entity.toDomain(clock);
    List<LedgerEntry> entries =
        accountsService.getEntriesForPaymentReference(payment.paymentReference());
    return toPaymentView(payment, intent, entries);
  }

  private static final UUID EMPTY_UUID_PLACEHOLDER = new UUID(0L, 0L);

  @Override
  @Transactional(readOnly = true)
  public Page<PaymentSummary> searchPayments(
      UUID actorId, PaymentStatus status, String billerCode, String query, Pageable pageable) {
    String normalizedBiller = billerCode == null ? "" : billerCode.trim().toUpperCase(Locale.ROOT);
    String normalizedQuery = query == null ? "" : query.trim();
    List<UUID> matchingPayerIds =
        normalizedQuery.isEmpty()
            ? List.of()
            : accountsService.findAccountIdsMatching(normalizedQuery);
    boolean hasMatchingPayers = !matchingPayerIds.isEmpty();
    List<UUID> safePayerIds =
        hasMatchingPayers ? matchingPayerIds : List.of(EMPTY_UUID_PLACEHOLDER);
    return paymentRepository.searchPayments(
        actorId,
        status,
        normalizedBiller,
        normalizedQuery,
        hasMatchingPayers,
        safePayerIds,
        pageable);
  }

  static PaymentView toPaymentView(
      Payment payment, PaymentIntentEntity intent, List<LedgerEntry> entries) {
    List<PaymentTransitionView> history =
        payment.stateHistory().stream()
            .map(
                t ->
                    new PaymentTransitionView(
                        t.fromStatus(), t.toStatus(), t.reason(), t.transitionedAt()))
            .toList();
    List<PaymentLedgerView> ledgerEntries =
        entries.stream().map(PaymentQueryServiceImpl::toLedgerView).toList();

    return new PaymentView(
        payment.id(),
        payment.paymentReference(),
        payment.idempotencyKey(),
        intent.payerUserId(),
        intent.initiatedByUserId(),
        intent.billerCode(),
        intent.serviceCategory(),
        intent.customerIdentifier(),
        payment.billAmount(),
        payment.serviceFee(),
        payment.totalAmount(),
        payment.agentCommission(),
        payment.status(),
        payment.billerTransactionId(),
        payment.retryCount(),
        payment.nextRetryAt(),
        false,
        null,
        null,
        history,
        ledgerEntries);
  }

  @Override
  @Transactional(readOnly = true)
  public List<ReconciliationPaymentRecord> findPaymentsForBillerInRange(
      String billerCode, Instant startInclusive, Instant endExclusive) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    Objects.requireNonNull(startInclusive, "startInclusive must not be null");
    Objects.requireNonNull(endExclusive, "endExclusive must not be null");
    String normalized = billerCode.trim().toUpperCase(Locale.ROOT);
    List<PaymentEntity> entities =
        paymentRepository.findByBillerCodeAndCreatedAtBetween(
            normalized, startInclusive, endExclusive);
    return toReconciliationRecords(entities);
  }

  @Override
  @Transactional(readOnly = true)
  public List<ReconciliationPaymentRecord> findPaymentsByReferences(Collection<String> references) {
    if (references == null || references.isEmpty()) {
      return List.of();
    }
    List<PaymentEntity> entities = paymentRepository.findByPaymentReferenceIn(references);
    return toReconciliationRecords(entities);
  }

  private List<ReconciliationPaymentRecord> toReconciliationRecords(List<PaymentEntity> entities) {
    if (entities.isEmpty()) {
      return List.of();
    }
    List<UUID> paymentIds = entities.stream().map(PaymentEntity::id).toList();
    Map<UUID, PaymentIntentEntity> intentsByPaymentId =
        intentRepository.findByPaymentIdIn(paymentIds).stream()
            .collect(Collectors.toMap(PaymentIntentEntity::paymentId, Function.identity()));
    return entities.stream()
        .map(
            entity -> {
              PaymentIntentEntity intent = intentsByPaymentId.get(entity.id());
              String code = intent == null ? null : intent.billerCode();
              Payment domain = entity.toDomain(clock);
              return new ReconciliationPaymentRecord(
                  domain.id(),
                  domain.paymentReference(),
                  code,
                  domain.billAmount(),
                  domain.totalAmount(),
                  domain.status(),
                  domain.billerTransactionId(),
                  entity.createdAt());
            })
        .toList();
  }

  private static PaymentLedgerView toLedgerView(LedgerEntry entry) {
    return new PaymentLedgerView(
        entry.id(),
        entry.walletId(),
        entry.accountCode(),
        entry.type().name(),
        entry.amount(),
        entry.reason(),
        entry.availableAfter(),
        entry.heldAfter(),
        entry.createdAt());
  }
}
