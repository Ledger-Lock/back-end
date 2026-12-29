# LedgerLock — Final University Project Report

**Digital Wallet and Utility Bill-Payment Backend Platform (PayLink Specification)**

| Field                                        | Value                                                                                                  |
|:---------------------------------------------|:-------------------------------------------------------------------------------------------------------|
| Repository                                   | `Ledger-Lock/back-end` (`tech.eyadsharkawy.ledgerlock`)                                                |
| Audited Branch / Commit                      | `feat/wallet-balance` (`b9889b7`, 2026-12-18)                                                          |
| Team Contributors (per `docs/prompt-log.md`) | Eyad, Mariem / Mariam, Lojyn                                                                           |
| Technology Stack                             | Java 25, Spring Boot 4.1.2, PostgreSQL 17, Apache Kafka 3.9.0, Docker                                  |
| Report Date                                  | 2026-12-18                                                                                             |
| Report Basis                                 | Strictly evidence-based audit of actual repository code, configs, migrations, tests, and saved reports |

---

## 1. Executive Summary

LedgerLock is a Java 25 and Spring Boot 4.1.2 modular monolith implementing an Egyptian EGP digital wallet and utility
bill-payment backend aligned with the PayLink specification. Its primary engineering goals are zero double charges, zero
negative wallet balances, immutable financial auditability, fault isolation across heterogeneous external billers, and
automated quality gates across CI/CD.

All findings in this report are verified directly against the repository at commit `b9889b7` (branch
`feat/wallet-balance`). Documentation claims were cross-checked against production Java source files, Flyway SQL
migrations (`V1`–`V10`), GitHub Actions workflows, Testcontainers test sources, saved Surefire/JaCoCo reports, and
`docs/prompt-log.md`.

**Verified Key Metrics:**

- **Codebase:** 177 main Java files across 11 sub-packages (10 domain modules + shared `config`), plus 57 test Java
  files.
- **Automated Tests (saved local Surefire reports, `2026-12-18 02:57–02:59`):** 47 test suites, 230 tests, 0 failures, 0
  errors, 0 skipped.
- **Code Coverage (saved `target/site/jacoco/jacoco.csv`, `2026-12-18 02:59`):** 91.19% line (`3,654 / 4,007`), 72.27%
  branch (`912 / 1,262`), 91.20% instruction (`15,934 / 17,472`), 93.36% method (`858 / 919`), and 99.55% class
  (`222 / 223`).
- **Load Performance (GitHub Actions CI `run #50199427194`, native Linux):** `100.003 req/s` sustained over 60 seconds
  (`6,001` HTTP requests, `6,006` completed payments), `p95 = 70.79 ms` (target `< 500 ms`), `0.00%` error rate, and
  `0 / 0 / 0` post-load ledger invariants.
- **AI Collaboration (`docs/prompt-log.md`):** 56 recorded prompts (`36` Accepted = 64.29%, `9` Fixed = 16.07%, `0`
  Rejected = 0.00%, `11` Pending/Unverified = 19.64%).

**Key Honest Caveats Discovered During Audit:**

- No transactional outbox table exists; Kafka events are dispatched in memory via
  `TransactionSynchronization.afterCommit()`, so a JVM crash or broker outage immediately after commit can lose a
  notification event.
- Reconciliation is on-demand via REST (`POST /api/v1/reconciliation/reports`), not scheduled nightly as titled in
  `ADR-005`.
- `FR-24` (runtime config API) and `FR-28` (admin daily totals dashboard) are not implemented; `EMAIL` appears in the
  `V7` DB constraint without an email dispatcher.
- `POST /api/v1/callbacks/topupnet` is `permitAll` with deduplication (`dedupe_key`) but without cryptographic signature
  verification.
- Saved local `target/` reports predate HEAD `b9889b7` by approximately 3 hours, and no `final-report.md` draft existed
  in the repository prior to this report.

---

## 2. System and Architecture Overview

### 2.1 Architectural Style and Module Boundaries

LedgerLock uses a **single-process Modular Monolith** rather than microservices. This preserves a single ACID database
transaction boundary across wallet balance updates, ledger postings, payment transitions, and audit records while
avoiding distributed 2PC/Saga complexity.

Boundary enforcement is automated via ArchUnit in
`src/test/java/tech/eyadsharkawy/ledgerlock/ModularArchitectureTest.java`:

1. All top-level module slices (`tech.eyadsharkawy.ledgerlock.(*)..`) must be free of cycles.
2. `integration` cannot depend on `payment`, `accounts`, `notifications`, or `reconciliation`.
3. `accounts` cannot depend on `payment`, `integration`, `notifications`, or `reconciliation`.
4. `notifications` cannot depend on `integration`, `reconciliation`, or `accounts`.
5. `reconciliation` cannot depend on `integration`, `notifications`, or `accounts`.
6. Every `@Entity` and `JpaRepository` must be package-private (`notBePublic()`).
7. Floating-point fields (`double`, `Double`, `float`, `Float`) are forbidden in `accounts`, `fees`, `payment`, and
   `reconciliation`.

| Module           | Main Java Files | Responsibility                                                                                        | Key Classes                                                                                                                                                                                 |
|:-----------------|----------------:|:------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `accounts`       |              29 | Auth, profiles, admin account actions, EGP wallets, append-only ledger, commission recovery           | `AuthController`, `WalletController`, `AdminAccountsController`, `AccountsServiceImpl`, `domain/Wallet`, `domain/LedgerEntry`                                                               |
| `audit`          |               4 | Immutable compliance audit log (`audit_logs`) using `Propagation.MANDATORY`                           | `AuditService`, `AuditServiceImpl`, `AuditLogEntity`, `AuditLogRepository`                                                                                                                  |
| `catalog`        |              12 | Biller, service, and dynamic input-field rules with detached caching                                  | `BillerCatalogController`, `BillerCatalogService`, `BillerRulesLoader`, `BillerProtocol`                                                                                                    |
| `config`         |               3 | OpenAPI/Swagger metadata, `/` redirect, conditional scheduling                                        | `OpenApiConfig`, `OpenApiProperties`, `SchedulingConfiguration`                                                                                                                             |
| `fees`           |              12 | Strategy-based fees, clock-based promotions, 40% agent commission                                     | `FeeCalculator`, `FeeStrategy`, `ConfiguredPromotionService`, `FeeProperties`                                                                                                               |
| `fraud`          |              12 | Ordered pre-hold risk evaluation chain                                                                | `FraudCheckChain`, `AccountStatusRule`, `VelocityAbuseRule`, `SingleTransactionLimitRule`, `DailyPaymentLimitRule`                                                                          |
| `integration`    |              40 | Multi-protocol adapters (`aquaco`, `electroco`, `topupnet`, `netco`), HTTP factory, conditional mocks | `BillerAdapter`, `BillerAdapterFactory`, `BillerIntegrationService`, `ElectroCoAdapter`, `SoapXml`                                                                                          |
| `notifications`  |              14 | Kafka consumer, simulated SMS/Push dispatchers, retry scheduler, REST API                             | `PaymentNotificationConsumer`, `NotificationService`, `NotificationRetryScheduler`, `NotificationController`                                                                                |
| `payment`        |              37 | Inquiry, 2-TX idempotent orchestration, state machine, refunds, `UNKNOWN` re-queries, Kafka publisher | `PaymentOrchestrationService`, `PaymentExecutionService`, `PaymentLifecycleService`, `domain/Payment`, `domain/PaymentStatus`, `UnknownPaymentRetryScheduler`, `PaymentKafkaEventPublisher` |
| `reconciliation` |               8 | On-demand CSV settlement parser, discrepancy detection, JSONB reports                                 | `ReconciliationService`, `SettlementCsvParser`, `ReconciliationController`, `ReconciliationReportEntity`                                                                                    |
| `security`       |               5 | Stateless HS256 JWT, BCrypt, RBAC filter chain, system actor, dev header filter                       | `SecurityConfiguration`, `JwtTokenService`, `SecurityActorProvider`, `DevActorHeaderFilter`                                                                                                 |

*(Total: 176 files across sub-packages + `LedgerLockApplication.java` = 177 main Java files.)*

### 2.2 Database Schema (`V1`–`V10` Flyway Migrations)

PostgreSQL 17 stores all persistent state, managed by Flyway (`src/main/resources/db/migration/`):

- **V1:** `payments`, `payment_state_history` (`NUMERIC(19,2)`, `CHECK` constraints, `version BIGINT`).
- **V2:** `billers`, `biller_services`, `biller_input_fields`, `biller_callbacks` (`dedupe_key UNIQUE`),
  `netco_batch_items`, plus FK `payments.service_id`.
- **V3:** Seeds `ELECTROCO` (`ELECTRICITY`), `AQUACO` (`WATER`), `TOPUPNET` (`MOBILE_TOPUP`), and `NETCO` (`INTERNET`)
  with regex input rules.
- **V4:** `users` (seeds `ADMIN` system actor `00000000-0000-0000-0000-000000000001`), `wallets` (`currency='EGP'`),
  `ledger_entries`, `agent_commission_recoveries`, `audit_logs`, `payment_intents`, plus `BEFORE UPDATE OR DELETE`
  immutability triggers (`reject_immutable_record_mutation()`) on `ledger_entries`, `audit_logs`, and
  `payment_state_history`.
- **V5:** Adds `REFUND_REQUESTED` to status `CHECK` constraints.
- **V6:** Adds `chk_ledger_entry_account_type` separating wallet vs. system `account_code` movement types.
- **V7:** Creates `notifications` (unique `(payment_reference, event_type, channel)`) and `reconciliation_reports`
  (`discrepancies JSONB`).
- **V8:** Adds index `idx_ledger_entries_payment_reference` on `ledger_entries (payment_reference, created_at)`.
- **V9:** Adds `email`, `phone_number`, `full_name`, and `password_hash` with partial unique indexes on `users`.
- **V10:** Adds partial unique index `uq_ledger_topup_reference` on `ledger_entries (payment_reference)` where
  `entry_type = 'TOP_UP' AND payment_reference LIKE 'TOPUP:%'`.

### 2.3 Two-Transaction Payment Execution and Security Model

To avoid holding database locks during slow external biller calls (configured timeout `10s`),
`PaymentOrchestrationService.executePayment(...)` runs:

1. **Transaction 1 (`startAndMarkSentToBiller`):** Locks participants in ascending UUID order, checks idempotency
   (`Idempotency-Key`), evaluates `FraudCheckChain`, places wallet hold (or rejects), persists
   `INITIATED -> FUNDS_HELD -> SENT_TO_BILLER`, and commits.
2. **External Call (no DB transaction open):** Calls `BillerIntegrationService.pay(...)` using the resolved
   `BillerAdapter`. Timeouts and transport failures are normalized to `UNKNOWN`.
3. **Transaction 2 (`completeAndBuildView` / `fail` / `markUnknown`):** Captures funds + records `FEE_REVENUE` and
   `AGENT_COMMISSION` on `CONFIRMED`; releases hold (`FAILED -> REFUNDED`) on `REFUSED`; or marks `UNKNOWN` (keeping
   funds held for `UnknownPaymentRetryScheduler`, max 3 retries at `1m`, `5m`, `15m`).

Authentication (`SecurityConfiguration.java`) is self-contained stateless HS256 JWT (`SessionCreationPolicy.STATELESS`,
CSRF disabled). Public routes are `POST /api/v1/auth/register`, `POST /api/v1/auth/login`,
`POST /api/v1/callbacks/topupnet`, `/actuator/health`, Swagger/OpenAPI routes, `/`, and `/mock/**` (beans only exist
when `ledgerlock.mock.enabled=true`, default `false`). Admin account routes distinguish `SUPPORT` (`block`/`unblock`),
`SUPPORT`/`ADMIN` (`/api/v1/admin/accounts/**`), and `ADMIN` (other `/api/v1/admin/**`). `DevActorHeaderFilter` is
active only when `@Profile("!prod")` and `ledgerlock.security.dev-header-auth-enabled=true`.

### 2.4 Payment State Machine

Implemented in `payment/domain/PaymentStatus.java` and `payment/domain/Payment.java`:

- `INITIATED` -> `FUNDS_HELD` | `REJECTED`
- `FUNDS_HELD` -> `SENT_TO_BILLER`
- `SENT_TO_BILLER` -> `COMPLETED` | `FAILED` | `UNKNOWN`
- `UNKNOWN` -> `COMPLETED` | `FAILED` | `UNKNOWN` (bounded by `unknown-max-retries: 3`)
- `COMPLETED` -> `REFUND_REQUESTED`
- `REFUND_REQUESTED` -> `COMPLETED` | `REFUNDED`
- `FAILED` -> `REFUNDED`
- Terminal states: `REJECTED`, `REFUNDED`.

Every balance change on `Wallet` appends an immutable `LedgerEntry` (`TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`,
`FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`, `REFUND`) with `BigDecimal` scale 2
(`NUMERIC(19,2)`).

---

## 3. Architecture Decisions and Quality Attributes

### 3.1 Architecture Decision Records (`docs/adr/`)

| ADR       | Decision                                                                       | Alignment with Actual Code                                                                                                                                   |
|:----------|:-------------------------------------------------------------------------------|:-------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `ADR-001` | Modular monolith with ArchUnit boundaries                                      | **Verified** (`ModularArchitectureTest.java`, 11 packages)                                                                                                   |
| `ADR-002` | Append-only ledger, `BigDecimal`, deterministic pessimistic locking, split I/O | **Verified** (`Wallet.java`, `V4` triggers, `PaymentExecutionService.java`, `PaymentOrchestrationService.java`)                                              |
| `ADR-003` | Self-contained stateless JWT RBAC and `runAsSystem` system actor               | **Verified** (`SecurityConfiguration.java`, `JwtTokenService.java`, `SecurityActorProvider.java`, `DevActorHeaderFilter.java`)                               |
| `ADR-004` | Multi-protocol biller adapter isolation (`ElectroCoProtocol` v1/v2)            | **Verified** (`BillerAdapter.java`, `BillerAdapterFactory.java`, `ElectroCoAdapter.java`)                                                                    |
| `ADR-005` | Kafka event-driven notifications and reconciliation                            | **Partially aligned:** Kafka notifications match; title says "Nightly Reconciliation" but `ReconciliationService` is on-demand REST with no `@Scheduled` job |

### 3.2 Verified Quality Attributes

| Attribute           | Rating      | Code Evidence                                                                                                                                                                                                                            | Known Gaps                                                                                                                                                                              |
|:--------------------|:------------|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Security**        | Strong      | HS256 JWT + BCrypt; RBAC rules + `SecurityActorProvider`; XXE-hardened `SoapXml` (disables DOCTYPE, external entities, DTD/schema); `DevActorHeaderFilter` restricted to `!prod`; non-root `spring:spring` container user                | `POST /api/v1/callbacks/topupnet` lacks cryptographic signature verification; insecure dev default `JWT_SECRET` in `application.yaml` (required override in `docker-compose.prod.yaml`) |
| **Reliability**     | Strong      | 2-TX split across biller I/O; `UNKNOWN` never auto-refunded; DB immutability triggers (`V4`); deterministic UUID lock ordering; Kafka send errors logged without rolling back settlements; notification retry exhaustion (`UNDELIVERED`) | Not a true transactional outbox: post-commit Kafka dispatch is in memory, so crash/outage right after commit can lose notification events                                               |
| **Maintainability** | Strong      | ArchUnit rules; Spotless + Checkstyle + SonarQube CI; 91.19% line coverage; YAML `@ConfigurationProperties`; structured ECS JSON logging isolated to `prod`                                                                              | `PaymentExecutionService` is 619 lines handling start, complete, fail, and refund flows                                                                                                 |
| **Extensibility**   | Strong      | Adding a biller requires a new `BillerAdapter` bean + migration seed + YAML config; `ElectroCoProtocol` swaps v1/v2 via config; new `FeeStrategy`/`FraudRule` beans auto-register                                                        | Adding `EMAIL` notifications requires a new dispatcher and `NotificationService` wiring                                                                                                 |
| **Performance**     | Strong (CI) | Java 25 virtual threads, OSIV off, HikariCP max 40, JDBC batching 20, `-XX:+UseCompactObjectHeaders`, `V8` index, detached `ServiceRules` cache, consolidated TX1/TX2                                                                    | CI k6 run used `DEV_HEADER_AUTH=true` and `MOCK_BILLERS=true`; local WSL2 capped at 43.45 req/s due to virtual-disk `fsync()`                                                           |

---

## 4. Design Pattern Catalogue

| Pattern                     | Verification                                      | Exact Classes / Methods                                                                                                                                                                                                                      | Qualification & Notes                                                                                                                                                                  |
|:----------------------------|:--------------------------------------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Adapter**                 | Genuinely implemented                             | `BillerAdapter` (`billerCode`, `inquire`, `pay`, `queryPayment`); `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, `NetCoAdapter`                                                                                                     | Translates 4 incompatible protocols (REST/JSON, SOAP/XML, async REST+webhook, CSV batch) into unified `BillerContract` DTOs.                                                           |
| **Factory**                 | Genuinely implemented (Registry / Simple Factory) | `BillerAdapterFactory.forBiller(String)`; `BillerHttpClientFactory.create(String)`                                                                                                                                                           | Auto-registers Spring `BillerAdapter` beans by uppercase code, rejects duplicates, and builds isolated per-biller `RestClient` instances.                                              |
| **Strategy (Fees)**         | Genuinely implemented                             | `FeeStrategy` (`supportedCategories`, `calculate`); `FixedFeeStrategy`, `PercentageWithMinimumFeeStrategy`, `TieredInternetFeeStrategy`; `FeeCalculator`                                                                                     | Dispatches fee calculation dynamically via `EnumMap<ServiceCategory, FeeStrategy>` with clock-based promotion waivers.                                                                 |
| **Strategy (Protocol)**     | Genuinely implemented                             | `ElectroCoProtocol`; `ElectroCoV1Protocol`, `ElectroCoV2Protocol`; selected in `ElectroCoAdapter`                                                                                                                                            | Swaps ElectroCo REST wire format, signing, and amount encoding via `ledgerlock.billers.electroco.version`.                                                                             |
| **State**                   | Partial (Enum FSM)                                | `PaymentStatus.canTransitionTo(PaymentStatus)`; `Payment.transitionTo(...)`                                                                                                                                                                  | Enum constants define valid outgoing transitions; side effects (`retryCount`, `nextRetryAt`) stay inside `Payment.transitionTo(...)` rather than polymorphic state objects.            |
| **Chain of Responsibility** | Pipeline variant                                  | `FraudRule.evaluate(PaymentRiskContext)`; `FraudCheckChain`; `AccountStatusRule`, `VelocityAbuseRule`, `SingleTransactionLimitRule`, `DailyPaymentLimitRule`                                                                                 | Short-circuits on first `Optional<FraudRejection>` across an ordered `List<FraudRule>` instead of linked `nextHandler` pointers.                                                       |
| **Observer / Pub-Sub**      | Genuinely implemented (in-process + Kafka)        | `ApplicationEventPublisher` + `TransactionSynchronization.afterCommit()` -> `PaymentKafkaEventPublisher`; `BillerPaymentResultEvent` -> `BillerPaymentResultListener`; Kafka topics `ledgerlock.payments.*` -> `PaymentNotificationConsumer` | Decouples settlement from notification delivery and async biller callback handling. Note: `docs/design/README.md` overstates this as a "Transactional Outbox"; no outbox table exists. |

**Additional verified patterns:** Facade (`BillerIntegrationService`, `AccountsService`, `PaymentQueryService`),
Repository (package-private `JpaRepository` interfaces), Value Object / immutable records (`PaymentAmounts`,
`PaymentRetryState`, `FeeBreakdown`, `ServiceRules`, `LedgerEntry`, `WalletSnapshot`), and Guarded Idempotency
(`pg_advisory_xact_lock`, unique `idempotency_key`, `dedupe_key`, `V10` partial unique index).

---

## 5. Testing Strategy and Results

### 5.1 Test Suite Summary (Saved Surefire Reports)

- **Freshness caveat:** Saved `target/surefire-reports/TEST-*.xml` files were generated between `2026-12-18 02:57:56`
  and `02:59:30`, roughly 3 hours before HEAD `b9889b7` (`05:56:33 +0200`, documentation commit following PR #24
  `32dc885`).
- **Total:** `47` test suites, **`230` tests**, `0` failures, `0` errors, `0` skipped (`57` Java files under
  `src/test/java/`).

| Category                     | Infrastructure                                                                                         | Representative Suites (test counts)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
|:-----------------------------|:-------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Architecture                 | ArchUnit `1.5.1` (bytecode only)                                                                       | `ModularArchitectureTest` (`7`)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
| Pure Unit                    | JUnit 5 + Mockito                                                                                      | `WalletTest` (`10`), `PaymentTest` (`10`), `FeeCalculatorTest` (`8`), `FraudCheckChainTest` (`7`), `PaymentOrchestrationServiceTest` (`5`), `AuthControllerTest` (`5`), `PaymentAccountingDayTest` (`4`), `BillerAdapterFactoryTest` (`3`), `PaymentNotificationConsumerTest` (`3`), `SecurityConfigurationTest` (`2`), `SettlementCsvParserTest` (`2`)                                                                                                                                                                                                                                                                                                 |
| Integration (Testcontainers) | `@SpringBootTest` + `TestcontainersConfiguration` (`postgres:17-alpine`, `apache/kafka-native:latest`) | `AccountLedgerPersistenceTests` (`18`), `PaymentFinancialLifecycleTests` (`18`), `PaymentLifecyclePersistenceTests` (`14`), `WalletTopUpControllerTest` (`11`), `ElectroCoV2Test` (`9`), `ElectroCoV1Test` (`7`), `AquaCoTest` (`7`), `CatalogApiTest` (`6`), `AccountEndpointsControllerTest` (`4`), `WalletControllerTest` (`4`), `TopUpNetTest` (`4`), `TopUpNetCallbackServiceTest` (`3`), `OpenApiDocumentationTest` (`3`), `JwtAuthenticationIntegrationTests` (`2`), `NotificationKafkaIntegrationTests` (`2`), `PaymentOrchestrationApiTests` (`2`), `NetCoBatchTest` (`1`), `ReconciliationApiTests` (`1`), `LedgerLockApplicationTests` (`1`) |
| Concurrency                  | Real PostgreSQL + multi-threaded `ExecutorService` / `CountDownLatch` / `CompletableFuture`            | `WalletConcurrencyTests` (`17`), plus concurrent tests in `PaymentFinancialLifecycleTests`, `PaymentLifecyclePersistenceTests`, `WalletTopUpControllerTest`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| End-to-End                   | Full Spring Boot + Postgres/Kafka Testcontainers + mock billers                                        | `EndToEndPaymentFlowTests` (`6`)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| Load / Performance           | GitHub Actions k6 (`grafana/k6:latest`) + Docker Compose                                               | `.github/workflows/perf-test.yml`, `perf/payment-load-test.js`, `perf/verify-ledger-invariants.sql`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |

### 5.2 Eight Hard-Case Verification Matrix

| # | Hard Case                                         | Status   | Verifying Test Evidence                                                                                                                                                               |
|:-:|:--------------------------------------------------|:---------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Concurrent overspend / negative balance           | Verified | `WalletConcurrencyTests.overspendRaceAllowsOnlyThreeOfTwentyConcurrentHolds` (20 threads), `mixedStormMaintainsAllLedgerInvariantsWithoutDeadlock`                                    |
| 2 | Duplicate payment / idempotency replay & conflict | Verified | `PaymentFinancialLifecycleTests.serializesConcurrentIdenticalPaymentStartsIntoOneHold`, `PaymentLifecyclePersistenceTests.serializesConcurrentIdenticalPaymentRequests` (8 threads)   |
| 3 | Release vs. capture & double-release/capture      | Verified | `WalletConcurrencyTests.releaseVersusCaptureRaceHasExactlyOneWinner`, `doubleReleaseAndDoubleCaptureEachHaveExactlyOneEffect`                                                         |
| 4 | Deadlock prevention (opposite lock order)         | Verified | `WalletConcurrencyTests.agentCommissionAndCustomerHoldInOppositeOrderDoNotDeadlock`                                                                                                   |
| 5 | Biller timeout -> `UNKNOWN` + re-query            | Verified | `EndToEndPaymentFlowTests.electroCoTimeoutIsolationAndScheduledRequeryResolution`, `PaymentFinancialLifecycleTests.neverRefundsAnUnknownPayment`                                      |
| 6 | Duplicate async webhook (`TopUpNet`)              | Verified | `EndToEndPaymentFlowTests.topUpNetPendingSettlesIdempotentlyAcrossDuplicateCallbacks`, `TopUpNetCallbackServiceTest`                                                                  |
| 7 | Concurrent daily limit & velocity block           | Verified | `PaymentFinancialLifecycleTests.serializesConcurrentPaymentsAgainstTheDailyPrincipalLimit`, `blocksCustomerOnSixthDistinctAttemptWithinVelocityWindow`                                |
| 8 | Agent commission recovery & notification outage   | Verified | `PaymentFinancialLifecycleTests.recoversAgentCommissionShortfallFromSubsequentCommission`, `EndToEndPaymentFlowTests.notificationOutageExhaustsThreeRetriesWithoutRollingBackPayment` |

---

## 6. Code Coverage and Performance Results

### 6.1 JaCoCo Coverage (`target/site/jacoco/jacoco.csv`, `2026-12-18 02:59:40`)

`jacoco.csv` covers all 223 compiled classes (slightly more conservative than `pom.xml`'s `jacoco-check` `>= 0.70` line
gate, which excludes `LedgerLockApplication*`, `**/config/**`, `**/dto/**`, and `**/mock/**`).

| Metric      | Covered / Total   | Percentage |
|:------------|:------------------|:----------:|
| Instruction | `15,934 / 17,472` | **91.20%** |
| Branch      | `912 / 1,262`     | **72.27%** |
| Line        | `3,654 / 4,007`   | **91.19%** |
| Method      | `858 / 919`       | **93.36%** |
| Class       | `222 / 223`       | **99.55%** |

Selected package line coverage: `payment.domain` 100.00%, `config` 100.00%, `fees` 98.78%, `audit` 96.43%,
`accounts.domain` 95.97%, `fraud` 94.06%, `security` 92.40%, `integration.electroco` 91.97%, `accounts` 91.87%,
`payment` 91.83%, `reconciliation` 89.45%, `notifications` 89.40%, `integration.http` 70.97%. The only uncovered class
is `integration.BillerCommunicationException` (`0 / 4` lines).

### 6.2 k6 Performance Results (`docs/performance-results.md`)

Target NFR: `100 payments/sec` for `60s`, `p95 < 500 ms`, `0 / 0 / 0` post-load ledger invariants (`negative`,
`mismatched`, `duplicate_capture`).

| Environment                                       | Throughput      | Latency `p95`  | HTTP Error Rate | Completed Payments     | Invariants  |
|:--------------------------------------------------|:----------------|:---------------|:----------------|:-----------------------|:------------|
| **GitHub Actions CI (Linux), `run #50199427194`** | `100.003 req/s` | **`70.79 ms`** | `0.00%`         | `6,006` (`6,001` HTTP) | `0 / 0 / 0` |
| Local Windows WSL2 (Baseline)                     | `7.82 req/s`    | `57.11 s`      | `54.87%`        | `523` (`196` 2xx)      | `0 / 0 / 0` |
| Local Windows WSL2 (Post-optimization)            | `43.45 req/s`   | `14.60 s`      | `0.00%`         | `2,760`                | `0 / 0 / 0` |

*Limitations:* CI load tests ran with `MOCK_BILLERS=true` and `DEV_HEADER_AUTH=true` (omitting external biller latency
and HS256 JWT verification cost). Local WSL2 throughput was bounded by virtual-disk `fsync()` latency. Production Oracle
server load has not been benchmarked.

---

## 7. CI/CD Pipeline

All workflows live under `.github/workflows/`:

| Workflow              | Trigger                                 | Dependencies      | Purpose                                                                                                                                                                                                                    |
|:----------------------|:----------------------------------------|:------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `ci.yml`              | `push` / `pull_request` on `main`       | Orchestrator      | Chains reusable verification and deploy jobs                                                                                                                                                                               |
| `lint-and-format.yml` | `workflow_call`                         | —                 | `./mvnw spotless:check checkstyle:check -B` (Google Java Format `1.28.0`, `google_checks.xml`)                                                                                                                             |
| `test.yml`            | `workflow_call`                         | `lint-and-format` | Configures `mirror.gcr.io`, runs `./mvnw verify` (tests + ArchUnit + Testcontainers + JaCoCo), uploads `build-and-jacoco` artifact                                                                                         |
| `sonar.yml`           | `workflow_call`                         | `test`            | Downloads artifact, runs `sonar:sonar -Dsonar.qualitygate.wait=true` (guarded by secrets check)                                                                                                                            |
| `docker-verify.yml`   | `workflow_call`                         | `lint-and-format` | Builds & starts full Compose stack, polls `/actuator/health` (`30 x 3s`), tears down (`down -v`)                                                                                                                           |
| `deploy.yml`          | `workflow_call` (`push` to `main` only) | All 4 checks      | SSH deploys to Oracle host via `appleboy/ssh-action@v1.2.0`, rebuilds prod Compose (`SPRING_PROFILES_ACTIVE=prod`), polls `docker inspect` health status, auto-rolls back via `git reset --hard "$PREV_COMMIT"` on failure |
| `perf-test.yml`       | `workflow_dispatch` (manual)            | Standalone        | Runs k6 load test (`100 req/s`, `60s`, `p95 < 500 ms`), verifies `0,0,0` SQL invariants, uploads `k6-summary.json`                                                                                                         |

**Docker Deployment Split:** `Dockerfile` uses multi-stage `eclipse-temurin:25-jdk-alpine` -> `25-jre-alpine`, non-root
`spring:spring`, and `-XX:+UseCompactObjectHeaders`. `docker-compose.yaml` defines `app`; `docker-compose.override.yaml`
adds local Postgres 17 and Kafka 3.9.0 KRaft (`127.0.0.1` bindings); `docker-compose.prod.yaml` enforces required env
vars (`:?`), activates `prod` profile (ECS JSON logging), removes host ports, and joins external `ledger-lock-net`.

**Missing or Incomplete Pipeline Stages:** No container registry push or immutable SHA image deployment (images rebuild
on the Oracle host); no vulnerability scanning (Dependabot/Trivy/OWASP); `deploy.yml` does not roll back Flyway DB
migrations; `sonar.yml` silently skips if secrets are empty; no post-deploy HTTPS smoke test against the public proxy
URL; remote GitHub rulesets and SonarQube dashboard data cannot be verified offline.

---

## 8. Architectural Extensibility: ElectroCo API v2 Change Request

The repository directly implements and verifies the ElectroCo API v2 change request behind `ElectroCoProtocol`
(`src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/`):

| Aspect                | `ElectroCoV1Protocol`                             | `ElectroCoV2Protocol`                                                   |
|:----------------------|:--------------------------------------------------|:------------------------------------------------------------------------|
| Version selector      | `ledgerlock.billers.electroco.version=v1`         | `ledgerlock.billers.electroco.version=v2`                               |
| Endpoints             | `/v1/inquiry`, `/v1/payment`, `/v1/payment/{ref}` | `/v2/inquiry`, `/v2/payments`, `/v2/payments/{ref}`                     |
| JSON naming           | camelCase (`meterNumber`, `amountDue`, `billId`)  | snake_case (`meter_no`, `amount_piasters`, `bill_id`, `txn_id`)         |
| Monetary encoding     | `BigDecimal` EGP                                  | Integer piasters (`long`) via `BillerMoney.toPiasters` / `fromPiasters` |
| Authentication        | None                                              | `X-Timestamp` + `X-Signature` HMAC-SHA256 via `HmacSigner.sign(...)`    |
| Success status string | `PAID`                                            | `SUCCESS`                                                               |

Both protocols are exercised against mock servers in `ElectroCoV1Test` (`7` tests) and `ElectroCoV2Test` (`9` tests).
Switching between v1 and v2 requires **zero changes** to `payment`, `accounts`, `fees`, `fraud`, `notifications`, or
`reconciliation`.

---

## 9. AI Usage: Quantitative Analysis

Based on a complete read-only parse of all `56` data rows in `docs/prompt-log.md` (`2026-11-12` to `2026-12-18`, lines
5–60):

| Verdict Label            |    Count | Share (`N = 56`) |
|:-------------------------|---------:|-----------------:|
| **Accepted**             |     `36` |       **64.29%** |
| **Fixed**                |      `9` |       **16.07%** |
| **Rejected**             |      `0` |        **0.00%** |
| **Pending / Unverified** |     `11` |       **19.64%** |
| **Total**                | **`56`** |    **`100.00%`** |

- **By Author:** Eyad `39` (69.64%), Mariem/Mariam `11` (19.64%; spelled `Mariem` in 5 rows and `Mariam` in 6 rows),
  Lojyn `6` (10.71%).
- **By Tool/Model:** Gemini / Antigravity `45` (80.36%), Codex / GPT-6 `6` (10.71%), ChatGPT `4` (7.14%), GitHub
  Copilot / Auto `1` (1.79%).
- **Pending breakdown (`11`):** `Pending user review` (`3`), `Pending verification` (`2`), `Pending CI and review`
  (`1`), `Pending CI rerun` (`1`), `Pending PostgreSQL verification` (`1`), `Pending CI integration verification` (`1`),
  `Pending CI verification` (`1`), `Pending CI` (`1`).

**Counting Methodology & Caveat:** Every table line matching `^\| 2026-` was counted (`56` rows). Data row 55 (line 59)
contains an unescaped pipe inside ``block|unblock``, handled via regex matching on the bolded verdict token. Crucially,
`Accepted` records the outcome of the *prompt's final change*, not first-try perfection: at least 14 `Accepted` entries
are follow-up PR review or SonarQube/concurrency fix passes. Thus `0.00% Rejected` reflects iterative human-guided
correction rather than defect-free generation.

---

## 10. AI Lessons Learned: Successes, Failures, and Human Supervision

**Verified Successes:**

- Multi-stage Java 25 `Dockerfile` and `AGENTS.md` workspace rules (row 1).
- Porting 4-protocol biller integrations (`catalog` + `integration`, PR #6, row 18).
- Payment orchestration, async settlement, Kafka notifications, and CSV reconciliation modules (rows 39–41).
- ArchUnit enforcement, ADRs, E2E suite, and 17-test `WalletConcurrencyTests` (rows 42, 50).
- Hot-path optimization (`Persistable<UUID>`, query collapse, JDBC batching, PR #23, row 53), lowering CI k6 `p95` from
  `2,773.52 ms` to `70.79 ms`.

**Verified Failures and Human Corrections:**

- Kafka KRaft startup failure (`0.0.0.0` in `advertised.listeners`) and initial `user: "root"` (row 2).
- Build/CI bugs: misplaced JaCoCo `<skip>`, duplicate Spotless plugin, missing `chmod +x mvnw`, Java 25
  `googleJavaFormat` incompatibility (rows 4–5).
- Unreachable host `curl` health check in `deploy.yml` for portless prod container, fixed to `docker inspect` + rollback
  (row 7).
- Dark-mode contrast bug in Mermaid diagrams from hardcoded pastel fills (row 10).
- Runtime PostgreSQL `Instant` vs. JDBC `Timestamp` binding error in `PaymentRiskDataRepository` on PR #7 (row 26).
- Repeated SonarQube findings (`java:S1192`, `java:S107`, `java:S3358`, `java:S5778`, `java:S1640`, `java:S6809`,
  null-body guards, ReDoS regex) requiring dedicated cleanup passes (rows 14, 23, 24, 30, 34, 55).
- Security & concurrency fixes: deterministic UUID lock ordering and settlement auth (PR #7, row 30), `SUPPORT` vs.
  `ADMIN` RBAC alignment on `/api/v1/admin/accounts/**` (PR #21/#24, rows 52, 55), and `V10` partial unique index for
  concurrent cross-customer agent top-ups (row 55).
- Residual documentation drift caught in this audit ("Transactional Outbox" in `docs/design/README.md`, "Nightly
  Reconciliation" in `ADR-005`, unused `EMAIL` channel in `V7`).

**Core Supervision Lesson:** Automated hard gates (Spotless, Checkstyle, ArchUnit, Testcontainers on real
PostgreSQL/Kafka, SonarQube) and explicit `AGENTS.md` domain rules are indispensable when using AI. Security boundaries,
lock ordering, and doc-vs-code accuracy still require direct human verification.

---

## 11. Conclusion

LedgerLock delivers a well-structured, rigorously tested Java 25 / Spring Boot 4.1.2 modular monolith satisfying its
core financial invariants (zero negative balances, zero double charges, immutable ledger and audit trails, strict state
machine transitions, multi-protocol biller isolation, and high CI throughput at `100.003 req/s`, `p95 = 70.79 ms`).
Across 56 logged AI-assisted prompts, AI accelerated boilerplate, integration adapters, tests, and performance tuning,
while human review and automated CI gates caught real SQL, RBAC, concurrency, and static-analysis defects.

**Recommended Future Work:** (1) Add a database-backed transactional outbox table with a polling relay for guaranteed
Kafka delivery; (2) add HMAC/signature verification to `POST /api/v1/callbacks/topupnet`; (3) add a scheduled job for
nightly reconciliation if required; (4) implement `FR-24`, `FR-28`, and an email dispatcher (or remove `EMAIL` from
`V7`); (5) push immutable SHA-tagged images to a registry and add dependency/image vulnerability scanning; and (6)
remove the silent skip guard on `sonar.yml` and benchmark real-JWT load on the production Oracle host.

---

## 12. References

1. Repository root configuration: `pom.xml`, `Dockerfile`, `docker-compose.yaml`, `docker-compose.override.yaml`,
   `docker-compose.prod.yaml`, `.env.example`, `.dockerignore`, `AGENTS.md`, `README.md`.
2. Production source: `src/main/java/tech/eyadsharkawy/ledgerlock/` (`accounts`, `audit`, `catalog`, `config`, `fees`,
   `fraud`, `integration`, `notifications`, `payment`, `reconciliation`, `security`) and
   `src/main/resources/application.yaml`, `application-prod.yaml`.
3. Flyway migrations: `src/main/resources/db/migration/V1__create_payment_lifecycle_tables.sql` through
   `V10__add_unique_topup_reference_index.sql`.
4. Architecture Decision Records: `docs/adr/ADR-001-modular-monolith-architecture.md` through
   `ADR-005-kafka-event-driven-notifications-and-reconciliation.md`.
5. Design & requirements docs: `docs/requirements.md`, `docs/design/README.md`, `docs/performance-results.md`,
   `docs/prompt-log.md`.
6. Tests & saved reports: `src/test/java/tech/eyadsharkawy/ledgerlock/` (`ModularArchitectureTest.java`,
   `TestcontainersConfiguration.java`, `WalletConcurrencyTests.java`, `PaymentFinancialLifecycleTests.java`,
   `PaymentLifecyclePersistenceTests.java`, `EndToEndPaymentFlowTests.java`), `target/surefire-reports/TEST-*.xml`,
   `target/site/jacoco/jacoco.csv`.
7. CI/CD workflows & load scripts:
   `.github/workflows/{ci,lint-and-format,test,sonar,docker-verify,deploy,perf-test}.yml`,
   `perf/{payment-load-test.js,seed-load-test-users.sql,verify-ledger-invariants.sql}`.
8. Key Git commits referenced: `32dc885` (PR #24 merge), `e2b4b5a` (PR #23 hot-path merge), `67df43b` (CI k6 results),
   `90c275f` (PR #24 hardening), `b9889b7` (HEAD docs verification).
