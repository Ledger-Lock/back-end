# LedgerLock (`ledger-lock/back-end`) — Phase 1 Design Pack

This directory contains the architectural and behavioral models for **LedgerLock**, organized by view:

| Artifact                             | File                                                         | Scope                                                                                                                                                                                                                                                                                                                 |
|:-------------------------------------|:-------------------------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Use Case Diagram**                 | [`01-use-case-diagram.md`](./01-use-case-diagram.md)         | Actor boundaries (`Customer`, `Retail Agent`, `Customer Support`, `System Admin`, `External Billers`, `Nightly Scheduler`) mapped to `FR-1` through `FR-29`.                                                                                                                                                          |
| **Domain Class Diagram**             | [`02-domain-class-diagram.md`](./02-domain-class-diagram.md) | Modular monolith packages, Strategy (`FeeCalculator`), Chain of Responsibility (`FraudRule`), Adapter (`BillerAdapter`), and immutable `LedgerEntry` domain model.                                                                                                                                                    |
| **Sequence Diagrams**                | [`03-sequence-diagrams.md`](./03-sequence-diagrams.md)       | End-to-end synchronous bill payment, TopUpNet async callback and timeout re-query flow, automatic release after confirmed failure, and payer-requested post-completion refunds with support approval or rejection.                                                                                                    |
| **Payment State Machine**            | [`04-state-machine.md`](./04-state-machine.md)               | Valid `PaymentStatus` transitions, including payer refund requests, support rejection or approval, and compensating ledger postings.                                                                                                                                                                                  |
| **Entity-Relationship (ER) Diagram** | [`05-er-diagram.md`](./05-er-diagram.md)                     | PostgreSQL 17 relational schema (`users`, `wallets`, `ledger_entries`, `billers`, `biller_services`, `biller_input_fields`, `payments`, `payment_intents`, `payment_state_history`, `agent_commission_recoveries`, `biller_callbacks`, `netco_batch_items`, `audit_logs`, `notifications`, `reconciliation_reports`). |
| **Financial Ledger & Risk Rules**    | [`06-financial-ledger.md`](./06-financial-ledger.md)         | Wallet posting rules, commission recovery, refund accounting, idempotency, fraud limits, and migration ordering.                                                                                                                                                                                                      |

---

## Core Design Patterns Applied

1. **Adapter Pattern (`integration`):** `BillerAdapter` isolates `ElectroCo` (REST/JSON), `AquaCo` (SOAP/XML),
   `TopUpNet` (Async REST + Webhook), and `NetCo` behind a single contract (`inquire`, `pay`, `queryPayment`). Adding a
   new biller or upgrading ElectroCo API v2 requires **zero changes** outside `integration` and configuration.
2. **Chain of Responsibility (`fraud`):** `FraudCheckChain` executes ordered `FraudRule` beans (`AccountStatusRule` ->
   `VelocityAbuseRule` -> `SingleTransactionLimitRule` -> `DailyPaymentLimitRule`) prior to holding wallet funds.
3. **Strategy Pattern (`fees`):** `FeeCalculator` resolves the active `FeeStrategy` per `ServiceCategory` (`FIXED`,
   `PERCENTAGE_WITH_MIN`, `TIERED`) after checking `PromotionService` (`0.00` EGP waiver), and computes `40%` retail
   agent commission via `BigDecimal` (`RoundingMode.HALF_UP`), credited upon payment completion.
4. **Immutable Append-Only Ledger (`accounts`):** `Wallet.availableBalance` and `Wallet.heldBalance` are never mutated
   without appending a corresponding `LedgerEntry` (`TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`, `REFUND`,
   `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`) inside the same `@Transactional` boundary
   alongside an immutable `AuditLog`. Platform fee revenue is recorded under the `FEE_REVENUE` system account.
5. **Transactional Outbox / Domain Events (`payment` -> `notifications`):** `PaymentCompletedEvent` and
   `PaymentFailedEvent` trigger asynchronous SMS/push notifications with up to 3 retries (`UNDELIVERED` on exhaustion)
   without ever rolling back a settled financial transaction.
