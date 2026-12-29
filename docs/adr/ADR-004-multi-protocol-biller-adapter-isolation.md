# ADR-004: Multi-Protocol Biller Integration via Adapter Isolation

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

LedgerLock integrates four heterogeneous utility billers: ElectroCo (REST/JSON with a v2 change request introducing
HMAC-SHA256 signing and piaster integer amounts), AquaCo (SOAP/XML), TopUpNet (asynchronous REST with webhook
callbacks), and NetCo (daily CSV batch export and settlement result ingestion). Coupling protocol details to `payment`
or `accounts` would make biller API upgrades risky and violate modifiability targets.

## Decision

- Define a uniform `BillerAdapter` interface (`inquire`, `pay`, `queryPayment`) and `BillerContract` DTOs inside
  `tech.eyadsharkawy.ledgerlock.integration`, selected dynamically by `BillerAdapterFactory` based on catalog
  configuration.
- Isolate protocol-specific clients, XML/CSV/HMAC helpers, and biller entities (`BillerCallbackEntity`,
  `NetCoBatchItemEntity`) inside `integration` sub-packages.
- Translate transport timeouts and 5xx errors inside `BillerIntegrationService` into normalized
  `BillerPaymentStatus.UNKNOWN`, and emit `BillerPaymentResultEvent` when async TopUpNet webhooks or NetCo CSV result
  files finalize a payment.
- Isolate ElectroCo v1 vs. v2 behind `ElectroCoProtocol` toggled by `ledgerlock.billers.electroco.version`.

## Consequences

- **Positive:** Upgrading ElectroCo to API v2 or onboarding a new biller requires zero code changes in `payment`,
  `accounts`, `fees`, or `fraud`; slow or failing billers cannot block unrelated billers.
- **Negative:** Adds a thin contract-mapping layer between `PaymentOrchestrationService` and biller-specific adapters.
