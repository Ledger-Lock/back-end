# Architecture Decision Records (ADRs)

This directory records the key architectural decisions made during the design and implementation of **LedgerLock**
(`ledger-lock/back-end`).

| ID                                                                          | Title                                                        | Status   |
|:----------------------------------------------------------------------------|:-------------------------------------------------------------|:---------|
| [ADR-001](./ADR-001-modular-monolith-architecture.md)                       | Modular Monolith Architecture with ArchUnit Boundaries       | Accepted |
| [ADR-002](./ADR-002-append-only-ledger-and-pessimistic-locking.md)          | Append-Only Immutable Ledger and Pessimistic Row Locking     | Accepted |
| [ADR-003](./ADR-003-self-contained-stateless-jwt-security.md)               | Self-Contained Stateless JWT RBAC and System Actor Execution | Accepted |
| [ADR-004](./ADR-004-multi-protocol-biller-adapter-isolation.md)             | Multi-Protocol Biller Integration via Adapter Isolation      | Accepted |
| [ADR-005](./ADR-005-kafka-event-driven-notifications-and-reconciliation.md) | Kafka Event-Driven Notifications and Nightly Reconciliation  | Accepted |
