# LedgerLock — Frontend Integration Guide

> **Status:** Complete (Release `1.0.0`, OpenAPI `1.0.0`).

---

## 1. Quick Start

LedgerLock (`ledger-lock/back-end`) is an Egyptian EGP digital wallet and utility bill-payment backend platform
implementing the PayLink specification. It exposes a stateless REST/JSON API under `/api/v1` (with CSV upload on
`POST /api/v1/reconciliation/reports`). All JSON endpoints accept and return `application/json` (errors return either
`{"error": "..."}` from `AccountsExceptionHandler` / Spring Security or RFC 7807 `application/problem+json`
`ProblemDetail` from `catalog`, `integration`, `payment`, `notifications`, and `reconciliation`).

Authentication uses self-contained stateless HS256 JWT bearer tokens issued by `POST /api/v1/auth/login`. Protected
endpoints require `Authorization: Bearer <accessToken>` (see [Section 3](#3-authentication-and-authorization)). **CORS
Support:** Externalized CORS is configured via `CORS_ALLOWED_ORIGINS` (`ledgerlock.security.cors.allowed-origins`),
defaulting to `http://localhost:4200` in local development and disabled in `prod` unless explicitly configured.

### First 5 Calls (Verified Existing Endpoints)

1. **Register a customer:** `POST /api/v1/auth/register` (returns `201 Created` with `id`, `role: "CUSTOMER"`,
   `verificationLevel: "BASIC"`).
2. **Log in to obtain a JWT:** `POST /api/v1/auth/login` (returns `200 OK` with `accessToken`, `tokenType: "Bearer"`,
   `expiresIn`).
3. **Check your wallet:** `GET /api/v1/wallets/me` with `Authorization: Bearer <accessToken>` (returns `200 OK` with
   `availableBalance: 0.00`, `heldBalance: 0.00`, `currency: "EGP"`).
4. **Top up your wallet:** `POST /api/v1/wallets/top-ups` with `method: "CARD_SIMULATED"` and an `idempotencyKey`
   (returns `200 OK` with the `TOP_UP` ledger entry).
5. **Browse active billers:** `GET /api/v1/billers` (returns `200 OK` with seeded billers `ELECTROCO`, `AQUACO`,
   `TOPUPNET`, `NETCO` and their input field schemas), then inquire (`POST /api/v1/payments/inquiries`) and pay
   (`POST /api/v1/payments`).

**Section Links:**

- [2. Environment and Integration Setup](#2-environment-and-integration-setup)
- [3. Authentication and Authorization](#3-authentication-and-authorization)
- [4. Domain Data and Enums](#4-domain-data-and-enums)
- [5. API Contract Reference](#5-api-contract-reference)
- [6. Security and Browser Access](#6-security-and-browser-access)
- [7. Frontend Business Rules](#7-frontend-business-rules)
- [8. Errors and Edge Cases](#8-errors-and-edge-cases)
- [9. Integration Examples](#9-integration-examples)
- [10. Known Gaps and Integration Risks](#10-known-gaps-and-integration-risks)
- [Open Questions for Backend](#open-questions-for-backend)
- [Related Documentation](#related-documentation)

---

## 2. Environment and Integration Setup

### Environments & Base URLs

| Environment                    | Base URL                                             | Port / Network Exposure                                                            | Source                                                 |
|:-------------------------------|:-----------------------------------------------------|:-----------------------------------------------------------------------------------|:-------------------------------------------------------|
| Local (Docker Compose / Maven) | `http://localhost:8080` (or `http://127.0.0.1:8080`) | `127.0.0.1:8080->8080` (`docker-compose.override.yaml`)                            | `docker-compose.override.yaml:65`                      |
| Production (`prod` profile)    | `https://ledger-lock-api.eyadsharkawy.tech`          | No host port exposed; container on external `ledger-lock-net` behind reverse proxy | `application.yaml:44`, `docker-compose.prod.yaml:5-24` |

### Swagger UI & OpenAPI JSON

- **Swagger UI (Local):** `http://localhost:8080/swagger-ui/index.html` (`GET /` returns `302 Found` redirecting to
  `/swagger-ui/index.html`)
- **Swagger UI (Production):** `https://ledger-lock-api.eyadsharkawy.tech/` (redirects to `/swagger-ui/index.html`)
- **OpenAPI 3 JSON:** `/v3/api-docs`

### Environment Variables

| Variable                                                   | Required in `prod`? | Default (`application.yaml`)                                                             | Meaning & Frontend Relevance                                                                                     |
|:-----------------------------------------------------------|:--------------------|:-----------------------------------------------------------------------------------------|:-----------------------------------------------------------------------------------------------------------------|
| `SPRING_DATASOURCE_URL`                                    | Yes                 | *(override/local only)*                                                                  | PostgreSQL JDBC URL                                                                                              |
| `SPRING_DATASOURCE_USERNAME`                               | Yes                 | *(override/local only)*                                                                  | PostgreSQL username                                                                                              |
| `SPRING_DATASOURCE_PASSWORD`                               | Yes                 | *(override/local only)*                                                                  | PostgreSQL password                                                                                              |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS`                           | Yes                 | *(override/local only)*                                                                  | Kafka bootstrap server                                                                                           |
| `JWT_SECRET`                                               | Yes                 | `dev-only-insecure-jwt-secret-change-me-32-bytes` (non-prod only)                        | HS256 signing secret                                                                                             |
| `JWT_TTL`                                                  | No                  | `1h`                                                                                     | **Frontend-relevant:** JWT access token lifetime                                                                 |
| `CORS_ALLOWED_ORIGINS`                                     | No                  | `http://localhost:4200` (empty in `prod`)                                                | **Frontend-relevant:** Comma-separated allowed browser origins for CORS                                          |
| `BOOTSTRAP_ADMIN_*`                                        | No                  | *(empty)*                                                                                | Optional startup `ADMIN` account (`FULL_NAME`, `EMAIL`, `PHONE`, `PASSWORD`)                                     |
| `MOCK_BILLERS`                                             | No                  | `true`                                                                                   | **Frontend-relevant (local testing):** Enables `/mock/**` biller controllers when `true` (set `false` in `prod`) |
| `DEV_HEADER_AUTH`                                          | No                  | `false`                                                                                  | **Frontend-relevant (local testing):** Enables `X-Actor-Id` / `X-Actor-Role` filter in `!prod` profiles          |
| `OPENAPI_SERVER_URL`                                       | No                  | `https://ledger-lock-api.eyadsharkawy.tech`                                              | **Frontend-relevant:** Server URL advertised in `/v3/api-docs`                                                   |
| `BILLER_TIMEOUT`                                           | No                  | `10s`                                                                                    | Outbound biller HTTP/SOAP timeout                                                                                |
| `ELECTROCO_URL`, `ELECTROCO_VERSION`, `ELECTROCO_HMAC_KEY` | No                  | `http://localhost:8080/mock/electroco`, `v1`, empty                                      | ElectroCo adapter settings                                                                                       |
| `AQUACO_URL`                                               | No                  | `http://localhost:8080/mock/aquaco`                                                      | AquaCo adapter URL                                                                                               |
| `TOPUPNET_URL`, `TOPUPNET_CALLBACK_URL`                    | No                  | `http://localhost:8080/mock/topupnet`, `http://localhost:8080/api/v1/callbacks/topupnet` | TopUpNet adapter and callback URL                                                                                |
| `NETCO_OUTBOX`                                             | No                  | `netco-outbox`                                                                           | Directory for NetCo CSV batch files                                                                              |

### Running Locally & Health Check

- **Docker Compose (full stack):**
  ```bash
  docker compose up --build -d
  ```
- **Maven (requires running PostgreSQL and Kafka):**
  ```bash
  ./mvnw spring-boot:run
  ```
- **Health Check (`permitAll`):**
  ```bash
  curl http://127.0.0.1:8080/actuator/health
  ```
  Returns HTTP `200` with `{"status":"UP"}` when healthy (`docker-compose.yaml:9,13`).

### Seed Data (from Flyway Migrations)

- **Seeded Billers (`V3__seed_billers.sql`):**
    - `ELECTROCO` (`REST_JSON`) -> service `ELECTRICITY` (`5.00`–`10000.00` EGP), required field `meterNumber`
      (`^[0-9]{6,12}$`)
    - `AQUACO` (`SOAP_XML`) -> service `WATER` (`5.00`–`10000.00` EGP), required field `customerNumber`
      (`^[0-9]{6,12}$`)
    - `TOPUPNET` (`ASYNC_REST`) -> service `MOBILE_TOPUP` (`5.00`–`10000.00` EGP), required field `phoneNumber`
      (`^01[0125][0-9]{8}$`)
    - `NETCO` (`BATCH_CSV`) -> service `INTERNET` (`5.00`–`10000.00` EGP), required field `accountNumber`
      (`^[0-9]{6,12}$`)
- **Seeded Users & Migrations (`V1`–`V11`, `V4__create_accounts_ledger_and_audit.sql`):**
    - Only the internal system actor UUID `00000000-0000-0000-0000-000000000001` (`ADMIN`, `VERIFIED`) is seeded by
      migration, with no `email` or `password_hash` (cannot log in via `/api/v1/auth/login`).
    - **Initial `ADMIN` Bootstrap & Staff Provisioning:** Set `BOOTSTRAP_ADMIN_FULL_NAME`, `BOOTSTRAP_ADMIN_EMAIL`,
      `BOOTSTRAP_ADMIN_PHONE`, and `BOOTSTRAP_ADMIN_PASSWORD` to bootstrap an initial `VERIFIED` `ADMIN` on startup, or
      have an `ADMIN` call `POST /api/v1/admin/accounts` to provision `AGENT`, `SUPPORT`, and `ADMIN` accounts.
      Customers self-register via `POST /api/v1/auth/register`.

---

## 3. Authentication and Authorization

### Mechanism, Token Format & Header

- **Mechanism:** Self-contained stateless HS256 JWT (`SecurityConfiguration.java`, `JwtTokenService.java`). Passwords
  are hashed with `BCryptPasswordEncoder`.
- **Obtaining a Token:** Call `POST /api/v1/auth/login` with `email` and `password`.
- **Token Claims & Lifetime:** Signed JWT containing `sub` (user UUID), `role` (`CUSTOMER`, `AGENT`, `SUPPORT`, or
  `ADMIN`), `iat`, and `exp`. Default TTL is `1h` (`3600` seconds, configurable via `ledgerlock.security.jwt.ttl` /
  `JWT_TTL`).
- **Request Header:** Pass `Authorization: Bearer <accessToken>` on all protected endpoints.
- **Expired / Invalid / Missing Token Behavior:** Spring Security returns `401 Unauthorized` with
  `Content-Type: application/json` and body:
  ```json
  {"error":"Unauthorized"}
  ```
  *(Derived from `SecurityConfiguration.java:68-73`.)*

### Missing Auth Features

The following standard auth flows do **not** exist in the backend:

- **Token Refresh:** **NOT IMPLEMENTED**
- **Logout / Token Revocation:** **NOT IMPLEMENTED**
- **Password Reset / Change Password:** **NOT IMPLEMENTED**
- **Email / Phone Verification:** **NOT IMPLEMENTED**

*Note on Non-Customer Accounts:* `POST /api/v1/auth/register` always creates `CUSTOMER` (`BASIC`), while `ADMIN` users
can provision `AGENT`, `SUPPORT`, and `ADMIN` accounts via `POST /api/v1/admin/accounts` (and an initial `ADMIN` can be
seeded on startup via `BOOTSTRAP_ADMIN_*`).

### Role-by-Endpoint Access Matrix

| Endpoint                                                         | Public (`permitAll`) | `CUSTOMER`              | `AGENT`                          | `SUPPORT` | `ADMIN` | Enforcement Layer                              |
|:-----------------------------------------------------------------|:---------------------|:------------------------|:---------------------------------|:----------|:--------|:-----------------------------------------------|
| `POST /api/v1/auth/register`                                     | Yes                  | Yes                     | Yes                              | Yes       | Yes     | Filter chain (`permitAll`)                     |
| `POST /api/v1/auth/login`                                        | Yes                  | Yes                     | Yes                              | Yes       | Yes     | Filter chain (`permitAll`)                     |
| `GET /actuator/health`, `/`, `/swagger-ui/**`, `/v3/api-docs/**` | Yes                  | Yes                     | Yes                              | Yes       | Yes     | Filter chain (`permitAll`)                     |
| `GET /api/v1/accounts/me`                                        | No                   | Own                     | Own                              | Own       | Own     | Filter chain (`authenticated`)                 |
| `POST /api/v1/admin/accounts/{userId}/verification-upgrade`      | No                   | No                      | No                               | Yes       | Yes     | Filter chain (`hasAnyRole("SUPPORT","ADMIN")`) |
| `POST /api/v1/admin/accounts/{userId}/activate`                  | No                   | No                      | No                               | Yes       | Yes     | Filter chain (`hasAnyRole("SUPPORT","ADMIN")`) |
| `POST /api/v1/admin/accounts/{userId}/deactivate`                | No                   | No                      | No                               | Yes       | Yes     | Filter chain (`hasAnyRole("SUPPORT","ADMIN")`) |
| `POST /api/v1/admin/accounts/{userId}/block`                     | No                   | No                      | No                               | Yes       | No      | Filter chain (`hasRole("SUPPORT")`)            |
| `POST /api/v1/admin/accounts/{userId}/unblock`                   | No                   | No                      | No                               | Yes       | No      | Filter chain (`hasRole("SUPPORT")`)            |
| `GET /api/v1/wallets/me`, `/me/transactions`                     | No                   | Own                     | Own                              | Own       | Own     | Filter chain (`authenticated`)                 |
| `GET /api/v1/wallets/{userId}`, `/{userId}/transactions`         | No                   | Owner only              | Owner only                       | Any       | Any     | Service (`requireActorOrRole`)                 |
| `POST /api/v1/wallets/top-ups`                                   | No                   | `CARD_SIMULATED` (self) | `AGENT_CASH` (target `CUSTOMER`) | No        | No      | Service (`AccountsServiceImpl`)                |
| `GET /api/v1/billers`, `/{code}`, `/{code}/services`             | No                   | Yes                     | Yes                              | Yes       | Yes     | Filter chain (`authenticated`)                 |
| `GET/POST/PUT /api/v1/admin/billers/**` (8 endpoints)            | No                   | No                      | No                               | No        | Yes     | Filter chain (`hasRole("ADMIN")`)              |
| `POST /api/v1/payments/inquiries`                                | No                   | Yes                     | Yes                              | Yes       | Yes     | Filter chain (`authenticated`)                 |
| `POST /api/v1/payments`                                          | No                   | Self                    | For `CUSTOMER`                   | No        | No      | Service (`PaymentExecutionService`)            |
| `GET /api/v1/payments/{reference}`                               | No                   | Payer only              | Payer only                       | Any       | Any     | Controller (`requireActorOrRole`)              |
| `POST /api/v1/payments/{reference}/refund-requests`              | No                   | Payer only              | No                               | No        | No      | Service (`PaymentExecutionService`)            |
| `POST /api/v1/payments/{reference}/refund-approve`               | No                   | No                      | No                               | Yes       | No      | Service (`PaymentExecutionService`)            |
| `POST /api/v1/payments/{reference}/refund-reject`                | No                   | No                      | No                               | Yes       | No      | Service (`PaymentExecutionService`)            |
| `GET /api/v1/notifications`                                      | No                   | Yes *(no filter)*       | Yes *(no filter)*                | Yes       | Yes     | Filter chain (`authenticated`)                 |
| `POST /api/v1/reconciliation/reports`                            | No                   | No                      | No                               | Yes       | Yes     | Service (`ReconciliationService`)              |
| `GET /api/v1/reconciliation/reports`, `/{id}`                    | No                   | Yes *(no filter)*       | Yes *(no filter)*                | Yes       | Yes     | Filter chain (`authenticated`)                 |

---

## 4. Domain Data and Enums

### Enumerations

- **`AccountRole`** (`accounts/AccountRole.java`):
    - `CUSTOMER` — Standard wallet holder; pays bills, requests refunds, tops up via `CARD_SIMULATED`.
    - `AGENT` — Retail terminal operator; pays bills for customers (40% fee commission) and performs `AGENT_CASH`
      top-ups.
    - `SUPPORT` — Customer support; blocks/unblocks accounts, approves/rejects refunds, runs reconciliation, views any
      wallet/payment.
    - `ADMIN` — System administrator; manages biller catalog, upgrades/activates/deactivates accounts, runs
      reconciliation.
- **`VerificationLevel`** (`accounts/domain/VerificationLevel.java`):
    - `BASIC` — Default on registration; 5,000.00 EGP daily principal limit.
    - `VERIFIED` — Upgraded by `SUPPORT`/`ADMIN`; 30,000.00 EGP daily principal limit.
- **`PaymentStatus`** (`payment/domain/PaymentStatus.java`):
    - `INITIATED` — Payment record created, awaiting fraud/hold.
    - `FUNDS_HELD` — Fraud passed and wallet funds reserved (`HOLD`).
    - `REJECTED` — *(Terminal)* Rejected by fraud rules or insufficient funds before biller dispatch.
    - `SENT_TO_BILLER` — Dispatched to external biller adapter.
    - `COMPLETED` — Settled and captured (`CAPTURE` + `FEE_REVENUE` + optional `AGENT_COMMISSION`).
    - `FAILED` — Intermediate state when biller refuses payment; immediately transitions to `REFUNDED` with `RELEASE`.
    - `UNKNOWN` — Biller timed out or returned `UNKNOWN`; funds remain held pending async callback or re-query.
    - `REFUND_REQUESTED` — Payer requested post-completion refund; awaiting `SUPPORT` decision (no money moved).
    - `REFUNDED` — *(Terminal)* Either hold released after `FAILED` or post-completion refund approved by `SUPPORT`.
- **`LedgerEntryType`** (`accounts/domain/LedgerEntryType.java`):
    - `TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`, `FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`,
      `COMMISSION_RECOVERY`, `REFUND`.
- **`TopUpMethod`** (`accounts/TopUpMethod.java`):
    - `CARD_SIMULATED` (allowed for `CUSTOMER` on self), `AGENT_CASH` (allowed for `AGENT` targeting an active
      `CUSTOMER`).
- **`ServiceCategory`** (`fees/ServiceCategory.java`):
    - `ELECTRICITY`, `WATER`, `MOBILE_TOPUP`, `INTERNET`.
- **`BillerProtocol`** (`catalog/BillerProtocol.java`):
    - `REST_JSON`, `SOAP_XML`, `ASYNC_REST`, `BATCH_CSV`.
- **`FraudRejectionCode`** (`fraud/FraudRejectionCode.java`):
    - `ACCOUNT_INACTIVE`, `ACCOUNT_MANUALLY_BLOCKED`, `ACCOUNT_TEMPORARILY_BLOCKED`, `VELOCITY_LIMIT_EXCEEDED`,
      `SINGLE_LIMIT_EXCEEDED`, `DAILY_LIMIT_EXCEEDED`, `INSUFFICIENT_FUNDS`.
- **`NotificationChannel`** (`notifications/NotificationChannel.java`):
    - `SMS`, `PUSH`, `EMAIL` *(Note: `EMAIL` has no active dispatcher; `NotificationService` dispatches `SMS` and `PUSH`
      only).*
- **`NotificationStatus`** (`notifications/NotificationStatus.java`):
    - `PENDING`, `SENT`, `UNDELIVERED`.
- **`DiscrepancyType`** (`reconciliation/DiscrepancyType.java`):
    - `MISSING_IN_LEDGERLOCK`, `MISSING_IN_BILLER_FILE`, `STATUS_MISMATCH`, `AMOUNT_MISMATCH`.
- **`BillerPaymentStatus`** (`integration/BillerContract.java`, internal/integration):
    - `CONFIRMED`, `REFUSED`, `PENDING`, `UNKNOWN`.
- **`NetCoItemStatus`** (`integration/netco/NetCoItemStatus.java`, internal/integration):
    - `QUEUED`, `SENT`, `PAID`, `FAILED`.

### Payment State Transition Table

| From               | To                 | Trigger / Operation                                       | Actor                                 | Terminal?            |
|:-------------------|:-------------------|:----------------------------------------------------------|:--------------------------------------|:---------------------|
| *(new)*            | `INITIATED`        | `POST /api/v1/payments`                                   | `CUSTOMER` / `AGENT`                  | No                   |
| `INITIATED`        | `REJECTED`         | Fraud rule or insufficient funds                          | System (in `executePayment`)          | **Yes (`REJECTED`)** |
| `INITIATED`        | `FUNDS_HELD`       | Fraud passed + `LedgerEntry(HOLD)`                        | System (in `executePayment`)          | No                   |
| `FUNDS_HELD`       | `SENT_TO_BILLER`   | Dispatched to `BillerAdapter`                             | System (in `executePayment`)          | No                   |
| `SENT_TO_BILLER`   | `COMPLETED`        | Biller confirms / async callback / NetCo `PAID`           | Initiator or `SYSTEM_ACTOR_ID`        | No                   |
| `SENT_TO_BILLER`   | `FAILED`           | Biller refuses / async callback `FAILED` / NetCo `FAILED` | Initiator or `SYSTEM_ACTOR_ID`        | No                   |
| `SENT_TO_BILLER`   | `UNKNOWN`          | Biller timeout (`>10s`), 5xx, or `PENDING`/`UNKNOWN`      | Initiator or `SYSTEM_ACTOR_ID`        | No                   |
| `UNKNOWN`          | `COMPLETED`        | Async callback or `UnknownPaymentRetryScheduler` confirms | `SYSTEM_ACTOR_ID` (`SUPPORT`/`ADMIN`) | No                   |
| `UNKNOWN`          | `FAILED`           | Async callback or `UnknownPaymentRetryScheduler` refuses  | `SYSTEM_ACTOR_ID` (`SUPPORT`/`ADMIN`) | No                   |
| `FAILED`           | `REFUNDED`         | Automatic hold release (`LedgerEntry(RELEASE)`)           | Initiator or `SYSTEM_ACTOR_ID`        | **Yes (`REFUNDED`)** |
| `COMPLETED`        | `REFUND_REQUESTED` | `POST /api/v1/payments/{reference}/refund-requests`       | Payer (`CUSTOMER`)                    | No                   |
| `REFUND_REQUESTED` | `COMPLETED`        | `POST /api/v1/payments/{reference}/refund-reject`         | `SUPPORT`                             | No                   |
| `REFUND_REQUESTED` | `REFUNDED`         | `POST /api/v1/payments/{reference}/refund-approve`        | `SUPPORT`                             | **Yes (`REFUNDED`)** |

---

## 5. API Contract Reference

> **Controller vs. OpenAPI Discrepancy (`DISC-01`, UNRESOLVED):** `OpenApiConfig` defines the `bearerAuth` security
> scheme in `components.securitySchemes`, but attaches no global `SecurityRequirement` or per-operation
> `@SecurityRequirement`. In actual runtime (`SecurityConfiguration`), all endpoints except the `permitAll` list require
> `Authorization: Bearer <token>`.

> **Controller vs. OpenAPI Discrepancy (`DISC-02`, UNRESOLVED):** Controllers declare `@Tag` names `"Authentication"`,
> `"Accounts"`, and `"Wallet"`, whereas `OpenApiConfig.ledgerLockOpenApi` only registers 5 top-level tags
> (`Biller Catalog`, `Biller Integration`, `Payments`, `Notifications`, `Reconciliation`).

---

### 5.1 Authentication & Accounts (`accounts`)

> **Controller vs. OpenAPI Discrepancy (`DISC-03`, UNRESOLVED):** `AuthController`, `AccountController`,
> `AdminAccountsController`, and `WalletController` have no `@Operation`, `@ApiResponse`, `@Parameter`, or `@Schema`
> annotations. Springdoc infers default `200` responses only and omits `400`/`401`/`403`/`404`/`409` `{"error": "..."}`
> schemas from `AccountsExceptionHandler` and role requirements.

#### `POST /api/v1/auth/register`

- **Purpose:** Register a new `CUSTOMER` account (`BASIC` verification) and initialize an `EGP` wallet (`0.00`
  available, `0.00` held).
- **Required Role:** Public (`permitAll`).
- **Headers:** `Content-Type: application/json`.
- **Request Body (`RegisterCustomerRequest`):**

| Field         | Type     | Required | Nullable | Constraints                               |
|:--------------|:---------|:---------|:---------|:------------------------------------------|
| `fullName`    | `string` | Yes      | No       | `@NotBlank`, `@Size(max = 255)`           |
| `email`       | `string` | Yes      | No       | `@NotBlank`, `@Email`, `@Size(max = 255)` |
| `phoneNumber` | `string` | Yes      | No       | `@NotBlank`, `@Size(max = 32)`            |
| `password`    | `string` | Yes      | No       | `@NotBlank`                               |

- **Success:** `201 Created` (`RegisterCustomerResponse`: `id`, `fullName`, `email`, `phoneNumber`, `role`,
  `verificationLevel`).
- **Errors:** `400` (`{"error": "..."}` on validation failure); `409` (`{"error": "..."}` on duplicate email or
  phoneNumber).
- **Example (derived from `AuthControllerTest` & `AuthController.java`):**
  ```json
  // Request
  {
    "fullName": "Nour Hassan",
    "email": "nour@example.com",
    "phoneNumber": "+201012345678",
    "password": "StrongPassword123!"
  }
  ```
- **Evidence:** `AuthController`, `AccountsExceptionHandler`, `AuthControllerTest`, `JwtAuthenticationIntegrationTests`,
  `AccountLedgerPersistenceTests`.

#### `POST /api/v1/auth/login`

- **Purpose:** Authenticate with email and password and obtain a stateless HS256 JWT.
- **Required Role:** Public (`permitAll`).
- **Headers:** `Content-Type: application/json`.
- **Request Body (`LoginRequest`):**

| Field      | Type     | Required | Nullable | Constraints                               |
|:-----------|:---------|:---------|:---------|:------------------------------------------|
| `email`    | `string` | Yes      | No       | `@NotBlank`, `@Email`, `@Size(max = 255)` |
| `password` | `string` | Yes      | No       | `@NotBlank`                               |

- **Success:** `200 OK` (`LoginResponse`: `accessToken`, `tokenType` = `"Bearer"`, `expiresIn` in seconds).
- **Errors:** `400` (`{"error": "..."}` validation); `401` (`{"error": "Invalid email or password"}` for unknown email,
  wrong password, or inactive account).
- **Example (derived from `JwtAuthenticationIntegrationTests` & `AuthController.java`):**
  ```json
  // Response (200 OK)
  {
    "accessToken": "<jwt>",
    "tokenType": "Bearer",
    "expiresIn": 3600
  }
  ```
- **Evidence:** `AuthController`, `AccountsServiceImpl`, `JwtTokenService`, `JwtAuthenticationIntegrationTests`.

#### `GET /api/v1/accounts/me`

- **Purpose:** Retrieve the authenticated user's profile without `passwordHash`.
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Success:** `200 OK` (`AccountDetails`: `id`, `role`, `verificationLevel`, `active`, `manuallyBlocked`,
  `velocityBlockedUntil`, `fullName`, `email`, `phoneNumber`).
- **Errors:** `401` (`{"error":"Unauthorized"}`). **NO TEST EVIDENCE** for `401`/`404`.
- **Evidence:** `AccountController`, `AccountDetails`, `AccountEndpointsControllerTest`.

#### `POST /api/v1/admin/accounts/{userId}/verification-upgrade`

- **Purpose:** Upgrade an account's verification level from `BASIC` to `VERIFIED` (raising daily limit from 5,000 to
  30,000 EGP).
- **Required Role:** `SUPPORT` or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `userId` (`UUID`).
- **Request Body (`ReasonRequest`):** `reason` (`string`, required, `@NotBlank`, `@Size(max = 500)`).
- **Success:** `200 OK` (`AccountProfile`).
- **Errors:** `400` (blank reason), `401` (unauthenticated), `403` (role not `SUPPORT`/`ADMIN`), `404` (user not found),
  `409` (already `VERIFIED`).
- **Evidence:** `AdminAccountsController`, `AccountProfile`, `AccountEndpointsControllerTest`.

#### `POST /api/v1/admin/accounts/{userId}/activate`

- **Purpose:** Activate a deactivated user account.
- **Required Role:** `SUPPORT` or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `userId` (`UUID`).
- **Request Body (`ReasonRequest`):** `reason` (`string`, required, `@NotBlank`, `@Size(max = 500)`).
- **Success:** `200 OK` (`AccountProfile`).
- **Errors:** `400`, `401`, `403`, `404` (`NoSuchElementException`).
- **Evidence:** `AdminAccountsController`, `AccountProfile`, `AccountEndpointsControllerTest`.

#### `POST /api/v1/admin/accounts/{userId}/deactivate`

- **Purpose:** Deactivate a user account.
- **Required Role:** `SUPPORT` or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `userId` (`UUID`).
- **Request Body (`ReasonRequest`):** `reason` (`string`, required, `@NotBlank`, `@Size(max = 500)`).
- **Success:** `200 OK` (`AccountProfile`).
- **Errors:** `400`, `401`, `403`, `404`.
- **Evidence:** `AdminAccountsController`, `AccountProfile`, `AccountEndpointsControllerTest`.

#### `POST /api/v1/admin/accounts/{userId}/block`

- **Purpose:** Manually block a user account (`manuallyBlocked = true`).
- **Required Role:** `SUPPORT` only.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `userId` (`UUID`).
- **Request Body (`ReasonRequest`):** `reason` (`string`, required, `@NotBlank`, `@Size(max = 500)`).
- **Success:** `200 OK` (`AccountProfile`).
- **Errors:** `400`, `401`, `403` (including `ADMIN`), `404`.
- **Evidence:** `AdminAccountsController`, `AccountProfile`, `AccountEndpointsControllerTest`.

#### `POST /api/v1/admin/accounts/{userId}/unblock`

- **Purpose:** Remove manual block from a user account (`manuallyBlocked = false`).
- **Required Role:** `SUPPORT` only.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `userId` (`UUID`).
- **Request Body (`ReasonRequest`):** `reason` (`string`, required, `@NotBlank`, `@Size(max = 500)`).
- **Success:** `200 OK` (`AccountProfile`).
- **Errors:** `400`, `401`, `403` (including `ADMIN`), `404`.
- **Evidence:** `AdminAccountsController`, `AccountProfile`, `AccountEndpointsControllerTest`.

---

### 5.2 Wallets & Top-Ups (`accounts`)

#### `GET /api/v1/wallets/me`

- **Purpose:** Retrieve the authenticated user's wallet (`walletId`, `currency`, `availableBalance`, `heldBalance`).
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Success:** `200 OK` (`WalletResponse`).
- **Errors:** `401` (`{"error":"Unauthorized"}`). **NO TEST EVIDENCE** for `401`/`404`.
- **Evidence:** `WalletController`, `WalletController.WalletResponse`, `WalletControllerTest`,
  `WalletTopUpControllerTest`.

#### `GET /api/v1/wallets/me/transactions`

- **Purpose:** Paginated ledger history for the authenticated user's wallet.
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Query Parameters:**
    - `page` (`int`, default `0`, must be `>= 0`)
    - `size` (`Integer`, optional, default `20`, max `100` from `WalletProperties`)
    - `type` (`LedgerEntryType`, optional filter)
    - `sort` (`string`, default `"asc"`, allowed `"asc"` or `"desc"`, sorts by `createdAt, id`)
- **Success:** `200 OK` (`WalletTransactionsResponse`: `items` of `LedgerEntryResponse`, `page`, `size`,
  `totalElements`, `totalPages`).
- **Errors:** `400` (`{"error": "..."}` on invalid `page`, `size`, `type`, or `sort`), `401`.
- **Evidence:** `WalletController`, `WalletController.WalletTransactionsResponse`, `WalletControllerTest`.

#### `GET /api/v1/wallets/{userId}`

- **Purpose:** Retrieve wallet snapshot for a specific user.
- **Required Role:** Owner (`actorId == userId`), `SUPPORT`, or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `userId` (`UUID`).
- **Success:** `200 OK` (`WalletResponse`).
- **Errors:** `401`, `403` (other customer/agent), `404` (user/wallet not found).
- **Evidence:** `WalletController`, `WalletController.WalletResponse`, `WalletControllerTest`.

#### `GET /api/v1/wallets/{userId}/transactions`

- **Purpose:** Paginated ledger history for a specific user's wallet.
- **Required Role:** Owner (`actorId == userId`), `SUPPORT`, or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `userId` (`UUID`).
- **Query Parameters:** Same as `GET /api/v1/wallets/me/transactions`.
- **Success:** `200 OK` (`WalletTransactionsResponse`).
- **Errors:** `400`, `401`, `403`, `404`.
- **Evidence:** `WalletController`, `WalletController.WalletTransactionsResponse`, `WalletControllerTest`.

#### `POST /api/v1/wallets/top-ups`

- **Purpose:** Credit an EGP wallet via `CARD_SIMULATED` (customer self top-up) or `AGENT_CASH` (agent topping up an
  active customer). Idempotent per `(walletId, idempotencyKey)`.
- **Required Role:** `CUSTOMER` (`CARD_SIMULATED` on self) or `AGENT` (`AGENT_CASH` targeting an active `CUSTOMER`).
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Request Body (`TopUpRequest`):**

| Field            | Type          | Required    | Nullable | Constraints                                                                                             |
|:-----------------|:--------------|:------------|:---------|:--------------------------------------------------------------------------------------------------------|
| `amount`         | `BigDecimal`  | Yes         | No       | `@NotNull`; must be within `[10.00, 50000.00]` EGP (`WalletProperties`), scale `<= 2`                   |
| `method`         | `TopUpMethod` | Yes         | No       | `@NotNull` (`CARD_SIMULATED` or `AGENT_CASH`)                                                           |
| `idempotencyKey` | `string`      | Yes         | No       | `@NotBlank`, `@Size(max = 128)`                                                                         |
| `targetUserId`   | `UUID`        | Conditional | Yes      | Optional for `CARD_SIMULATED` (defaults to actor if null); required/must be `CUSTOMER` for `AGENT_CASH` |

- **Success:** `200 OK` (`LedgerEntryResponse`: `id`, `type: "TOP_UP"`, `amount`, `paymentReference`, `reason`,
  `availableAfter`, `heldAfter`, `createdAt`).
- **Errors:** `400` (invalid amount/precision/bounds), `401`, `403` (role/method mismatch or customer targeting another
  user), `409` (inactive target account).
- **Example (derived from `WalletTopUpControllerTest` & `WalletController.java`):**
  ```json
  // Request (Customer CARD_SIMULATED)
  {
    "amount": 250.00,
    "method": "CARD_SIMULATED",
    "idempotencyKey": "topup-001"
  }
  ```
- **Evidence:** `WalletController`, `WalletController.TopUpRequest`, `WalletController.LedgerEntryResponse`,
  `WalletTopUpControllerTest`.

---

### 5.3 Biller Catalog (`catalog`)

> **Controller vs. OpenAPI Discrepancy (`DISC-07`, UNRESOLVED):** `BillerCatalogController` `@ApiResponse` annotations
> omit `401` on all endpoints and omit `403` on `/api/v1/admin/billers/**`, whereas `SecurityConfiguration` enforces JWT
> authentication (`401`) and `ADMIN` role (`403`) on `/api/v1/admin/**`.

#### `GET /api/v1/billers`

- **Purpose:** List all active billers with their active services and required input fields.
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Success:** `200 OK` (`List<BillerDto>`).
- **Errors:** `401` (Controller/Security; omitted in OpenAPI).
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `CatalogApiTest`,
  `JwtAuthenticationIntegrationTests`.

#### `GET /api/v1/billers/{code}`

- **Purpose:** Get an active biller by code (case-insensitive).
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `code` (`string`, e.g., `ELECTROCO`).
- **Success:** `200 OK` (`BillerDto`).
- **Errors:** `401`, `404` (`ProblemDetail` `errorCode: "BILLER_NOT_FOUND"`).
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `CatalogExceptionHandler`, `CatalogApiTest`.

#### `GET /api/v1/billers/{code}/services`

- **Purpose:** List active services and input field schemas for an active biller.
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `code` (`string`).
- **Success:** `200 OK` (`List<ServiceDto>`).
- **Errors:** `401`, `404`. **NO TEST EVIDENCE** for `404`.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.ServiceDto`, `CatalogApiTest`.

#### `GET /api/v1/admin/billers`

- **Purpose:** List all billers including inactive ones.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Success:** `200 OK` (`List<BillerDto>`). **NO TEST EVIDENCE** for `200` body.
- **Errors:** `401`, `403` (omitted in OpenAPI).
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `JwtAuthenticationIntegrationTests`.

#### `GET /api/v1/admin/billers/{code}`

- **Purpose:** Get any biller by code regardless of active status.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `code` (`string`).
- **Success:** `200 OK` (`BillerDto`).
- **Errors:** `401`, `403` (omitted in OpenAPI), `404`. **NO TEST EVIDENCE** for `403`/`404`.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `CatalogApiTest`.

#### `POST /api/v1/admin/billers`

- **Purpose:** Create a new biller definition.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Request Body (`BillerUpsert`):**

| Field      | Type             | Required | Nullable | Constraints                                                     |
|:-----------|:-----------------|:---------|:---------|:----------------------------------------------------------------|
| `code`     | `string`         | Yes      | No       | `@NotBlank`                                                     |
| `name`     | `string`         | Yes      | No       | `@NotBlank`                                                     |
| `protocol` | `BillerProtocol` | Yes      | No       | `@NotNull` (`REST_JSON`, `SOAP_XML`, `ASYNC_REST`, `BATCH_CSV`) |

- **Success:** `201 Created` (`BillerDto`).
- **Errors:** `400` (`ProblemDetail`), `401`, `403`.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerUpsert`, `CatalogDtos.BillerDto`, `CatalogApiTest`.

#### `PUT /api/v1/admin/billers/{code}`

- **Purpose:** Update an existing biller's `name` and `protocol`.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `code` (`string`).
- **Request Body (`BillerUpsert`):** Same fields as `POST /api/v1/admin/billers`.
- **Success:** `200 OK` (`BillerDto`).
- **Errors:** `400`, `401`, `403`, `404`. **NO TEST EVIDENCE** (no request, response, or error test coverage).
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerUpsert`, `CatalogDtos.BillerDto` (**NO TEST EVIDENCE**).

#### `POST /api/v1/admin/billers/{code}/enable`

- **Purpose:** Enable a biller (`active = true`).
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `code` (`string`).
- **Success:** `200 OK` (`BillerDto`).
- **Errors:** `401`, `403`, `404`. **NO TEST EVIDENCE** for errors.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `CatalogApiTest`.

#### `POST /api/v1/admin/billers/{code}/disable`

- **Purpose:** Disable a biller (`active = false`).
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `code` (`string`).
- **Success:** `200 OK` (`BillerDto`).
- **Errors:** `401`, `403`, `404`. **NO TEST EVIDENCE** for errors.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.BillerDto`, `CatalogApiTest`.

#### `POST /api/v1/admin/billers/{code}/services`

- **Purpose:** Add a service and its input field schema to an existing biller.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `code` (`string`).
- **Request Body (`ServiceDto`):**

| Field       | Type             | Required | Nullable | Constraints                                                                              |
|:------------|:-----------------|:---------|:---------|:-----------------------------------------------------------------------------------------|
| `code`      | `string`         | Yes      | No       | `@NotBlank`                                                                              |
| `name`      | `string`         | Yes      | No       | `@NotBlank`                                                                              |
| `minAmount` | `BigDecimal`     | Yes      | No       | `@NotNull`, `@DecimalMin("0.01")`                                                        |
| `maxAmount` | `BigDecimal`     | Yes      | No       | `@NotNull`, `@DecimalMin("0.01")`, must be `>= minAmount`                                |
| `active`    | `Boolean`        | No       | Yes      | Defaults to `true` if null                                                               |
| `fields`    | `List<FieldDto>` | No       | Yes      | Validated with `@Valid` (`name` `@NotBlank`, `label` `@NotBlank`, `pattern`, `required`) |

- **Success:** `201 Created` (`ServiceDto`).
- **Errors:** `400`, `401`, `403`, `404`.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.ServiceDto`, `CatalogApiTest`.

#### `PUT /api/v1/admin/billers/{code}/services/{serviceCode}`

- **Purpose:** Update amount bounds, active flag, and input fields of a biller service.
- **Required Role:** `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `code` (`string`), `serviceCode` (`string`).
- **Request Body (`ServiceDto`):** Same fields as `POST /api/v1/admin/billers/{code}/services`.
- **Success:** `200 OK` (`ServiceDto`).
- **Errors:** `400`, `401`, `403`, `404`. **NO TEST EVIDENCE** for errors.
- **Evidence:** `BillerCatalogController`, `CatalogDtos.ServiceDto` (note: `CatalogApiTest` covers `PUT` service).

---

### 5.4 Payments & Refunds (`payment`)

#### `POST /api/v1/payments/inquiries`

- **Purpose:** Query upstream biller for amount due and calculate `serviceFee` and `totalAmount`.
- **Required Role:** Any authenticated role.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Query Parameters:** `agentInitiated` (`boolean`, default `false`).
- **Request Body (`InquiryRequest`):**

| Field         | Type                  | Required | Nullable | Constraints                                            |
|:--------------|:----------------------|:---------|:---------|:-------------------------------------------------------|
| `billerCode`  | `string`              | Yes      | No       | `@NotBlank`                                            |
| `serviceCode` | `string`              | Yes      | No       | `@NotBlank`                                            |
| `fields`      | `Map<String, String>` | Yes      | No       | `@NotNull`; validated against catalog `FieldDto` rules |

- **Success:** `200 OK` (`PaymentInquiryResponse`: `billerCode`, `serviceCode`, `billReference`, `customerName`,
  `billAmount`, `serviceFee`, `totalAmount`, `currency`).
- **Errors (Controller vs. OpenAPI `DISC-04`, UNRESOLVED):**
    - *Controller / `IntegrationExceptionHandler` / `PaymentExceptionHandler`:* `400` (`ProblemDetail` validation),
      `401`, `404` (biller/service not found), `422` (`InquiryNotSupportedException` e.g. `TOPUPNET`, or
      `BillerRejectedException`), `502` (`BillerCommunicationException`), `504` (`BillerTimeoutException`). **NO TEST
      EVIDENCE** for these error codes on this endpoint.
    - *OpenAPI (`@ApiResponse`):* Documents only `200`, `400`, `404` (omits `401`, `422`, `502`, `504`).
- **Example (derived from `PaymentControllerTest` & `PaymentDtos.java`):**
  ```json
  // Request
  {
    "billerCode": "ELECTROCO",
    "serviceCode": "ELECTRICITY",
    "fields": { "meterNumber": "1234567890" }
  }
  ```
- **Evidence:** `PaymentController`, `BillerContract.InquiryRequest`, `PaymentDtos.PaymentInquiryResponse`,
  `PaymentControllerTest`, `PaymentOrchestrationApiTests`.

#### `POST /api/v1/payments`

- **Purpose:** Execute an idempotent bill payment (fraud check -> wallet hold -> biller call -> capture/release/
  `UNKNOWN`).
- **Required Role:** `CUSTOMER` (for self: `payerUserId == actorId`) or `AGENT` (on behalf of an active `CUSTOMER`).
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`, `Idempotency-Key` (`string`, optional
  header; can be supplied in header or `request.idempotencyKey`).
- **Request Body (`ExecutePaymentRequest`):**

| Field                | Type                  | Required    | Nullable | Constraints                                                     |
|:---------------------|:----------------------|:------------|:---------|:----------------------------------------------------------------|
| `idempotencyKey`     | `string`              | Conditional | Yes      | Required in either `Idempotency-Key` header or body             |
| `payerUserId`        | `UUID`                | Yes         | No       | `@NotNull`                                                      |
| `billerCode`         | `string`              | Yes         | No       | `@NotBlank`                                                     |
| `serviceCategory`    | `ServiceCategory`     | Yes         | No       | `@NotNull` (`ELECTRICITY`, `WATER`, `MOBILE_TOPUP`, `INTERNET`) |
| `billAmount`         | `BigDecimal`          | Yes         | No       | `@NotNull`, `@DecimalMin("0.01")`                               |
| `customerIdentifier` | `string`              | No          | Yes      | Primary meter/phone/account identifier                          |
| `fields`             | `Map<String, String>` | No          | Yes      | Service-specific input fields validated against catalog         |
| `paymentReference`   | `string`              | No          | Yes      | Optional client reference (server-generated if blank)           |

- **Success / Outcome Statuses:**
    - `201 Created` (`PaymentView` with `status: "COMPLETED"`)
    - `200 OK` (`PaymentView` when `duplicate: true` or `status: "REFUNDED"` after confirmed biller refusal)
    - `202 Accepted` (`PaymentView` when `status: "SENT_TO_BILLER"` or `"UNKNOWN"`)
    - `422 Unprocessable Content` (`PaymentView` body with `status: "REJECTED"`, `rejectionCode`, `rejectionMessage`)
- **Errors (Controller vs. OpenAPI `DISC-05`, UNRESOLVED):**
    - *Controller / `PaymentExceptionHandler`:* Also returns `400` (`MethodArgumentNotValidException`,
      `BillerValidationException`, `IllegalArgumentException`), `401` (`Unauthorized`), `403` (`AccessDeniedException`),
      `404` (`BillerNotFoundException`), `409` (`IdempotencyKeyConflictException` on key reuse with different payload).
    - *OpenAPI (`@ApiResponse`):* Documents `201`, `200`, `202`, `403`, `409`, `422` (without `422` schema); omits
      `400`, `401`, `404`.
- **Example (derived from `PaymentControllerTest` & `PaymentDtos.java`):**
  ```json
  // Request (with Idempotency-Key header)
  {
    "payerUserId": "11111111-1111-1111-1111-111111111111",
    "billerCode": "ELECTROCO",
    "serviceCategory": "ELECTRICITY",
    "billAmount": 100.00,
    "customerIdentifier": "1234567890",
    "fields": { "meterNumber": "1234567890" }
  }
  ```
- **Evidence:** `PaymentController`, `PaymentDtos.ExecutePaymentRequest`, `PaymentDtos.PaymentView`,
  `PaymentControllerTest`, `PaymentOrchestrationApiTests`, `EndToEndPaymentFlowTests`.

#### `GET /api/v1/payments/{reference}`

- **Purpose:** Look up a payment by `paymentReference` with full state transition history and associated ledger entries.
- **Required Role:** Payer (`actorId == payerUserId`), `SUPPORT`, or `ADMIN`.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `reference` (`string`).
- **Success:** `200 OK` (`PaymentView`).
- **Errors:** `401` (omitted in OpenAPI), `403`, `404` (`ProblemDetail`).
- **Evidence:** `PaymentController`, `PaymentDtos.PaymentView`, `PaymentControllerTest`, `PaymentOrchestrationApiTests`,
  `EndToEndPaymentFlowTests`.

#### `POST /api/v1/payments/{reference}/refund-requests`

- **Purpose:** Request a post-completion refund on a `COMPLETED` payment (transitions to `REFUND_REQUESTED`; moves no
  funds).
- **Required Role:** `CUSTOMER` (must be the payer).
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `reference` (`string`).
- **Request Body (`RefundReasonRequest`):** `reason` (`string`, required, `@NotBlank`).
- **Success:** `200 OK` (`PaymentView`).
- **Errors (Controller vs. OpenAPI `DISC-06`, UNRESOLVED):** Controller can return `400` (blank `reason`) and `401`,
  plus `403`, `404`, `409`; OpenAPI omits `400` and `401`. **NO TEST EVIDENCE** for `403`/`404`/`409` on this endpoint.
- **Evidence:** `PaymentController`, `PaymentDtos.RefundReasonRequest`, `PaymentDtos.PaymentView`,
  `PaymentControllerTest`.

#### `POST /api/v1/payments/{reference}/refund-approve`

- **Purpose:** Approve a `REFUND_REQUESTED` payment, posting compensating `REFUND` and `COMMISSION_REVERSAL` entries and
  transitioning to `REFUNDED`.
- **Required Role:** `SUPPORT` only.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `reference` (`string`).
- **Request Body (`RefundReasonRequest`):** `reason` (`string`, required, `@NotBlank`).
- **Success:** `200 OK` (`PaymentView`).
- **Errors (Controller vs. OpenAPI `DISC-06`, UNRESOLVED):** Controller can return `400` and `401`, plus `403`, `404`,
  `409`; OpenAPI omits `400` and `401`. **NO TEST EVIDENCE** for `403`/`404`/`409` on this endpoint.
- **Evidence:** `PaymentController`, `PaymentDtos.RefundReasonRequest`, `PaymentDtos.PaymentView`,
  `PaymentControllerTest`.

#### `POST /api/v1/payments/{reference}/refund-reject`

- **Purpose:** Reject a `REFUND_REQUESTED` payment, returning it to `COMPLETED` without moving funds.
- **Required Role:** `SUPPORT` only.
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: application/json`.
- **Path Variables:** `reference` (`string`).
- **Request Body (`RefundReasonRequest`):** `reason` (`string`, required, `@NotBlank`).
- **Success:** `200 OK` (`PaymentView`).
- **Errors (Controller vs. OpenAPI `DISC-06`, UNRESOLVED):** Controller can return `400` and `401`, plus `403`, `404`,
  `409`; OpenAPI omits `400` and `401`.
- **Evidence:** `PaymentController`, `PaymentDtos.RefundReasonRequest`, `PaymentDtos.PaymentView`,
  `PaymentControllerTest`.

---

### 5.5 Notifications (`notifications`)

#### `GET /api/v1/notifications`

- **Purpose:** List persisted `SMS` and `PUSH` notification records for a payment reference.
- **Required Role:** Any authenticated role *(no ownership or `SUPPORT`/`ADMIN` check is enforced)*.
- **Headers:** `Authorization: Bearer <token>`.
- **Query Parameters:** `paymentReference` (`string`, required, non-blank).
- **Success:** `200 OK` (`List<NotificationView>`: `id`, `userId`, `paymentReference`, `eventType`, `channel`, `status`,
  `attemptCount`, `nextRetryAt`, `lastError`, `payload`, `createdAt`, `updatedAt`).
- **Errors:** `400` (`ProblemDetail` `errorCode: "VALIDATION_ERROR"` on blank `paymentReference`), `401` (omitted in
  OpenAPI per `DISC-07`, UNRESOLVED).
- **Evidence:** `NotificationController`, `NotificationDtos.NotificationView`, `NotificationControllerTest`,
  `NotificationKafkaIntegrationTests`.

---

### 5.6 Reconciliation (`reconciliation`)

#### `POST /api/v1/reconciliation/reports`

- **Purpose:** Upload a biller settlement CSV (`reference,amount,status,billerTransactionId`) for a `billerCode` and
  `settlementDate`, compare against LedgerLock payments, and persist a discrepancy report.
- **Required Role:** `SUPPORT`, `ADMIN` (or `SYSTEM_ACTOR_ID`).
- **Headers:** `Authorization: Bearer <token>`, `Content-Type: text/csv`.
- **Query Parameters:** `billerCode` (`string`, required), `settlementDate` (`LocalDate` `YYYY-MM-DD`, required).
- **Request Body:** Raw `text/csv` string.
- **Success:** `201 Created` (`ReconciliationReportView`).
- **Errors:** `400` (`ProblemDetail` malformed CSV/params), `401` (omitted in OpenAPI per `DISC-07`, UNRESOLVED), `403`,
  `404` (biller not found).
- **Evidence:** `ReconciliationController`, `ReconciliationDtos.ReconciliationReportView`,
  `ReconciliationControllerTest`, `ReconciliationApiTests`, `EndToEndPaymentFlowTests`.

#### `GET /api/v1/reconciliation/reports`

- **Purpose:** List persisted reconciliation reports with optional `billerCode` and `settlementDate` filters.
- **Required Role:** Any authenticated role *(no `SUPPORT`/`ADMIN` check enforced)*.
- **Headers:** `Authorization: Bearer <token>`.
- **Query Parameters:** `billerCode` (`string`, optional), `settlementDate` (`LocalDate` `YYYY-MM-DD`, optional).
- **Success:** `200 OK` (`List<ReconciliationReportView>`).
- **Errors:** `401` (omitted in OpenAPI per `DISC-07`, UNRESOLVED). **NO TEST EVIDENCE** for errors.
- **Evidence:** `ReconciliationController`, `ReconciliationDtos.ReconciliationReportView`,
  `ReconciliationControllerTest`, `ReconciliationApiTests`.

#### `GET /api/v1/reconciliation/reports/{id}`

- **Purpose:** Retrieve a single reconciliation report and its discrepancies by UUID.
- **Required Role:** Any authenticated role *(no `SUPPORT`/`ADMIN` check enforced)*.
- **Headers:** `Authorization: Bearer <token>`.
- **Path Variables:** `id` (`UUID`).
- **Success:** `200 OK` (`ReconciliationReportView`).
- **Errors:** `401` (omitted in OpenAPI per `DISC-07`, UNRESOLVED), `404` (`ProblemDetail`).
- **Evidence:** `ReconciliationController`, `ReconciliationDtos.ReconciliationReportView`,
  `ReconciliationControllerTest`.

---

### 5.7 Not for Frontend Use (System, Webhook, Direct Integration & Mock Endpoints)

The following **18 endpoints** exist in the backend but are **not** for Frontend use:

**A. System / Webhook / Direct Integration (`BillerApiController` — 7 endpoints):**

1. `POST /api/v1/callbacks/topupnet` — TopUpNet async webhook callback (`permitAll`; reachable in `prod`).
2. `POST /api/v1/inquiries` — Direct biller inquiry bypassing fee calculation (`authenticated`; reachable in `prod`).
3. `POST /api/v1/biller-payments` — Direct biller payment bypassing wallet/fraud/ledger (`authenticated`; reachable in
   `prod`).
4. `GET /api/v1/biller-payments/{reference}` — Direct biller status check (`authenticated`; reachable in `prod`).
5. `POST /api/v1/netco/batches` — Trigger NetCo CSV batch export (`authenticated`; reachable in `prod`).
6. `POST /api/v1/netco/results` — Ingest NetCo settlement CSV (`authenticated`; reachable in `prod`).
7. `GET /api/v1/netco/items` — List NetCo batch items (`authenticated`; reachable in `prod`).

**B. Dev / Test Only Mock Billers (`MockControlController`, `MockAquaCoController`, `MockElectroCoController`,
`MockTopUpNetController` — 11 endpoints, `@Hidden` in OpenAPI per `DISC-08`):**

8. `POST /mock/control/{biller}` (`MockControlController`)
9. `DELETE /mock/control` (`MockControlController`)
10. `POST /mock/aquaco/soap` (`MockAquaCoController`)
11. `POST /mock/electroco/v1/inquiry` (`MockElectroCoController`)
12. `POST /mock/electroco/v1/payment` (`MockElectroCoController`)
13. `GET /mock/electroco/v1/payment/{reference}` (`MockElectroCoController`)
14. `POST /mock/electroco/v2/inquiry` (`MockElectroCoController`)
15. `POST /mock/electroco/v2/payments` (`MockElectroCoController`)
16. `GET /mock/electroco/v2/payments/{reference}` (`MockElectroCoController`)
17. `POST /mock/topupnet/v1/topups` (`MockTopUpNetController`)
18. `GET /mock/topupnet/v1/topups/{reference}` (`MockTopUpNetController`)

- **Reachability in `prod`:** All 11 `/mock/**` controllers are gated by
  `@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")`. `MOCK_BILLERS` defaults
  to `false` in `application.yaml:77` and `docker-compose.prod.yaml:11`, so they are not registered in `prod` unless
  `MOCK_BILLERS=true` is explicitly set (in which case `/mock/**` is `permitAll` in `SecurityConfiguration.java:92`).
  **The Frontend must never call `/mock/**` endpoints.**

---

## 6. Security and Browser Access

1. **Direct Browser Calls (CORS):**
    - **No CORS configuration exists anywhere in the backend** (`SecurityConfiguration.java` has no `.cors(...)`
      configuration and `application.yaml` has no CORS keys).
    - **Browser Consequence:** A browser-based Frontend served from a different origin (for example
      `http://localhost:3000`) will fail CORS checks, and preflight `OPTIONS` requests are not permitted by Spring
      Security (`anyRequest().authenticated()` at `SecurityConfiguration.java:101-102`). Cross-origin browser clients
      require a same-origin reverse proxy unless CORS is added on the backend.
2. **Authentication & Authorization (Enforced vs. Gaps):**
    - Enforced at filter chain (`SecurityConfiguration.java:80-102`): `/api/v1/admin/accounts/*/block` and `/*/unblock`
      require `SUPPORT`; `/api/v1/admin/accounts/**` requires `SUPPORT` or `ADMIN`; `/api/v1/admin/**` requires `ADMIN`.
    - Enforced at service/controller layer via `SecurityActorProvider`: `WalletController` (`{userId}` endpoints require
      owner or `SUPPORT`/`ADMIN`), `PaymentController` (`GET /{reference}` requires payer or `SUPPORT`/`ADMIN`;
      `refund-requests` requires `CUSTOMER` payer; `refund-approve`/`refund-reject` require `SUPPORT`),
      `ReconciliationService.reconcile` (`SUPPORT`/`ADMIN`/`SYSTEM_ACTOR_ID`).
    - **Endpoints with no role or ownership filter (any valid JWT accepted):**
      `GET /api/v1/notifications?paymentReference=...`, `GET /api/v1/reconciliation/reports`,
      `GET /api/v1/reconciliation/reports/{id}`, and `BillerApiController` (`/api/v1/inquiries`, `/biller-payments`,
      `/netco/*`).
3. **Complete List of Public (`permitAll`) Endpoints (`SecurityConfiguration.java:80-93`):**
    - `POST /api/v1/auth/register`
    - `POST /api/v1/auth/login`
    - `POST /api/v1/callbacks/topupnet`
    - Any HTTP method on: `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/`, `/mock/**`
      (when `ledgerlock.mock.enabled=true`).
4. **Mock Endpoints:**
    - Disabled by default (`MOCK_BILLERS=false`) in all environments, including `prod`. Only active when
      `ledgerlock.mock.enabled=true`. The Frontend must never call `/mock/**`.
5. **Sensitive Data in Responses:**
    - `RegisterCustomerResponse` (`AuthController`) and `AccountDetails` (`AccountController`) explicitly omit
      `passwordHash`.
    - `PaymentView` (`PaymentDtos.java:85-113`) returns `idempotencyKey`, `payerUserId`, `initiatedByUserId`,
      `customerIdentifier`, `agentCommission`, `stateHistory`, and `ledgerEntries` (`walletId`, `availableAfter`,
      `heldAfter`) to the payer or `SUPPORT`/`ADMIN`.
    - `NotificationView` (`GET /api/v1/notifications`) exposes `userId` and `payload` to any authenticated user who
      knows a `paymentReference`.
    - The Frontend must avoid logging or persisting JWT `accessToken` values in plaintext logs or insecure storage.
6. **Other Observed Facts:**
    - `SessionCreationPolicy.STATELESS` and CSRF disabled (`SecurityConfiguration.java:75-77`).
    - JWT is returned in JSON (`LoginResponse.accessToken`), not set as an `HttpOnly` cookie.
    - No HTTP-layer rate limiting exists (only the payment velocity rule in `FraudCheckChain`: 5 attempts in 60s -> 10m
      block).
    - `DevActorHeaderFilter` (`@Profile("!prod")`, disabled by default via `DEV_HEADER_AUTH=false`) accepts `X-Actor-Id`
      and `X-Actor-Role` when enabled in non-prod.

### Security Observations

1. `GET /api/v1/notifications?paymentReference=...` has no ownership or `SUPPORT`/`ADMIN` check—any authenticated user
   can read `userId` and `payload` for any `paymentReference`. Is this intentional?
2. `GET /api/v1/reconciliation/reports` and `GET /api/v1/reconciliation/reports/{id}` accept any authenticated JWT
   without a `SUPPORT`/`ADMIN` role check. Is this intentional?
3. `BillerApiController` (`/api/v1/inquiries`, `/biller-payments`, `/netco/*`) accepts any authenticated JWT, allowing a
   `CUSTOMER` token to invoke direct biller payments or NetCo batch operations. Is this intentional?
4. `/mock/**` is `permitAll()` in `SecurityConfiguration`; if `MOCK_BILLERS=true` were ever enabled in production, mock
   control endpoints would be unauthenticated. Is this acceptable?

---

---

## 7. Frontend Business Rules

### Available Balance vs. Held Balance

- Every user has one `EGP` wallet (`GET /api/v1/wallets/me`) exposing `availableBalance` and `heldBalance` as
  `BigDecimal` values with scale `2` (`NUMERIC(19,2)`).
- `availableBalance` is the spendable balance; `heldBalance` is the sum reserved for in-flight payments (`FUNDS_HELD`,
  `SENT_TO_BILLER`, `UNKNOWN`).
- **Display rule:** Show `availableBalance` as spendable funds and `heldBalance` as pending/reserved funds. Total wallet
  funds equal `availableBalance + heldBalance`. Neither balance is ever updated directly without an append-only
  `LedgerEntry`.

### Wallet Operations & Ledger Entries

- **Top-Up (`POST /api/v1/wallets/top-ups`):** Appends `TOP_UP` (`availableBalance += amount`). Allowed amounts:
  `10.00`–`50,000.00` EGP (`WalletProperties`).
- **Hold (`POST /api/v1/payments`):** Appends `HOLD` for `totalAmount` (`billAmount + serviceFee`), moving funds from
  `availableBalance` to `heldBalance`.
- **Capture (Payment `COMPLETED`):** Appends `CAPTURE` (`heldBalance -= totalAmount`), `FEE_REVENUE` (on system account
  `PLATFORM_FEE_REVENUE`), and `AGENT_COMMISSION` (on agent wallet if initiated by an `AGENT` and `agentCommission > 0`;
  offset by `COMMISSION_RECOVERY` if the agent has an open shortfall receivable).
- **Release (Biller refusal -> `FAILED` -> `REFUNDED`):** Appends `RELEASE` (`heldBalance -= totalAmount`,
  `availableBalance += totalAmount`).
- **Post-Completion Refund (`POST /api/v1/payments/{reference}/refund-approve`):** Appends `REFUND` on customer wallet
  (`availableBalance += totalAmount`), `REFUND` on `PLATFORM_FEE_REVENUE`, and `COMMISSION_REVERSAL` on agent wallet
  (recording any shortfall in `agent_commission_recoveries`).

### Fees, Promotions & Agent Commissions

- **Fee Preview:** `POST /api/v1/payments/inquiries` serves as the fee-preview endpoint, returning `billAmount`,
  `serviceFee`, and `totalAmount` (`billAmount + serviceFee`).
- **Fee Rules (statically configured in `application.yaml`):**
    - `ELECTRICITY` / `WATER`: `2.50` EGP fixed.
    - `MOBILE_TOPUP`: `1.5%` (`0.015`) with `1.00` EGP minimum (`RoundingMode.HALF_UP`).
    - `INTERNET`: `2.00` EGP for `billAmount <= 100.00` EGP; `4.00` EGP above `100.00` EGP.
    - **Active Promotion:** `0.00` EGP fee and `0.00` EGP agent commission.
- **Agent Commission Visibility:** `40%` (`0.40`) of `serviceFee`, credited to the `AGENT` wallet only when the payment
  reaches `COMPLETED`. `PaymentView.agentCommission` is returned in `POST /api/v1/payments` and
  `GET /api/v1/payments/{reference}` responses (visible to the payer, `SUPPORT`, and `ADMIN`).

### Full Payment Lifecycle, `UNKNOWN` Handling & Refunds

- **Synchronous vs. Asynchronous Execution:** `ElectroCo` and `AquaCo` settle synchronously in `POST /api/v1/payments`.
  `TopUpNet` (`ASYNC_REST`) returns `202 Accepted` (`SENT_TO_BILLER`) and settles asynchronously via
  `POST /api/v1/callbacks/topupnet`. `NetCo` (`BATCH_CSV`) returns `202 Accepted` (`SENT_TO_BILLER`) and settles when
  `POST /api/v1/netco/results` is ingested.
- **`UNKNOWN` Status Rule:** If a biller times out (`> 10s`) or returns an ambiguous error, `POST /api/v1/payments`
  returns `202 Accepted` with `status: "UNKNOWN"` and funds remain **held**. **The Frontend must never treat `UNKNOWN`
  as failed or tell the user their money was refunded.** `UnknownPaymentRetryScheduler` re-queries `UNKNOWN` payments up
  to 3 times (`1m`, `5m`, `15m`). The Frontend should poll `GET /api/v1/payments/{reference}` (or check
  `GET /api/v1/notifications?paymentReference=...`) until status becomes `COMPLETED` or `REFUNDED`.
- **Post-Completion Refunds:** Only the `CUSTOMER` payer of a `COMPLETED` payment can call
  `POST /api/v1/payments/{reference}/refund-requests` (`-> REFUND_REQUESTED`, no money moves). Only `SUPPORT` can
  approve (`-> REFUNDED`) or reject (`-> COMPLETED`).

### Idempotency Keys

- **Where Sent:**
    - `POST /api/v1/wallets/top-ups`: required `idempotencyKey` field in JSON body (`@NotBlank`, max `128` chars).
    - `POST /api/v1/payments`: `Idempotency-Key` HTTP header **or** `idempotencyKey` field in JSON body (at least one
      must be non-blank, max `128` chars).
- **Duplicate Behavior:**
    - `POST /api/v1/wallets/top-ups`: replays and returns the existing `TOP_UP` `LedgerEntryResponse` (`200 OK`).
    - `POST /api/v1/payments`: if `payerUserId`, `initiatedByUserId`, `billerCode`, `serviceCategory`,
      `customerIdentifier`, and `billAmount` match the original intent, returns `200 OK` with `PaymentView`
      (`duplicate: true`). If any intent field differs, returns `409 Conflict` (`IDEMPOTENCY_CONFLICT`).
- **Safe Retry Guidance:** Generate a fresh UUID per user-initiated action and reuse that exact key on network timeouts
  or `5xx` retries. Never reuse a key after changing biller, amount, or customer identifier.

### Account Activation & Verification Restrictions

- **Inactive (`active = false`):** Login (`POST /api/v1/auth/login`) returns `401`; payments are rejected
  (`ACCOUNT_INACTIVE`); `AGENT_CASH` top-ups targeting an inactive customer return `409 Conflict`.
- **Manually Blocked (`manuallyBlocked = true`):** Payments are rejected (`ACCOUNT_MANUALLY_BLOCKED`) until `SUPPORT`
  calls `/unblock`.
- **Velocity Blocked (`velocityBlockedUntil > now`):** Exceeding `5` payment attempts in `60s` blocks the initiating
  actor for `10` minutes (`VELOCITY_LIMIT_EXCEEDED` on the triggering attempt, `ACCOUNT_TEMPORARILY_BLOCKED` on
  subsequent attempts until `velocityBlockedUntil` expires).
- **Verification Levels (`BASIC` vs. `VERIFIED`):** `BASIC` accounts have a `5,000.00` EGP daily principal limit;
  `VERIFIED` accounts have a `30,000.00` EGP daily principal limit (`DAILY_LIMIT_EXCEEDED`). Single-transaction limits
  (`5.00`–`10,000.00` EGP global, narrowed by service `minAmount`/`maxAmount`) apply to both levels.

### Frontend Validation vs. Authoritative Backend Validation

| Layer                                                  | Examples                                                                                                                                                                                                                                                                                       | Authoritative?                        |
|:-------------------------------------------------------|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:--------------------------------------|
| **Frontend Validation (UX only, optional)**            | Required field checks, email format, regex matching `FieldDto.pattern` from `GET /api/v1/billers`, `minAmount`/`maxAmount` hints                                                                                                                                                               | No — improves UX before submitting    |
| **Authoritative Backend Validation (always enforced)** | JWT signature/expiry, role & ownership checks, `@Valid` DTO constraints, `ServiceRules.validateFields`, `FraudCheckChain` (status, velocity, single & daily limits), `BigDecimal` scale `<= 2`, wallet balance sufficiency, idempotency intent matching, and payment state machine transitions | **Yes — always enforced server-side** |

---

## 8. Errors and Edge Cases

### Error Response Structures

1. **Spring Security Filter Chain (`SecurityConfiguration`):** `{"error": "Unauthorized"}` (`401`) or
   `{"error": "Forbidden"}` (`403`).
2. **Accounts & Wallets (`AccountsExceptionHandler`):** `{"error": "<message>"}` (`400`, `401`, `403`, `404`, `409`).
3. **Catalog, Integration, Payment, Notifications & Reconciliation:** RFC 7807 `ProblemDetail`
   (`application/problem+json`) with `type`, `title`, `status`, `detail`, `instance`, custom `errorCode`, and optional
   `errors` array (for validation failures).

### Status & Handler Mapping Table

| HTTP Status | Handler / Source                                                                                                   | `errorCode` / Body Format                                                 | Trigger Condition                                                                                                                                                                                     | Frontend Handling                                                           |
|:------------|:-------------------------------------------------------------------------------------------------------------------|:--------------------------------------------------------------------------|:------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|:----------------------------------------------------------------------------|
| `400`       | `AccountsExceptionHandler`                                                                                         | `{"error": "Invalid request"}` or message                                 | `@Valid` failure, bad `page`/`size`/`sort`/`type`                                                                                                                                                     | Show validation message; do not retry unchanged                             |
| `400`       | `CatalogExceptionHandler`, `PaymentExceptionHandler`, `NotificationController`, `ReconciliationExceptionHandler`   | `ProblemDetail` (`errorCode: "VALIDATION_ERROR"`, optional `errors[]`)    | `@Valid` failure, `BillerValidationException`, blank `paymentReference`, malformed CSV                                                                                                                | Highlight invalid fields (`errors`); do not retry                           |
| `401`       | `SecurityConfiguration`, `AccountsExceptionHandler`                                                                | `{"error": "Unauthorized"}` or `{"error": "Invalid email or password"}`   | Missing/expired/invalid JWT, or bad login / inactive user                                                                                                                                             | Redirect to login (token missing/expired) or show credentials error         |
| `403`       | `SecurityConfiguration`, `AccountsExceptionHandler`, `PaymentExceptionHandler`, `ReconciliationExceptionHandler`   | `{"error": "Forbidden"}` or `ProblemDetail` (`errorCode: "FORBIDDEN"`)    | Authenticated actor lacks required role or ownership                                                                                                                                                  | Show permission denied; do not retry                                        |
| `404`       | `AccountsExceptionHandler`, `CatalogExceptionHandler`, `PaymentExceptionHandler`, `ReconciliationExceptionHandler` | `{"error": "..."}` or `ProblemDetail` (`errorCode: "NOT_FOUND"`)          | Unknown user, biller, service, payment reference, or report ID                                                                                                                                        | Show not-found message; do not retry                                        |
| `409`       | `AccountsExceptionHandler`                                                                                         | `{"error": "..."}`                                                        | Duplicate email/phone, already `VERIFIED`, inactive target on top-up, insufficient funds on direct call                                                                                               | Show conflict message; do not retry                                         |
| `409`       | `PaymentExceptionHandler`                                                                                          | `ProblemDetail` (`IDEMPOTENCY_CONFLICT` or `INVALID_PAYMENT_TRANSITION`)  | Reused `idempotencyKey` with different payload, or invalid refund state transition                                                                                                                    | Generate new `idempotencyKey` (for payload change) or refresh payment state |
| `422`       | `PaymentController` (`POST /api/v1/payments`)                                                                      | `PaymentView` (`status: "REJECTED"`, `rejectionCode`, `rejectionMessage`) | `FraudRejectionCode`: `ACCOUNT_INACTIVE`, `ACCOUNT_MANUALLY_BLOCKED`, `ACCOUNT_TEMPORARILY_BLOCKED`, `VELOCITY_LIMIT_EXCEEDED`, `SINGLE_LIMIT_EXCEEDED`, `DAILY_LIMIT_EXCEEDED`, `INSUFFICIENT_FUNDS` | Show `rejectionMessage` to user; do not retry automatically                 |
| `422`       | `IntegrationExceptionHandler`                                                                                      | `ProblemDetail` (`INQUIRY_NOT_SUPPORTED` or biller error code)            | Biller does not support inquiry (e.g., `TOPUPNET`) or biller rejected inquiry                                                                                                                         | Skip inquiry for `ASYNC_REST` top-ups or show biller error                  |
| `502`       | `IntegrationExceptionHandler`                                                                                      | `ProblemDetail` (`errorCode: "BILLER_UNAVAILABLE"`)                       | Biller 5xx or transport failure during inquiry                                                                                                                                                        | Allow user to retry inquiry                                                 |
| `504`       | `IntegrationExceptionHandler`                                                                                      | `ProblemDetail` (`errorCode: "BILLER_TIMEOUT"`)                           | Biller inquiry exceeded `10s` timeout                                                                                                                                                                 | Allow user to retry inquiry                                                 |

**Sample Error Bodies (derived from `SecurityConfiguration`, `AccountsExceptionHandler`, and
`PaymentExceptionHandler`):**

```json
// 401 Unauthorized (SecurityConfiguration.java:72)
{
  "error": "Unauthorized"
}

// 409 Conflict (PaymentExceptionHandler.java:21-24)
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Idempotency key already used for a different payment request",
  "instance": "/api/v1/payments",
  "errorCode": "IDEMPOTENCY_CONFLICT"
}
```

---

## 9. Integration Examples

All examples below are derived from existing DTOs and integration/controller tests.

### 9.1 Customer Registration

*Evidence: `AuthController`, `AuthControllerTest`.*

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "fullName": "Nour Hassan",
    "email": "nour@example.com",
    "phoneNumber": "+201012345678",
    "password": "StrongPassword123!"
  }'
```

### 9.2 Authentication (Login)

*Evidence: `AuthController`, `JwtAuthenticationIntegrationTests`.*

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "nour@example.com",
    "password": "StrongPassword123!"
  }'
```

### 9.3 Wallet Balance & Ledger History

*Evidence: `WalletController`, `WalletControllerTest`.*

```bash
curl -H "Authorization: Bearer <accessToken>" \
  http://localhost:8080/api/v1/wallets/me

curl -H "Authorization: Bearer <accessToken>" \
  "http://localhost:8080/api/v1/wallets/me/transactions?page=0&size=20&sort=asc"
```

### 9.4 Wallet Top-Up

*Evidence: `WalletController`, `WalletTopUpControllerTest`.*

```bash
curl -X POST http://localhost:8080/api/v1/wallets/top-ups \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{
    "amount": 250.00,
    "method": "CARD_SIMULATED",
    "idempotencyKey": "topup-20261218-001"
  }'
```

### 9.5 Biller Catalog & Dynamic Input Fields

*Evidence: `BillerCatalogController`, `CatalogDtos`, `CatalogApiTest`.*

```bash
curl -H "Authorization: Bearer <accessToken>" \
  http://localhost:8080/api/v1/billers
```

### 9.6 Bill Inquiry

*Evidence: `PaymentController`, `BillerContract.InquiryRequest`, `PaymentControllerTest`.*

```bash
curl -X POST "http://localhost:8080/api/v1/payments/inquiries?agentInitiated=false" \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{
    "billerCode": "ELECTROCO",
    "serviceCode": "ELECTRICITY",
    "fields": { "meterNumber": "1234567890" }
  }'
```

### 9.7 Bill Payment & Status Tracking (including `TopUpNet` Async)

*Evidence: `PaymentController`, `PaymentDtos`, `PaymentControllerTest`, `EndToEndPaymentFlowTests`.*

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: idem-20261218-001" \
  -d '{
    "payerUserId": "11111111-1111-1111-1111-111111111111",
    "billerCode": "ELECTROCO",
    "serviceCategory": "ELECTRICITY",
    "billAmount": 100.00,
    "customerIdentifier": "1234567890",
    "fields": { "meterNumber": "1234567890" }
  }'
```

- **Tracking (`202 Accepted` for `SENT_TO_BILLER` / `UNKNOWN`, including `TopUpNet`):** Poll
  `GET /api/v1/payments/{reference}` until `status` transitions to `COMPLETED` or `REFUNDED`:
  ```bash
  curl -H "Authorization: Bearer <accessToken>" \
    http://localhost:8080/api/v1/payments/LL-20261218-0001
  ```

### 9.8 Post-Completion Refund Request

*Evidence: `PaymentController`, `PaymentDtos.RefundReasonRequest`, `PaymentControllerTest`.*

```bash
curl -X POST http://localhost:8080/api/v1/payments/LL-20261218-0001/refund-requests \
  -H "Authorization: Bearer <customerAccessToken>" \
  -H "Content-Type: application/json" \
  -d '{ "reason": "Duplicate utility bill charge" }'
```

### 9.9 Account & Verification Operations

*Evidence: `AccountController`, `AdminAccountsController`, `AccountEndpointsControllerTest`.*

```bash
# Authenticated user profile
curl -H "Authorization: Bearer <accessToken>" \
  http://localhost:8080/api/v1/accounts/me

# Support/Admin verification upgrade
curl -X POST http://localhost:8080/api/v1/admin/accounts/<userId>/verification-upgrade \
  -H "Authorization: Bearer <supportOrAdminToken>" \
  -H "Content-Type: application/json" \
  -d '{ "reason": "National ID verified" }'
```

### 9.10 Notifications Retrieval

*Evidence: `NotificationController`, `NotificationControllerTest`, `NotificationKafkaIntegrationTests`.*

```bash
curl -H "Authorization: Bearer <accessToken>" \
  "http://localhost:8080/api/v1/notifications?paymentReference=LL-20261218-0001"
```

### 9.11 Unavailable Flows (NOT AVAILABLE)

- **Token Refresh / Logout / Password Reset / Email Verification:** **NOT AVAILABLE** (not implemented in
  `AuthController` or `SecurityConfiguration`).

*Implemented since initial draft:*

- **CORS:** `CORS_ALLOWED_ORIGINS` (`SecurityConfiguration` / `CorsProperties`).
- **Staff Provisioning & Directory Search:** `POST /api/v1/admin/accounts` (`ADMIN`), `GET /api/v1/admin/accounts`,
  `GET /api/v1/admin/accounts/{userId}` (`SUPPORT`/`ADMIN`), and `GET /api/v1/accounts/customers` (`AGENT`/`SUPPORT`/
  `ADMIN`).
- **Payment Search:** `GET /api/v1/payments` (paginated multi-field search).
- **Runtime Config (`FR-24`):** `GET/PUT /api/v1/admin/config/fees`, `GET/POST/DELETE /api/v1/admin/config/promotions`,
  `GET/PUT /api/v1/admin/config/fraud-limits` (`ADMIN`).
- **Admin Daily Totals (`FR-28`):** `GET /api/v1/admin/dashboard/daily-totals` (`ADMIN`).

---

## 10. Known Gaps and Integration Risks

### Known Gaps Table

| Feature or Endpoint                                  | Current Status                 | What Frontend Can Integrate Today                                                                        | What Is Missing or Needs a Backend Decision                     |
|:-----------------------------------------------------|:-------------------------------|:---------------------------------------------------------------------------------------------------------|:----------------------------------------------------------------|
| Browser CORS                                         | Implemented                    | Externalized `CORS_ALLOWED_ORIGINS` (`http://localhost:4200` default)                                    | Set `CORS_ALLOWED_ORIGINS` in production `.env`                 |
| Token refresh / logout / password reset              | Not implemented                | Login (`POST /api/v1/auth/login`) and re-login on `401` (`1h` TTL)                                       | Refresh, revocation, and password reset flows                   |
| Non-customer user provisioning / user listing        | Implemented                    | `POST /api/v1/admin/accounts` (`ADMIN`), `GET /api/v1/admin/accounts*`, `GET /api/v1/accounts/customers` | None                                                            |
| `GET /api/v1/notifications` access control           | Partial (no ownership check)   | Query by `paymentReference`                                                                              | Role/ownership check so users cannot read others' notifications |
| `GET /api/v1/reconciliation/reports*` access control | Partial (no role check on GET) | `POST` (`SUPPORT`/`ADMIN`) and `GET` reports                                                             | `SUPPORT`/`ADMIN` role check on `GET` endpoints                 |
| OpenAPI spec parity                                  | Implemented                    | Global `bearerAuth`, tags, and `@Operation`/`@ApiResponse` annotations across controllers                | None                                                            |
| `FR-24` Runtime config updates                       | Implemented                    | `GET/PUT` fees & fraud limits, `GET/POST/DELETE` promotions (`ADMIN`)                                    | None                                                            |
| `FR-28` Admin daily totals dashboard                 | Implemented                    | `GET /api/v1/admin/dashboard/daily-totals` (`ADMIN`)                                                     | None                                                            |

### Contract Consistency Table (All 52 Endpoints)

| Endpoint                                                    | In Controller?            | In OpenAPI?                   | Test Evidence?          | Notes                                                       |
|:------------------------------------------------------------|:--------------------------|:------------------------------|:------------------------|:------------------------------------------------------------|
| `POST /api/v1/auth/register`                                | Yes                       | Partial (`DISC-03`)           | Yes                     | Missing `@Operation`/`@ApiResponse` and `400`/`409` schemas |
| `POST /api/v1/auth/login`                                   | Yes                       | Partial (`DISC-03`)           | Yes                     | Missing `@Operation`/`@ApiResponse` and `400`/`401` schemas |
| `GET /api/v1/accounts/me`                                   | Yes                       | Partial (`DISC-01`,`02`,`03`) | Partial (no 401/404)    | Missing OpenAPI annotations                                 |
| `POST /api/v1/admin/accounts/{userId}/verification-upgrade` | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations & role docs                     |
| `POST /api/v1/admin/accounts/{userId}/activate`             | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations & role docs                     |
| `POST /api/v1/admin/accounts/{userId}/deactivate`           | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations & role docs                     |
| `POST /api/v1/admin/accounts/{userId}/block`                | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations & role docs                     |
| `POST /api/v1/admin/accounts/{userId}/unblock`              | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations & role docs                     |
| `GET /api/v1/wallets/me`                                    | Yes                       | Partial (`DISC-01`,`02`,`03`) | Partial (no 401/404)    | Missing OpenAPI annotations                                 |
| `GET /api/v1/wallets/me/transactions`                       | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations                                 |
| `GET /api/v1/wallets/{userId}`                              | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations                                 |
| `GET /api/v1/wallets/{userId}/transactions`                 | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations                                 |
| `POST /api/v1/wallets/top-ups`                              | Yes                       | Partial (`DISC-01`,`02`,`03`) | Yes                     | Missing OpenAPI annotations                                 |
| `GET /api/v1/billers`                                       | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | OpenAPI omits `401` and `bearerAuth`                        |
| `GET /api/v1/billers/{code}`                                | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | OpenAPI omits `401`                                         |
| `GET /api/v1/billers/{code}/services`                       | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no 404)        | OpenAPI omits `401`                                         |
| `GET /api/v1/admin/billers`                                 | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no 200 body)   | OpenAPI omits `401`, `403`                                  |
| `GET /api/v1/admin/billers/{code}`                          | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no 403/404)    | OpenAPI omits `401`, `403`                                  |
| `POST /api/v1/admin/billers`                                | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | OpenAPI omits `401`, `403`                                  |
| `PUT /api/v1/admin/billers/{code}`                          | Yes                       | Partial (`DISC-01`,`07`)      | **No**                  | **NO TEST EVIDENCE**                                        |
| `POST /api/v1/admin/billers/{code}/enable`                  | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no errors)     | OpenAPI omits `401`, `403`                                  |
| `POST /api/v1/admin/billers/{code}/disable`                 | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no errors)     | OpenAPI omits `401`, `403`                                  |
| `POST /api/v1/admin/billers/{code}/services`                | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | OpenAPI omits `401`, `403`                                  |
| `PUT /api/v1/admin/billers/{code}/services/{serviceCode}`   | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no errors)     | OpenAPI omits `401`, `403`                                  |
| `POST /api/v1/payments/inquiries`                           | Yes                       | Partial (`DISC-04`)           | Partial (no errors)     | OpenAPI omits `401`, `422`, `502`, `504`                    |
| `POST /api/v1/payments`                                     | Yes                       | Partial (`DISC-05`)           | Yes                     | OpenAPI omits `400`, `401`, `404`, `422` schema             |
| `GET /api/v1/payments/{reference}`                          | Yes                       | Partial (`DISC-01`)           | Yes                     | OpenAPI omits `401`                                         |
| `POST /api/v1/payments/{reference}/refund-requests`         | Yes                       | Partial (`DISC-06`)           | Partial (no errors)     | OpenAPI omits `400`, `401`                                  |
| `POST /api/v1/payments/{reference}/refund-approve`          | Yes                       | Partial (`DISC-06`)           | Partial (no errors)     | OpenAPI omits `400`, `401`                                  |
| `POST /api/v1/payments/{reference}/refund-reject`           | Yes                       | Partial (`DISC-06`)           | Yes                     | OpenAPI omits `400`, `401`                                  |
| `GET /api/v1/notifications`                                 | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | No ownership/role filter; OpenAPI omits `401`               |
| `POST /api/v1/reconciliation/reports`                       | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | OpenAPI omits `401`                                         |
| `GET /api/v1/reconciliation/reports`                        | Yes                       | Partial (`DISC-01`,`07`)      | Partial (no errors)     | No role filter; OpenAPI omits `401`                         |
| `GET /api/v1/reconciliation/reports/{id}`                   | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | No role filter; OpenAPI omits `401`                         |
| `POST /api/v1/callbacks/topupnet`                           | Yes                       | Yes                           | Partial (via mock E2E)  | Not for Frontend; `permitAll` webhook                       |
| `POST /api/v1/inquiries`                                    | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | Not for Frontend; direct biller inquiry                     |
| `POST /api/v1/biller-payments`                              | Yes                       | Partial (`DISC-01`,`07`)      | **No**                  | Not for Frontend; **NO TEST EVIDENCE**                      |
| `GET /api/v1/biller-payments/{reference}`                   | Yes                       | Partial (`DISC-01`,`07`)      | **No**                  | Not for Frontend; **NO TEST EVIDENCE**                      |
| `POST /api/v1/netco/batches`                                | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | Not for Frontend; NetCo batch export                        |
| `POST /api/v1/netco/results`                                | Yes                       | Partial (`DISC-01`,`07`)      | Yes                     | Not for Frontend; NetCo CSV ingestion                       |
| `GET /api/v1/netco/items`                                   | Yes                       | Partial (`DISC-01`,`07`)      | **No**                  | Not for Frontend; **NO TEST EVIDENCE**                      |
| `/mock/**` (11 endpoints across 4 controllers)              | Yes (`MOCK_BILLERS=true`) | No (`@Hidden`, `DISC-08`)     | Yes (integration tests) | Dev/test only; disabled by default (`false`)                |

---

## Open Questions for Backend

1. **Missing Role/Ownership Checks:** Should `GET /api/v1/notifications`, `GET /api/v1/reconciliation/reports*`, and
   `BillerApiController` be further restricted by role or ownership?
2. **Auth Enhancements:** Are token refresh, logout/revocation, or password reset flows planned for a post-`1.0.0`
   release?

*(Resolved since initial integration draft: CORS via `CORS_ALLOWED_ORIGINS`, OpenAPI `bearerAuth`/annotations,
`POST /api/v1/admin/accounts` staff provisioning, `FR-24` runtime config, and `FR-28` admin daily totals dashboard.)*

---

## Related Documentation

- **Swagger UI (Local):** `http://localhost:8080/swagger-ui/index.html` (`/` redirects to `/swagger-ui/index.html`)
- **OpenAPI 3 JSON:** `/v3/api-docs`
- [Software Requirements Specification (`docs/requirements.md`)](./requirements.md)
- [Phase 1 Design Pack (`docs/design/README.md`)](./design/README.md)
