# ADR-001: Modular Monolith Architecture with ArchUnit Boundaries

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

LedgerLock delivers digital wallet custody, biller catalog management, multi-protocol biller integrations, fraud
evaluation, fee/commission calculation, payment lifecycle orchestration, audit trails, event-driven notifications, and
settlement reconciliation. A distributed microservices layout would introduce cross-service distributed transactions
(2PC/Saga complexity across wallet holds and payment states) and heavy local/CI infrastructure overhead, whereas an
unstructured monolith risks tight coupling between biller protocols, financial ledger tables, and business rules.

## Decision

Structure the backend as a **Modular Monolith** under `tech.eyadsharkawy.ledgerlock` with ten focused domain packages
(`accounts`, `audit`, `catalog`, `fees`, `fraud`, `integration`, `notifications`, `payment`, `reconciliation`,
`security`) plus shared `config`.

- JPA `@Entity` classes and Spring Data `JpaRepository` interfaces remain **package-private** inside their owning
  module.
- Cross-module collaboration happens only through explicit public service facades and detached DTO/domain records
  (`AccountsService`, `BillerCatalogService`, `BillerIntegrationService`, `PaymentQueryService`, `AuditService`).
- Module boundaries, acyclic slice dependencies, package-private persistence internals, and `BigDecimal`-only monetary
  fields are automatically enforced in CI via `ModularArchitectureTest` (ArchUnit).

## Consequences

- **Positive:** Single ACID database transaction boundary for wallet holds, ledger entries, payment transitions, and
  audit logs; zero network serialization overhead between core modules; clear path to extract `notifications` or
  `reconciliation` into standalone services if traffic scales independently.
- **Negative:** Requires disciplined PR review and ArchUnit checks to prevent shortcut imports across module
  repositories.
