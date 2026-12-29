# LedgerLock (PayLink) — Phase 2 Final Report

## 1. Team & Role Rotation

| Phase   | Requirements & Product Lead | Quality & DevOps Lead   | Architecture Lead       |
|:--------|:----------------------------|:------------------------|:------------------------|
| Phase 1 | *(Fill in team member)*     | *(Fill in team member)* | *(Fill in team member)* |
| Phase 2 | *(Fill in team member)*     | *(Fill in team member)* | *(Fill in team member)* |

*Contributors recorded in [docs/prompt-log.md](./prompt-log.md): Eyad, Mariam/Mariem, and Lojyn.*

---

## 2. System & Architecture Overview

**LedgerLock** is a bill-payment and digital wallet backend built with **Java 25**, **Spring Boot 4.1.2**, **PostgreSQL
17**, and **Apache Kafka 3.9.0 (KRaft mode)**, documented with **OpenAPI 3** (`65` documented endpoints across 12
controllers).

### 2.1 Modular Monolith & Event-Driven Evolution

* **Architecture Style:** Layered/hexagonal **Modular Monolith** with 11 bounded packages (`accounts`, `audit`,
  `catalog`, `config`, `fees`, `fraud`, `integration`, `notifications`, `payment`, `reconciliation`, `security`)
  enforced by `ModularArchitectureTest` (ArchUnit `1.5.1`).
* **Database:** PostgreSQL 17 with **18 tables** managed through Flyway migrations (`V1`–`V11`), using `NUMERIC(19,2)`
  `BigDecimal` precision and an append-only immutable `ledger_entries` table.
* **Event-Driven Evolution:** `notifications` and `reconciliation` were evolved from in-process calls to an
  **event-driven architecture** using **Apache Kafka**. `PaymentKafkaEventPublisher` publishes post-commit payment
  events (`PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, `PaymentRefundRequestedEvent`,
  `PaymentRefundRejectedEvent`) to Kafka topics consumed by `PaymentNotificationConsumer`, decoupling external
  SMS/Email/Push retries from core payment settlement.
* **Architecture Decision Records (`docs/adr/`):**
    * [ADR-001](./adr/ADR-001-modular-monolith-architecture.md) — Modular Monolith Architecture with ArchUnit Boundaries
    * [ADR-002](./adr/ADR-002-append-only-ledger-and-pessimistic-locking.md) — Append-Only Immutable Ledger and
      Pessimistic Row Locking
    * [ADR-003](./adr/ADR-003-self-contained-stateless-jwt-security.md) — Self-Contained Stateless JWT RBAC and System
      Actor Execution
    * [ADR-004](./adr/ADR-004-multi-protocol-biller-adapter-isolation.md) — Multi-Protocol Biller Integration via
      Adapter Isolation
    * [ADR-005](./adr/ADR-005-kafka-event-driven-notifications-and-reconciliation.md) — Kafka Event-Driven Notifications
      and Nightly Reconciliation

### 2.2 Quality Attribute Analysis (Performance, Availability, Modifiability)

* **Performance:** `PaymentOrchestrationService` splits payment execution into two short database transactions: TX1
  validates fraud rules, acquires pessimistic wallet locks, places the hold, and persists the payment; external biller
  HTTP/SOAP calls execute *outside* any database transaction; TX2 settles, fails, or marks the payment `UNKNOWN`.
  Combined with Java 25 virtual threads, OSIV disabled, HikariCP pool size `40`, `Persistable<UUID>` entities (avoiding
  `SELECT`-before-`INSERT`), and index `V8` on `ledger_entries (payment_reference, created_at)`, the system sustains
  **100.003 req/s** at **70.79 ms p95 latency**.
* **Availability & Resilience:** Live biller timeouts (`10s`) transition payments to `UNKNOWN` instead of blocking
  threads or auto-refunding. `UnknownPaymentRetryScheduler` re-queries billers at `1m`, `5m`, and `15m` intervals. Kafka
  decouples `notifications` so an SMS/Email/Push provider outage retries 3 times and marks `UNDELIVERED` without rolling
  back settled payments.
* **Modifiability:** ArchUnit enforces cycle-free package slices and package-private JPA entities/repositories. Adding a
  new biller or upgrading a biller protocol (e.g., ElectroCo v2) requires changes only inside `integration/`.

---

## 3. Design Pattern Catalogue

| Pattern                     | Problem Solved                                                                                                            | Key Classes                                                                                                                     | Repository Folder                                                        |
|:----------------------------|:--------------------------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------|:-------------------------------------------------------------------------|
| **Adapter & Factory**       | Isolate 4 incompatible biller protocols (REST JSON, SOAP XML, Async REST + callback, Batch CSV) behind a unified contract | `BillerAdapter`, `BillerAdapterFactory`, `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, `NetCoAdapter`                 | `src/main/java/tech/eyadsharkawy/ledgerlock/integration/`                |
| **Strategy**                | Calculate fixed, percentage-with-minimum, tiered internet fees, and promotion waivers without conditional sprawl          | `FeeStrategy`, `FixedFeeStrategy`, `PercentageWithMinimumFeeStrategy`, `TieredInternetFeeStrategy`, `FeeCalculator`             | `src/main/java/tech/eyadsharkawy/ledgerlock/fees/`                       |
| **State**                   | Enforce strict payment lifecycle transitions and prevent illegal jumps or premature `UNKNOWN` refunds                     | `PaymentStatus`, `Payment`, `PaymentStateTransition`, `InvalidPaymentTransitionException`                                       | `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/`             |
| **Chain of Responsibility** | Evaluate ordered fraud and limit checks with early rejection and clear reason codes                                       | `FraudRule`, `FraudCheckChain`, `AccountStatusRule`, `SingleTransactionLimitRule`, `DailyPaymentLimitRule`, `VelocityAbuseRule` | `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/`                      |
| **Observer (Event-Driven)** | Decouple post-commit notifications and async biller callbacks from core payment transactions                              | `PaymentKafkaEventPublisher`, `PaymentNotificationConsumer`, `BillerPaymentResultEvent`, `BillerPaymentResultListener`          | `src/main/java/tech/eyadsharkawy/ledgerlock/payment/` & `notifications/` |

### AI Refactoring Critique Notes

* **Strategy (`FeeCalculator`):** The initial AI-generated implementation used `ServiceCategory.MOBILE` (misaligned with
  `MOBILE_TOPUP` in the design pack), omitted `PromotionService` and `agentCommission`, and used `HashMap` instead of
  `EnumMap` (flagged by SonarQube `java:S1640`). These were corrected before merging PR #5.
* **State (`PaymentStatus`):** The initial AI implementation lacked abstract `canTransitionTo` enforcement on terminal
  states, omitted `idempotency_key` and `NUMERIC(19,2)` column precision, and allowed unsafe replay paths on
  `REFUND_REQUESTED`. Fixed in PR #1 and PR #9.
* **Chain of Responsibility (`FraudCheckChain`):** Initial daily-limit checks risked TOCTOU races under concurrent
  requests; fixed by acquiring deterministic pessimistic account/wallet locks (`AccountsService.lockAccount`) before
  evaluating `DailyPaymentLimitRule`.

---

## 4. Testing, TDD Evidence, Coverage & Performance

### 4.1 JaCoCo Coverage Results

Measured via `./mvnw verify` (`target/site/jacoco/jacoco.xml`):

* **Line Coverage:** **90.34%** (`4,023` covered / `430` missed) — exceeds the `>= 70%` target.
* **Branch Coverage:** **72.64%** (`993` covered / `374` missed).
* **Instruction Coverage:** **90.10%** (`18,009` covered / `1,979` missed).
* **Method Coverage:** **90.91%** (`970` covered / `97` missed).
* **Class Coverage:** **99.21%** (`252` covered / `2` missed).

### 4.2 TDD Evidence in Git History

1. **Payment Lifecycle & `UNKNOWN` Transitions:** `17d95d9` (failing/lifecycle tests for `UNKNOWN` transitions) ->
   `c41b5b2` (merge & align persistence tests) -> `673c207` (SonarQube maintainability & lambda cleanup).
2. **Wallet Top-Up & Concurrency Suite:** `ca6e7ad` (TDD `WalletTopUpControllerTest` & `WalletConcurrencyTests`
   8-scenario race suite) -> `90c275f` (hardened idempotency, RBAC, and `V10` unique index cleanup).
3. **Externalized CORS & Runtime Config:** `df6b08a` (`CorsConfigurationTest`) -> `8960b84` (SonarQube cleanup);
   `cabb0c6` (`AdminRuntimeConfigAndDashboardIntegrationTests`) -> `9a41ac7` -> `207f2b2` (cleanup).

### 4.3 Automated Tests for All 8 Hard Cases (Section 2.7)

| # | Hard Case                                                                          | Automated Test Class & Method                                                                                                                                 |
|:--|:-----------------------------------------------------------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | Duplicate payment request (slow network)                                           | `PaymentFinancialLifecycleTests.replaysIdenticalRequestWithoutAnotherHoldAndRejectsChangedIdentity` & `serializesConcurrentIdenticalPaymentStartsIntoOneHold` |
| 2 | ElectroCo takes 12s (`UNKNOWN` + money stays held)                                 | `EndToEndPaymentFlowTests.electroCoTimeoutIsolationAndScheduledRequeryResolution`                                                                             |
| 3 | AquaCo refuses with error code (hold released + SMS)                               | `EndToEndPaymentFlowTests.aquaCoRefusalReleasesHoldAndPublishesFailureNotification`                                                                           |
| 4 | Two concurrent payments, balance covers only one                                   | `WalletConcurrencyTests` (overspend race) & `PaymentFinancialLifecycleTests.serializesConcurrentPaymentsAgainstTheDailyPrincipalLimit`                        |
| 5 | SMS provider down on completion (retried, marked `UNDELIVERED`, payment completes) | `EndToEndPaymentFlowTests.notificationOutageExhaustsThreeRetriesWithoutRollingBackPayment`                                                                    |
| 6 | TopUpNet calls callback twice with `"success"`                                     | `TopUpNetCallbackServiceTest.secondSuccessCallbackIsIgnoredAndLogged` & `EndToEndPaymentFlowTests.topUpNetPendingSettlesIdempotentlyAcrossDuplicateCallbacks` |
| 7 | Nightly settlement file lists payment PayLink has as `Failed`                      | `EndToEndPaymentFlowTests.netCoBatchCsvAndNightlyReconciliationFlagDiscrepancies` & `ReconciliationApiTests`                                                  |
| 8 | Adding a new biller touches only Integration & config                              | `BillerAdapterFactoryTest.newAdapterIsFoundByCodeIgnoringCase` & `ModularArchitectureTest`                                                                    |

### 4.4 Performance NFR Results (k6 Load Test)

Verified on native Linux GitHub Actions (`Performance Load Test (k6)`, `run #50199427194`, `100 req/s` for `60s`,
documented in [docs/performance-results.md](./performance-results.md)):

| Metric                                    | Target           | Observed Result                                    |
|:------------------------------------------|:-----------------|:---------------------------------------------------|
| Total HTTP requests                       | 6,000            | `6,001` (`6,006` completed payments in PostgreSQL) |
| Sustained throughput (60s)                | 100 payments/sec | **100.003 req/s**                                  |
| Latency `p95`                             | `< 500 ms`       | **70.79 ms**                                       |
| HTTP failure rate                         | `0%`             | **0.00%** (`0` failures)                           |
| Negative / mismatched / duplicate wallets | `0 / 0 / 0`      | **0 / 0 / 0**                                      |

---

## 5. Change Request: ElectroCo API v2

ElectroCo announced API v2 with renamed fields, amounts in piasters instead of EGP pounds, and mandatory HMAC-SHA256
request signing. The architecture absorbed this change exclusively within the `integration/electroco` package and its
tests:

* **Production Files Changed/Added:**
    * `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoAdapter.java`
    * `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoProtocol.java`
    * `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoV1Protocol.java`
    * `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoV2Protocol.java`
    * `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/HmacSigner.java`
* **Test Files Added/Updated:** `ElectroCoV1Test.java`, `ElectroCoV2Test.java`, `ElectroCoContractTest.java`,
  `ElectroCoV2ProtocolTestAccess.java`.
* **Modules Unchanged:** `accounts`, `audit`, `catalog`, `fees`, `fraud`, `notifications`, `payment`, `reconciliation`,
  and `security` required zero code modifications.

---

## 6. CI/CD Pipeline & Deployment

Configured in `.github/workflows/ci.yml` with reusable workflows:

1. **`lint-and-format.yml`:** Runs `./mvnw spotless:check checkstyle:check -B` on every push and PR.
2. **`test.yml`:** Configures Docker Hub mirror (`https://mirror.gcr.io`), runs `./mvnw verify -B` (unit +
   Testcontainers PostgreSQL/Kafka integration tests + ArchUnit + JaCoCo), and uploads coverage artifacts.
3. **`sonar.yml`:** Runs SonarQube Quality Gate analysis (`0` critical/blocker issues or security hotspots).
4. **`docker-verify.yml`:** Boots the full stack via `docker compose up --build -d` and polls `/actuator/health` until
   `"status":"UP"`.
5. **`deploy.yml` (on push to `main`):** Connects via SSH (`Oracle Server Deploy`) to the **Oracle Cloud Compute VM**
   (`ORACLE_HOST`, `/home/ubuntu/ledger-lock`), records `PREV_COMMIT=$(git rev-parse HEAD)`, pulls `origin/main`, runs
   `docker compose -f docker-compose.yaml -f docker-compose.prod.yaml up -d --build` on the external `ledger-lock-net`
   network (serving `https://ledger-lock-api.eyadsharkawy.tech`), and verifies health via
   `docker inspect --format='{{.State.Health.Status}}' ledger-lock-backend` (30 attempts × 3s). On failure, it
   automatically rolls back (`git reset --hard "$PREV_COMMIT"` and redeploys).
6. **`perf-test.yml` (on-demand `workflow_dispatch`):** Runs k6 `100 req/s` for `60s` and enforces `0/0/0` ledger
   invariants.

---

## 7. Deployment Comparison

| Dimension   | Oracle Cloud Compute VM + Docker Compose (Current Production)                                      | Local Laptop Docker Compose (Dev/Test Only)                                            | Managed Container Service (e.g., AWS ECS Fargate / Cloud Run)                                                     |
|:------------|:---------------------------------------------------------------------------------------------------|:---------------------------------------------------------------------------------------|:------------------------------------------------------------------------------------------------------------------|
| **Cost**    | \$0/month (Oracle Cloud Always Free / free-tier VM); no managed service fees                       | \$0/month; runs only while the developer's machine is powered on                       | Higher (\$60–\$180+/mo for serverless containers + RDS Postgres + managed Kafka)                                  |
| **Scaling** | Vertical scaling within VM CPU/RAM bounds (`ledger-lock-net` single-host Compose)                  | Single-machine only; not reachable externally without tunneling                        | Automatic horizontal scaling on CPU/RPS with zero-downtime rolling updates                                        |
| **Risk**    | Single-VM point of failure; OS patching, disk capacity, and DB backup reliability rest on the team | Machine sleep, local network changes, or laptop outages immediately break availability | Lowest operational risk (managed HA, automated backups, built-in health-checked rollbacks), higher vendor lock-in |

---

## 8. Lessons About AI & Prompt Log Analysis

### 8.1 Prompt Log Metrics ([docs/prompt-log.md](./prompt-log.md))

* **Total Entries:** **60**
* **Accepted:** **40** (`66.7%`)
* **Fixed (AI output required human correction):** **9** (`15.0%`)
* **Pending CI/Review at log time:** **11** (`18.3%`)

### 8.2 Where AI Helped

* **Boilerplate & Scaffolding:** Rapidly generated Flyway migrations (`V1`–`V11`), Spring Security JWT RBAC
  configuration, OpenAPI 3 annotations across 65 endpoints, Testcontainers + ArchUnit setup, and k6 load-testing
  scripts.
* **Performance & Static Analysis:** Identified hot-path bottlenecks (`Persistable<UUID>` to eliminate `SELECT`-before-
  `INSERT`, scalar risk subqueries, virtual threads, HikariCP tuning) reducing `p95` latency from `2,773 ms` to
  `70.79 ms`, and resolved SonarQube rules (`java:S5778`, `java:S1640`, `java:S6809`).

### 8.3 Where AI Failed & Required Human Judgment

* **Infrastructure & Compose Config:** AI generated `KAFKA_ADVERTISED_LISTENERS` with `0.0.0.0`, causing Kafka KRaft
  startup failures until corrected.
* **Design & Domain Drift:** AI initially named `ServiceCategory.MOBILE` instead of `MOBILE_TOPUP`, omitted
  `agentCommission` in `FeeCalculator`, and missed a standalone sequence diagram for failed payment refunds.
* **Concurrency & Security Edge Cases:** AI introduced redundant wallet review locks, `HashMap` instead of `EnumMap`,
  and missed a cross-customer agent top-up idempotency race (closed via `V10` unique index and actor-scoped SHA-256
  reference hashing).
* **Deployment Verification:** AI initially used host `curl` on `localhost:8080` for health checks, which failed in
  portless production Compose until replaced with `docker inspect` container health checks.
