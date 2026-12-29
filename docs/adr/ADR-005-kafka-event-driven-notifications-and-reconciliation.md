# ADR-005: Kafka Event-Driven Notifications and Nightly Reconciliation

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

Payment completion, failure, and refund notifications (`SMS` and `PUSH`) must tolerate simulated gateway outages with up
to 3 retry attempts (`1m`, `5m`, `15m`) before marking a message `UNDELIVERED`—and a notification failure must never
roll back a settled financial payment. Separately, daily biller settlement files must be audited against LedgerLock
records without coupling `reconciliation` to `payment` JPA entities or `integration` adapters.

## Decision

1. **After-Commit Kafka Pipeline:** `PaymentExecutionService` publishes domain events (`PaymentCompletedEvent`,
   `PaymentFailedEvent`, `PaymentRefundedEvent`, `PaymentRefundRequestedEvent`, `PaymentRefundRejectedEvent`) strictly
   via `TransactionSynchronization.afterCommit()`. `PaymentKafkaEventPublisher` serializes them to `PaymentEventMessage`
   JSON on dedicated Kafka topics (`ledgerlock.payments.*`) and catches/logs broker exceptions so Kafka unavailability
   never interrupts payment API responses.
2. **Decoupled `notifications` Consumer & Retry Scheduler:** `PaymentNotificationConsumer` consumes Kafka topics into
   its own local event DTO (maintaining zero compile dependency on `payment`), idempotently persists `SMS` and `PUSH`
   rows in `notifications` (`uq_notifications_payment_event_channel`), attempts immediate delivery, and relies on
   `NotificationRetryScheduler` to retry `PENDING` rows up to 3 times before transitioning to `UNDELIVERED`.
3. **Read-Only `reconciliation` Boundary:** `ReconciliationService` reads payment projections exclusively through
   `PaymentQueryService` and biller metadata through `BillerCatalogService`, parses CSV rows via `SettlementCsvParser`,
   flags `MISSING_IN_LEDGERLOCK`, `MISSING_IN_BILLER_FILE`, `STATUS_MISMATCH`, and `AMOUNT_MISMATCH`, stores reports in
   `reconciliation_reports` (`jsonb`), and writes an `audit_logs` record.

## Consequences

- **Positive:** Settled wallet transactions are completely isolated from notification gateway and Kafka broker failures;
  `notifications` can be scaled or extracted into a standalone consumer service without changing `payment`.
- **Negative:** Adds eventual consistency between payment settlement and notification creation (covered by `Awaitility`
  in Kafka integration/E2E tests).
