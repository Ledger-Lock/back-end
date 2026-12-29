# LedgerLock (`Ledger-Lock/back-end`) — PayLink Digital Wallet & Bill Payment (v1.0.0)

## 1. Project Overview

LedgerLock (`Ledger-Lock/back-end`, release `1.0.0`) is an Egyptian EGP digital wallet and utility bill-payment backend platform implementing the PayLink specification (paired with the [Ledger Lock Front-End](https://github.com/Ledger-Lock/front-end)). It enables customers and retail agents to top up wallets, inquire about utility bills, and settle recurring payments while guaranteeing zero double charges, zero negative balances, and immutable financial auditability across concurrent requests and unreliable external biller networks. The system is built as a Java 25 and Spring Boot 4.1.2 modular monolith under `tech.eyadsharkawy.ledgerlock`, isolating domain boundaries behind explicit service facades and ArchUnit rules.

---

## 2. Key Features

- **Wallet Management & Immutable Financial Ledger:** EGP wallets with `availableBalance` and `heldBalance` derived strictly from append-only `LedgerEntry` records (`TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`, `FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`, `REFUND`), protected by PostgreSQL `BEFORE UPDATE OR DELETE` immutability triggers.
- **Bill Payment Lifecycle:** Bill inquiries with fee quotes, idempotent payment execution (`Idempotency-Key`), strict state machine transitions (`INITIATED`, `FUNDS_HELD`, `REJECTED`, `SENT_TO_BILLER`, `COMPLETED`, `FAILED`, `UNKNOWN`, `REFUND_REQUESTED`, `REFUNDED`), scheduled re-queries for `UNKNOWN` timeouts (`1m`, `5m`, `15m`), and support-reviewed post-completion refunds.
- **Fees & Promotions:** Strategy-based fee calculation (`FIXED`, `PERCENTAGE_WITH_MIN`, `TIERED`), `40%` retail agent commission on completed payments (with `0.00` EGP fee and commission during active promotions), and commission shortfall recovery, with defaults in `application.yaml` and runtime admin updates persisted in PostgreSQL (`fee_rules`, `promotions`).
- **Fraud & Risk Checks:** Ordered Chain of Responsibility evaluation before holding funds (`AccountStatusRule`, `VelocityAbuseRule`, `SingleTransactionLimitRule`, `DailyPaymentLimitRule`), enforcing single-payment bounds (`5.00`–`10,000.00` EGP default), daily principal limits (`5,000.00` EGP `BASIC` / `30,000.00` EGP `VERIFIED` default), and automatic 10-minute velocity blocks (`> 5` attempts in `60s` default), configurable at runtime via `fraud_limits`.
- **Multi-Protocol Biller Integrations:** Protocol-isolated adapters for `ElectroCo` (REST/JSON v1 and v2 with HMAC-SHA256), `AquaCo` (SOAP/XML), `TopUpNet` (async REST with deduplicated webhook callbacks), and `NetCo` (CSV batch export and result ingestion), plus conditional built-in mock billers (`/mock/**`).
- **Notifications:** After-commit Kafka event publishing (`ledgerlock.payments.*`) consumed by the decoupled `notifications` module to persist and dispatch `SMS`, `PUSH`, and `EMAIL` alerts with up to 3 retries (`1m`, `5m`, `15m`) before marking `UNDELIVERED` without rolling back settled payments.
- **Reconciliation & Admin Dashboard:** On-demand CSV settlement parsing and comparison against completed LedgerLock payments (`MISSING_IN_LEDGERLOCK`, `MISSING_IN_BILLER_FILE`, `STATUS_MISMATCH`, `AMOUNT_MISMATCH`) persisted as JSONB reports in `reconciliation_reports`, plus an admin daily totals dashboard (`/api/v1/admin/dashboard/daily-totals`) aggregating volumes, fees, commissions, and failures per biller.
- **Role-Based Access Control (RBAC):** Self-contained stateless HS256 JWT authentication supporting `CUSTOMER`, `AGENT`, `SUPPORT`, and `ADMIN` roles.
- **Audit Logging:** Immutable `audit_logs` records capturing `actorId`, `action`, `entityType`, `entityId`, `reason`, and timestamp for every ledger movement and admin mutation.

---

## 3. Architecture Overview

LedgerLock is structured as a modular monolith under `src/main/java/tech/eyadsharkawy/ledgerlock`:

```text
src/main/java/tech/eyadsharkawy/ledgerlock/
├── accounts/         # User registration/auth, verification levels, wallets, immutable ledger entries, commission recovery
├── audit/            # Immutable compliance audit trail (audit_logs) with Propagation.MANDATORY
├── catalog/          # Biller, service, and dynamic input field catalog CRUD and detached rule caching
├── config/           # OpenAPI / Swagger UI metadata, root redirect, and conditional scheduling
├── fees/             # Strategy-based fee calculation, configured promotions, and agent commission
├── fraud/            # Chain of Responsibility pre-hold risk rules (status, velocity, single & daily limits)
├── integration/      # BillerAdapter implementations (ElectroCo, AquaCo, TopUpNet, NetCo) and conditional mocks
├── notifications/    # Kafka consumer, SMS/push dispatchers, and bounded retry scheduler
├── payment/          # Bill inquiry, 2-TX idempotent payment orchestration, state machine, Kafka bridge, UNKNOWN retries
├── reconciliation/   # Biller settlement CSV parsing, discrepancy detection, and JSONB report persistence
└── security/         # Stateless HS256 JWT issuance/validation, RBAC filter chain, SecurityActorProvider, DevActorHeaderFilter
```

**Module Boundaries & Interaction:**
- JPA `@Entity` classes and Spring Data `JpaRepository` interfaces remain package-private inside their owning module.
- Cross-module communication uses explicit public service facades and DTOs (`AccountsService`, `BillerCatalogService`, `BillerIntegrationService`, `PaymentQueryService`, `AuditService`).
- `payment` publishes domain events after transaction commit (`TransactionSynchronization.afterCommit()`) to Kafka topics; `notifications` consumes those topics with zero compile-time dependency on `payment`.
- Boundaries, acyclic slice dependencies, package-private persistence, and `BigDecimal`-only money fields are enforced by `ModularArchitectureTest` (ArchUnit).

**Architecture Decision Records:**
- [ADR-001: Modular Monolith Architecture](./docs/adr/ADR-001-modular-monolith-architecture.md)
- [ADR-002: Append-Only Ledger and Pessimistic Locking](./docs/adr/ADR-002-append-only-ledger-and-pessimistic-locking.md)
- [ADR-003: Self-Contained Stateless JWT Security](./docs/adr/ADR-003-self-contained-stateless-jwt-security.md)
- [ADR-004: Multi-Protocol Biller Adapter Isolation](./docs/adr/ADR-004-multi-protocol-biller-adapter-isolation.md)
- [ADR-005: Kafka Event-Driven Notifications and Reconciliation](./docs/adr/ADR-005-kafka-event-driven-notifications-and-reconciliation.md)

---

## 4. Technology Stack

| Layer | Technology & Verified Version | Source |
|:------|:------------------------------|:-------|
| Application Release | `1.0.0` (OpenAPI `1.0.0`) | `pom.xml`, `application.yaml` |
| Language & Runtime | Java 25 (`eclipse-temurin:25-jdk-alpine` / `25-jre-alpine`) | `pom.xml`, `Dockerfile` |
| Framework | Spring Boot `4.1.2` (WebMVC, Data JPA, Security, OAuth2 Resource Server, Validation, Actuator, Kafka) | `pom.xml` |
| Build Tool | Maven (`mvnw`, Maven Wrapper `3.3.4` / Maven `3.10.0`) | `.mvn/wrapper/maven-wrapper.properties` |
| Database & Migrations | PostgreSQL `17` (`postgres:17-alpine`), Flyway (`flyway-database-postgresql`), `V1`–`V11` | `docker-compose.override.yaml`, `pom.xml` |
| Messaging | Apache Kafka `3.9.0` (KRaft mode) | `docker-compose.override.yaml` |
| API Documentation | `springdoc-openapi-starter-webmvc-ui` `3.2.0` | `pom.xml` |
| Quality & Testing | JUnit 5, Testcontainers (`postgresql`, `kafka`), ArchUnit `1.5.1`, JaCoCo `0.8.14`, Spotless `2.44.4` (Google Java Format `1.28.0`), Checkstyle `3.6.0`, Sonar Maven Plugin `5.1.0.4751` | `pom.xml` |

---

## 5. Prerequisites, Configuration, and Quick Start

### Prerequisites

- **Docker & Docker Compose** (required for full-stack startup and Testcontainers integration tests)
- **Java 25 JDK** (required only for running `./mvnw` commands outside Docker)

### Configuration

Configuration is defined in [application.yaml](./src/main/resources/application.yaml) with production overrides in [application-prod.yaml](./src/main/resources/application-prod.yaml) and environment variable documentation in [.env.example](./.env.example).

- **Spring Profiles:**
  - **Default (no profile):** Human-readable console logs; `docker-compose.override.yaml` supplies local PostgreSQL (`127.0.0.1:5432`), Kafka (`127.0.0.1:29092`), and a dev-only `JWT_SECRET` fallback.
  - **`prod` (`SPRING_PROFILES_ACTIVE=prod`):** Activated by `docker-compose.prod.yaml`; enables structured ECS JSON console logging (`logging.structured.format.console: ecs`) and requires an explicit `JWT_SECRET`.
- **Required Variables in Production (`docker-compose.prod.yaml`):**
  - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
  - `SPRING_KAFKA_BOOTSTRAP_SERVERS`
  - `JWT_SECRET` (32+ byte secret)
- **Optional Overrides (with `application.yaml` defaults):**
  - `MOCK_BILLERS` (`true`; override to `false` in production), `DEV_HEADER_AUTH` (`false`, non-`prod` only), `BILLER_TIMEOUT` (`10s`)
  - `CORS_ALLOWED_ORIGINS` (`http://localhost:4200` default; empty in `application-prod.yaml` unless explicitly configured)
  - `BOOTSTRAP_ADMIN_FULL_NAME` (`System Administrator`), `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PHONE`, `BOOTSTRAP_ADMIN_PASSWORD` (optional startup `ADMIN` bootstrap when all three credential fields are set)
  - `ELECTROCO_URL` (`http://localhost:8080/mock/electroco`), `ELECTROCO_VERSION` (`v1`), `ELECTROCO_HMAC_KEY` (empty; required if `v2`)
  - `AQUACO_URL` (`http://localhost:8080/mock/aquaco`)
  - `TOPUPNET_URL` (`http://localhost:8080/mock/topupnet`), `TOPUPNET_CALLBACK_URL` (`http://localhost:8080/api/v1/callbacks/topupnet`)
  - `NETCO_OUTBOX` (`netco-outbox`), `OPENAPI_SERVER_URL` (`https://ledger-lock-api.eyadsharkawy.tech`)
  - `PAYMENT_RETRY_SCHEDULER_ENABLED` (`true`), `NOTIFICATION_RETRY_SCHEDULER_ENABLED` (`true`), `KAFKA_ENABLED` (`true`), `JWT_TTL` (`1h`)

### Quick Start

**Option A: Full Stack with Docker Compose (recommended)**

```bash
git clone https://github.com/Ledger-Lock/back-end.git && cd back-end
docker compose up --build -d
```

To enable the built-in mock billers locally:

```bash
MOCK_BILLERS=true docker compose up --build -d
```

Verify health:

```bash
curl http://127.0.0.1:8080/actuator/health
```

Stop the stack:

```bash
docker compose down
```

**Option B: Run Locally with Maven Wrapper**

Ensure PostgreSQL and Kafka are running (for example via `docker compose up -d postgres kafka`), then export datasource/Kafka variables if needed and run:

```bash
./mvnw spring-boot:run
```

---

## 6. API Documentation

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html` (`/` redirects via `302` to `/swagger-ui/index.html`; production server URL configured in `application.yaml` is `https://ledger-lock-api.eyadsharkawy.tech`)
- **OpenAPI 3 JSON:** `/v3/api-docs`
- **Detailed Frontend Contract:** [docs/frontend-integration.md](./docs/frontend-integration.md)

**Endpoint Groups & Access Control (`SecurityConfiguration` & Controllers):**

| Group | Base Paths | Required Role / Access |
|:------|:-----------|:-----------------------|
| Authentication | `/api/v1/auth/register`, `/api/v1/auth/login` | Public (`permitAll`) |
| Accounts & Admin Accounts | `/api/v1/accounts/me`, `/api/v1/accounts/customers`; `/api/v1/admin/accounts`, `/api/v1/admin/accounts/{userId}/*` | Authenticated (`me`); `AGENT`/`SUPPORT`/`ADMIN` (`customers`); `ADMIN` (`POST /admin/accounts` staff provisioning); `SUPPORT`/`ADMIN` (`GET /admin/accounts*`, `verification-upgrade`, `activate`, `deactivate`); `SUPPORT` only (`block`, `unblock`) |
| Wallets & Top-Ups | `/api/v1/wallets/me*`, `/api/v1/wallets/{userId}*`, `/api/v1/wallets/top-ups` | Authenticated; `{userId}` requires owner or `SUPPORT`/`ADMIN`; top-ups allow `CUSTOMER` (`CARD_SIMULATED`) or `AGENT` (`AGENT_CASH`) |
| Biller Catalog | `/api/v1/billers/**`; `/api/v1/admin/billers/**` | Authenticated (`billers/**`); `ADMIN` (`admin/billers/**`) |
| Admin Runtime Config & Dashboard | `/api/v1/admin/config/fees`, `/api/v1/admin/config/promotions*`, `/api/v1/admin/config/fraud-limits`, `/api/v1/admin/dashboard/daily-totals` | `ADMIN` |
| Payments & Refunds | `/api/v1/payments`, `/api/v1/payments/**` | Authenticated (`inquiries`); `GET /api/v1/payments` (paginated multi-field search: own for `CUSTOMER`/`AGENT`, all for `SUPPORT`/`ADMIN`); `CUSTOMER`/`AGENT` (`POST /payments`); payer or `SUPPORT`/`ADMIN` (`GET /{reference}`); `CUSTOMER` payer (`refund-requests`); `SUPPORT` (`refund-approve`, `refund-reject`) |
| Notifications | `/api/v1/notifications` | Authenticated |
| Reconciliation | `/api/v1/reconciliation/reports*` | `POST` requires `SUPPORT`, `ADMIN`, or `SYSTEM_ACTOR_ID`; `GET` requires authenticated JWT |
| Direct Biller & Webhooks | `/api/v1/callbacks/topupnet`; `/api/v1/inquiries`, `/biller-payments*`, `/netco/*` | `permitAll` (TopUpNet callback); Authenticated (direct integration endpoints) |
| Mock Billers (Dev/Test) | `/mock/**` | `permitAll` when `ledgerlock.mock.enabled=true` (default `true` in `application.yaml`; set `MOCK_BILLERS=false` in production) |

---

## 7. Core Business Rules

- **Money Precision:** All monetary values, fees, and percentages use `java.math.BigDecimal` (`RoundingMode.HALF_UP`, scale `2` for EGP, `NUMERIC(19,2)` in PostgreSQL). Floating-point types (`double`, `float`) are forbidden.
- **Append-Only Ledger:** `availableBalance` and `heldBalance` on a wallet are never overwritten directly; every balance change appends an immutable `LedgerEntry` (`TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`, `FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`, `REFUND`), and balances equal the algebraic sum of ledger movements.
- **Pessimistic Locking & Idempotency:** Wallet holds, captures, and releases—as well as async callback settlement—use `@Lock(LockModeType.PESSIMISTIC_WRITE)` following a deterministic lock DAG (`pg_advisory_xact_lock(idempotencyKey)` -> `payments` -> `users` in ascending UUID order -> `agent_commission_recoveries` -> `wallets`). Payment requests enforce a unique `idempotency_key` and reject payload mismatches with `409 Conflict`.
- **Payment State Machine:** Transitions strictly follow `INITIATED` -> `FUNDS_HELD` / `REJECTED` -> `SENT_TO_BILLER` -> `COMPLETED` / `FAILED` / `UNKNOWN` -> `REFUNDED`, and `COMPLETED` -> `REFUND_REQUESTED` -> `COMPLETED` / `REFUNDED`, with every transition recorded in `payment_state_history`.
- **Timeout Safety (`UNKNOWN`):** Timed-out biller calls transition to `UNKNOWN` with funds remaining held and are never treated as failed or automatically refunded. `UnknownPaymentRetryScheduler` re-queries them up to 3 times (`1m`, `5m`, `15m`).

---

## 8. Testing and Code Quality

```bash
# Apply Google Java Format
./mvnw spotless:apply

# Check formatting and Checkstyle (google_checks.xml)
./mvnw spotless:check checkstyle:check

# Run unit tests, Testcontainers integration tests, ArchUnit, and JaCoCo check
./mvnw verify
```

- **Coverage Threshold:** JaCoCo (`0.8.14`) enforces a minimum `70%` (`0.70`) line coverage ratio (`COVEREDRATIO`) during `./mvnw verify` (excluding `LedgerLockApplication*`, `**/config/**`, `**/dto/**`, `**/mock/**`).
- **GitHub Actions Workflows:**
  - [ci.yml](./.github/workflows/ci.yml) — Orchestrates PR and `main` push pipelines using reusable workflows:
    - [lint-and-format.yml](./.github/workflows/lint-and-format.yml) — `./mvnw spotless:check checkstyle:check -B`
    - [test.yml](./.github/workflows/test.yml) — `./mvnw verify -Dspotless.check.skip=true -Dcheckstyle.skip=true -B` + JaCoCo artifact upload
    - [sonar.yml](./.github/workflows/sonar.yml) — SonarQube scan & quality gate wait
    - [docker-verify.yml](./.github/workflows/docker-verify.yml) — `docker compose up --build -d` and `/actuator/health` smoke check
    - [deploy.yml](./.github/workflows/deploy.yml) — Automated SSH deployment to production on `main` pushes
  - [perf-test.yml](./.github/workflows/perf-test.yml) — On-demand (`workflow_dispatch`) k6 load test (`100 req/s` for `60s`, `p95 < 500 ms`) and post-run ledger invariant verification (`0,0,0`).

---

## 9. Deployment

Production deployment runs via [docker-compose.yaml](./docker-compose.yaml) combined with [docker-compose.prod.yaml](./docker-compose.prod.yaml) on the external `ledger-lock-net` network (no host ports exposed):

```bash
# Deploy with production profile and .env configuration
docker compose -f docker-compose.yaml -f docker-compose.prod.yaml up -d --build

# Verify container health status
docker inspect --format='{{.State.Health.Status}}' ledger-lock-backend
```

**Automated & Manual Rollback:**
- In CI ([deploy.yml](./.github/workflows/deploy.yml)), if `ledger-lock-backend` fails to report `healthy`, the script automatically resets to the previous commit (`git reset --hard "$PREV_COMMIT"`) and re-runs `docker compose -f docker-compose.yaml -f docker-compose.prod.yaml up -d --build`.
- For manual rollback, check out the previous known-good commit or tag and re-run the same `docker compose -f docker-compose.yaml -f docker-compose.prod.yaml up -d --build` command, then confirm `docker inspect --format='{{.State.Health.Status}}' ledger-lock-backend` returns `healthy`.

---

## 10. Documentation Index

- **Requirements & Integration:**
  - [Software Requirements Specification (`docs/requirements.md`)](./docs/requirements.md)
  - [Frontend Integration Guide (`docs/frontend-integration.md`)](./docs/frontend-integration.md)
- **Phase 1 Design Pack:**
  - [Design Pack Index (`docs/design/README.md`)](./docs/design/README.md)
  - [01 — Use Case Diagram](./docs/design/01-use-case-diagram.md)
  - [02 — Domain & Architecture Class Diagram](./docs/design/02-domain-class-diagram.md)
  - [03 — Sequence Diagrams](./docs/design/03-sequence-diagrams.md)
  - [04 — Payment State Machine Diagram](./docs/design/04-state-machine.md)
  - [05 — Entity-Relationship (ER) Diagram](./docs/design/05-er-diagram.md)
  - [06 — Financial Ledger & Risk Rules](./docs/design/06-financial-ledger.md)
- **Architecture Decision Records (`docs/adr/`):**
  - [ADR Index (`docs/adr/README.md`)](./docs/adr/README.md)
  - [ADR-001: Modular Monolith Architecture](./docs/adr/ADR-001-modular-monolith-architecture.md)
  - [ADR-002: Append-Only Ledger and Pessimistic Locking](./docs/adr/ADR-002-append-only-ledger-and-pessimistic-locking.md)
  - [ADR-003: Self-Contained Stateless JWT Security](./docs/adr/ADR-003-self-contained-stateless-jwt-security.md)
  - [ADR-004: Multi-Protocol Biller Adapter Isolation](./docs/adr/ADR-004-multi-protocol-biller-adapter-isolation.md)
  - [ADR-005: Kafka Event-Driven Notifications and Reconciliation](./docs/adr/ADR-005-kafka-event-driven-notifications-and-reconciliation.md)
  - [AI Review Lessons](./docs/ai-review-lessons.md)
- **Testing, Performance & Governance:**
  - [Phase 2 Final Report (`docs/final-report.md`)](./docs/final-report.md)
  - [Final Project Report (`docs/final-report/LedgerLock_Final_Report.md`)](./docs/final-report/LedgerLock_Final_Report.md)
  - [Wallet & Accounts Testing Matrix (`docs/testing-wallet.md`)](./docs/testing-wallet.md)
  - [Performance Test Suite & Results (`docs/performance-results.md`)](./docs/performance-results.md)
  - [AI Prompt Log (`docs/prompt-log.md`)](./docs/prompt-log.md)
  - [AI Agents Workspace Rules (`AGENTS.md`)](./AGENTS.md)
  - [Workspace Rules Mirror (`.agents/rules/rules.md`)](./.agents/rules/rules.md)
