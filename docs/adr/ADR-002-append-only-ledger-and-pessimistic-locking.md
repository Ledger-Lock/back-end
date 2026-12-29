# ADR-002: Append-Only Immutable Ledger and Pessimistic Row Locking

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

Digital wallet operations (top-ups, payment holds, captures, releases, refunds, and retail agent commissions) face
concurrent payment requests, duplicate retries, and async webhook races. Updating wallet balance columns directly
without an immutable audit trail creates reconciliation blind spots, while optimistic locking alone causes high retry
churn under concurrent payments for the same wallet or daily limit window.

## Decision

1. **Append-Only Ledger:** Every wallet or system balance change appends an immutable `LedgerEntry` (`TOP_UP`, `HOLD`,
   `RELEASE`, `CAPTURE`, `FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`, `REFUND`)
   inside the same `@Transactional` boundary as the wallet update and an `audit_logs` record. PostgreSQL
   `BEFORE UPDATE OR DELETE` triggers enforce immutability at the database level on `ledger_entries`, `audit_logs`, and
   `payment_state_history`.
2. **Money Precision:** All monetary values use `java.math.BigDecimal` (`RoundingMode.HALF_UP`, scale 2,
   `NUMERIC(19,2)`). Floating-point types (`double`, `float`) are forbidden and blocked by ArchUnit.
3. **Deterministic Pessimistic Locking & Split I/O:** Lock acquisition follows a strict DAG
   (`pg_advisory_xact_lock(idempotencyKey)` -> `payments FOR UPDATE` -> `users FOR UPDATE` in ascending UUID order ->
   `agent_commission_recoveries` -> `wallets FOR UPDATE`). External biller HTTP/SOAP calls execute **outside** any
   database transaction between TX 1 (`FUNDS_HELD -> SENT_TO_BILLER`) and TX 2 (`COMPLETED` / `FAILED -> REFUNDED` /
   `UNKNOWN`).

## Consequences

- **Positive:** Eliminates double charges, negative balances, and deadlocks under concurrency while preventing external
  biller latency (10s timeouts) from holding database locks or exhausting connection pools.
- **Negative:** Serializes concurrent requests targeting the exact same payer wallet, trading per-user throughput for
  strict consistency.
