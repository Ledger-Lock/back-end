# Documentation Audit Coverage Ledger

- **Branch:** docs/full-documentation-audit (base commit 32dc885 from eat/wallet-balance)
- **Total tracked files:** 288 (READ: 288, UNREAD: 0)
- **Markdown files discovered:** 20 (all in git ls-files, all READ)

## 1. Complete File Inventory (288 files)

| Path | Module / Category | Status | Contribution to Docs | Docs Referencing It |
|:-----|:------------------|:-------|:---------------------|:--------------------|
| `.agents/rules/rules.md` | rules | READ | Workspace AI agent rules | AGENTS.md |
| `.dockerignore` | root | READ | Repository configuration / build / ops | README.md |
| `.env.example` | root | READ | Repository configuration / build / ops | README.md |
| `.gitattributes` | root | READ | Repository configuration / build / ops | README.md |
| `.github/workflows/ci.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/deploy.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/docker-verify.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/lint-and-format.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/perf-test.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/sonar.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.github/workflows/test.yml` | ci-cd | READ | GitHub Actions workflow | README.md, docs/performance-results.md |
| `.gitignore` | root | READ | Repository configuration / build / ops | README.md |
| `.mvn/wrapper/maven-wrapper.properties` | build | READ | Maven wrapper properties | README.md |
| `AGENTS.md` | root | READ | Repository configuration / build / ops | README.md |
| `docker-compose.override.yaml` | root | READ | Repository configuration / build / ops | README.md |
| `docker-compose.prod.yaml` | root | READ | Repository configuration / build / ops | README.md |
| `docker-compose.yaml` | root | READ | Repository configuration / build / ops | README.md |
| `Dockerfile` | root | READ | Repository configuration / build / ops | README.md |
| `docs/adr/ADR-001-modular-monolith-architecture.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/adr/ADR-002-append-only-ledger-and-pessimistic-locking.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/adr/ADR-003-self-contained-stateless-jwt-security.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/adr/ADR-004-multi-protocol-biller-adapter-isolation.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/adr/ADR-005-kafka-event-driven-notifications-and-reconciliation.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/adr/README.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/01-use-case-diagram.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/02-domain-class-diagram.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/03-sequence-diagrams.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/04-state-machine.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/05-er-diagram.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/06-financial-ledger.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/design/README.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/performance-results.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/prompt-log.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/requirements.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `docs/testing-wallet.md` | docs | READ | Project documentation / ADR / design diagram | README.md |
| `mvnw` | root | READ | Repository configuration / build / ops | README.md |
| `mvnw.cmd` | root | READ | Repository configuration / build / ops | README.md |
| `perf/payment-load-test.js` | perf | READ | k6 load test / SQL seed / invariant check | docs/performance-results.md |
| `perf/seed-load-test-users.sql` | perf | READ | k6 load test / SQL seed / invariant check | docs/performance-results.md |
| `perf/verify-ledger-invariants.sql` | perf | READ | k6 load test / SQL seed / invariant check | docs/performance-results.md |
| `pom.xml` | root | READ | Repository configuration / build / ops | README.md |
| `README.md` | root | READ | Repository configuration / build / ops | README.md |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountController.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountDetails.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountProfile.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountRole.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountsConfiguration.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountsExceptionHandler.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountsService.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AccountsServiceImpl.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AdminAccountsController.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/AuthController.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/CommissionRecoveryEntity.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/CommissionRecoveryRepository.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/domain/InsufficientFundsException.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/domain/LedgerEntry.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/domain/LedgerEntryType.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/domain/VerificationLevel.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/domain/Wallet.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/DuplicateAccountException.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/InvalidCredentialsException.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/LedgerEntryEntity.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/LedgerEntryRepository.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/TopUpMethod.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/UserAccountEntity.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/UserAccountRepository.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/WalletController.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/WalletEntity.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/WalletProperties.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/WalletRepository.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/accounts/WalletSnapshot.java` | accounts | READ | accounts production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/audit/AuditLogEntity.java` | audit | READ | audit production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/audit/AuditLogRepository.java` | audit | READ | audit production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/audit/AuditService.java` | audit | READ | audit production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/audit/AuditServiceImpl.java` | audit | READ | audit production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerCatalogController.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerCatalogService.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerEntity.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerInputFieldEntity.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerNotFoundException.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerProtocol.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerRepository.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerRulesLoader.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerServiceEntity.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/BillerValidationException.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/CatalogDtos.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/catalog/CatalogExceptionHandler.java` | catalog | READ | catalog production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/config/OpenApiConfig.java` | config | READ | config production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/config/OpenApiProperties.java` | config | READ | config production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/config/SchedulingConfiguration.java` | config | READ | config production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/ConfiguredPromotionService.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FeeBreakdown.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FeeCalculator.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FeeConfiguration.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FeeProperties.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FeeStrategy.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/FixedFeeStrategy.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/PercentageWithMinimumFeeStrategy.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/Promotion.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/PromotionService.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/ServiceCategory.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fees/TieredInternetFeeStrategy.java` | fees | READ | fees production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/AccountStatusRule.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/DailyPaymentLimitRule.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudCheckChain.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudConfiguration.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudProperties.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudRejection.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudRejectionCode.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/FraudRule.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/PaymentRiskContext.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/ServiceAmountBounds.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/SingleTransactionLimitRule.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/fraud/VelocityAbuseRule.java` | fraud | READ | fraud production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/aquaco/AquaCoAdapter.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/aquaco/AquaCoErrors.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/aquaco/SoapXml.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerAdapter.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerAdapterFactory.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerApiController.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerCommunicationException.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerContract.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerIntegrationService.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerPaymentResultEvent.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerRejectedException.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillersProperties.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/BillerTimeoutException.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoAdapter.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoProtocol.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoV1Protocol.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoV2Protocol.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/electroco/HmacSigner.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/http/BillerHttp.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/http/BillerHttpClientFactory.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/http/BillerMoney.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/InquiryNotSupportedException.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/IntegrationConfiguration.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/IntegrationExceptionHandler.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/mock/MockAquaCoController.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/mock/MockBillerControl.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/mock/MockControlController.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/mock/MockElectroCoController.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/mock/MockTopUpNetController.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/Csv.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/NetCoAdapter.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/NetCoBatchItemEntity.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/NetCoBatchItemRepository.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/NetCoBatchService.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/netco/NetCoItemStatus.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/topupnet/BillerCallbackEntity.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/topupnet/BillerCallbackRepository.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/topupnet/TopUpNetAdapter.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/topupnet/TopUpNetCallback.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/integration/topupnet/TopUpNetCallbackService.java` | integration | READ | integration production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/LedgerLockApplication.java` | root-java | READ | Spring Boot entry point | README.md |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationChannel.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationConfiguration.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationController.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationDispatcher.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationDtos.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationEntity.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationProperties.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationRepository.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationRetryScheduler.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationService.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationStatus.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/PaymentNotificationConsumer.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/SimulatedPushDispatcher.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/notifications/SimulatedSmsDispatcher.java` | notifications | READ | notifications production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/BillerPaymentResultListener.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/IdempotencyKeyConflictException.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/InvalidPaymentTransitionException.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/Payment.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/PaymentAmounts.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/PaymentRetryState.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/PaymentStateTransition.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/domain/PaymentStatus.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentAccountingDay.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentCompletedEvent.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentConfiguration.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentController.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentDtos.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentEntity.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentEventMessage.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentExceptionHandler.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentExecutionResult.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentExecutionService.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentFailedEvent.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentIntentEntity.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentIntentRepository.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentKafkaConfiguration.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentKafkaEventPublisher.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentKafkaProperties.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentLifecycleProperties.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentLifecycleService.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentOrchestrationService.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentQueryService.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentQueryServiceImpl.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRefundedEvent.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRefundRejectedEvent.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRefundRequestedEvent.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRepository.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRequest.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentRiskDataRepository.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/PaymentStateHistoryEntity.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/payment/UnknownPaymentRetryScheduler.java` | payment | READ | payment production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/DiscrepancyType.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationController.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationDtos.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationExceptionHandler.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationReportEntity.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationReportRepository.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationService.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/reconciliation/SettlementCsvParser.java` | reconciliation | READ | reconciliation production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/security/DevActorHeaderFilter.java` | security | READ | security production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/security/JwtProperties.java` | security | READ | security production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/security/JwtTokenService.java` | security | READ | security production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/security/SecurityActorProvider.java` | security | READ | security production code | README.md, docs/design/*, docs/adr/* |
| `src/main/java/tech/eyadsharkawy/ledgerlock/security/SecurityConfiguration.java` | security | READ | security production code | README.md, docs/design/*, docs/adr/* |
| `src/main/resources/application.yaml` | config-yaml | READ | Spring Boot configuration properties | README.md, AGENTS.md |
| `src/main/resources/application-prod.yaml` | config-yaml | READ | Spring Boot configuration properties | README.md, AGENTS.md |
| `src/main/resources/db/migration/V1__create_payment_lifecycle_tables.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V10__add_unique_topup_reference_index.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V2__create_biller_catalog_and_integration_tables.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V3__seed_billers.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V4__create_accounts_ledger_and_audit.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V5__add_refund_requested_payment_state.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V6__constrain_ledger_entry_account_types.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V7__create_notifications_and_reconciliation_tables.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V8__add_ledger_payment_reference_index.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/main/resources/db/migration/V9__add_user_profile_fields.sql` | migration | READ | Flyway PostgreSQL DDL / seed migration | docs/design/05-er-diagram.md, docs/design/06-financial-ledger.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/AccountEndpointsControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/AccountLedgerPersistenceTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/accounts/AuthControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/accounts/domain/WalletTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/catalog/CatalogApiTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/config/OpenApiConfigTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/EndToEndPaymentFlowTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/fees/FeeCalculatorTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/fees/FeeConfigurationTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/fraud/FraudCheckChainTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/AbstractMockServerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/AbstractV1MockServerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/AquaCoTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/BillerAdapterFactoryTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/electroco/ElectroCoV2ProtocolTestAccess.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/ElectroCoContractTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/ElectroCoV1Test.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/ElectroCoV2Test.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/EventCollector.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/NetCoBatchTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/TopUpNetCallbackServiceTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/integration/TopUpNetTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/JwtAuthenticationIntegrationTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/LedgerInvariantVerifier.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/LedgerLockApplicationTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/ModularArchitectureTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/NotificationKafkaIntegrationTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/notifications/NotificationServiceTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/notifications/PaymentNotificationConsumerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/OpenApiDocumentationTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/BillerPaymentResultListenerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/domain/PaymentTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentAccountingDayTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentEntityAndConfigTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentKafkaEventPublisherTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentOrchestrationServiceTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/PaymentQueryServiceTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/payment/UnknownPaymentRetrySchedulerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/PaymentEventRecorder.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/PaymentFinancialLifecycleTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/PaymentLifecyclePersistenceTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/PaymentOrchestrationApiTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/reconciliation/ReconciliationServiceTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/reconciliation/SettlementCsvParserTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/ReconciliationApiTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/security/DevActorHeaderFilterTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/security/SecurityActorProviderTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/security/SecurityConfigurationTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/TestAuth.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/TestcontainersConfiguration.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/TestLedgerLockApplication.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/WalletConcurrencyTests.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/WalletControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |
| `src/test/java/tech/eyadsharkawy/ledgerlock/WalletTopUpControllerTest.java` | test | READ | Unit / integration / architecture / OpenAPI test | docs/testing-wallet.md, docs/prompt-log.md |

## 2. Module Summaries

### `accounts` (`tech.eyadsharkawy.ledgerlock.accounts`)
- **Responsibility:** User registration/authentication, account profile/status management, EGP wallets, append-only immutable ledger entries, and agent commission recovery receivables.
- **Public API:** `AccountsService` (`registerAccount`, `registerCustomer`, `authenticate`, `getAccount`, `getAccountDetails`, `lockAccount`, `getWallet`, `getLedgerHistory`, `creditTopUp`, `topUp`, `creditRefund`, `placeHold`, `tryPlaceHold`, `releaseHold`, `captureHold`, `recordFeeRevenue`, `reverseFeeRevenue`, `creditAgentCommission`, `reverseAgentCommission`, `setManualBlock`, `blockForVelocity`, `activateAccount`, `deactivateAccount`, `upgradeVerification`, `getEntriesForPaymentReference`), `AccountProfile`, `AccountDetails`, `WalletSnapshot`, `AccountRole`, `TopUpMethod`, `DuplicateAccountException`, `InvalidCredentialsException`; `domain`: `Wallet`, `LedgerEntry`, `LedgerEntryType`, `VerificationLevel`, `InsufficientFundsException`.
- **Controllers / Endpoints:** `AuthController` (`/api/v1/auth/register`, `/api/v1/auth/login`), `AccountController` (`/api/v1/accounts/me`), `AdminAccountsController` (`/api/v1/admin/accounts/{userId}/verification-upgrade`, `/activate`, `/deactivate`, `/block`, `/unblock`), `WalletController` (`/api/v1/wallets/me`, `/api/v1/wallets/me/transactions`, `/api/v1/wallets/{userId}`, `/api/v1/wallets/{userId}/transactions`, `/api/v1/wallets/top-ups`).
- **Events / Schedulers:** None.
- **Config Keys:** `ledgerlock.wallet.default-page-size` (20), `ledgerlock.wallet.max-page-size` (100), `ledgerlock.wallet.min-top-up-amount` (10.00), `ledgerlock.wallet.max-top-up-amount` (50000.00).
- **Enums:** `AccountRole` (`CUSTOMER`, `AGENT`, `SUPPORT`, `ADMIN`), `TopUpMethod` (`CARD_SIMULATED`, `AGENT_CASH`), `VerificationLevel` (`BASIC`, `VERIFIED`), `LedgerEntryType` (`TOP_UP`, `HOLD`, `RELEASE`, `CAPTURE`, `FEE_REVENUE`, `AGENT_COMMISSION`, `COMMISSION_REVERSAL`, `COMMISSION_RECOVERY`, `REFUND`).
- **Entities / Tables:** `UserAccountEntity` (`users`), `WalletEntity` (`wallets`), `LedgerEntryEntity` (`ledger_entries`), `CommissionRecoveryEntity` (`agent_commission_recoveries`).
- **Exceptions at API Layer:** `AccountsExceptionHandler` maps `MethodArgumentNotValidException` -> 400, `IllegalArgumentException` -> 400, `MethodArgumentTypeMismatchException` -> 400, `InvalidCredentialsException` -> 401, `AccessDeniedException` -> 403, `NoSuchElementException` -> 404, `DuplicateAccountException` -> 409, `InsufficientFundsException` -> 409, `IllegalStateException` -> 409, `DataIntegrityViolationException` (`uq_users_email`, `uq_users_phone_number`, `uq_ledger_payment_movement`, `uq_ledger_topup_reference`) -> 409. Response body is `{"error": "..."}`.

### `security` (`tech.eyadsharkawy.ledgerlock.security`)
- **Responsibility:** Stateless HS256 JWT issuance/decoding, BCrypt password encoding, Spring Security filter chain RBAC, actor context resolution, system actor execution, and opt-in non-prod header auth.
- **Public API:** `JwtTokenService`, `JwtProperties`, `SecurityActorProvider` (`SYSTEM_ACTOR_ID = 00000000-0000-0000-0000-000000000001`), `DevActorHeaderFilter` (`@Profile("!prod")`).
- **Config Keys:** `ledgerlock.security.jwt.secret`, `ledgerlock.security.jwt.ttl` (`1h`), `ledgerlock.security.dev-header-auth-enabled` (`false`).

### `audit` (`tech.eyadsharkawy.ledgerlock.audit`)
- **Responsibility:** Immutable compliance audit trail (`audit_logs`) using `Propagation.MANDATORY`.
- **Public API:** `AuditService.log(action, entityType, entityId, reason)`.
- **Entities / Tables:** `AuditLogEntity` (`audit_logs`).

### `config` (`tech.eyadsharkawy.ledgerlock.config`)
- **Responsibility:** OpenAPI / Swagger UI metadata, `bearerAuth` scheme, `/` -> `/swagger-ui/index.html` 302 redirect, and conditional `@EnableScheduling`.
- **Config Keys:** `ledgerlock.openapi.*`, `ledgerlock.scheduling.enabled` (`true`).

### `catalog` (`tech.eyadsharkawy.ledgerlock.catalog`)
- **Responsibility:** Biller/service/input-field catalog CRUD, active browsing, and detached `ServiceRules` caching.
- **Public API:** `BillerCatalogService`, `CatalogDtos`, `BillerProtocol`, `BillerNotFoundException`, `BillerValidationException`.
- **Controllers / Endpoints:** `BillerCatalogController` (`GET /api/v1/billers`, `GET /api/v1/billers/{code}`, `GET /api/v1/billers/{code}/services`, `GET /api/v1/admin/billers`, `GET /api/v1/admin/billers/{code}`, `POST /api/v1/admin/billers`, `PUT /api/v1/admin/billers/{code}`, `POST /api/v1/admin/billers/{code}/enable`, `POST /api/v1/admin/billers/{code}/disable`, `POST /api/v1/admin/billers/{code}/services`, `PUT /api/v1/admin/billers/{code}/services/{serviceCode}`).
- **Enums:** `BillerProtocol` (`REST_JSON`, `SOAP_XML`, `ASYNC_REST`, `BATCH_CSV`).
- **Entities / Tables:** `BillerEntity` (`billers`), `BillerServiceEntity` (`biller_services`), `BillerInputFieldEntity` (`biller_input_fields`).
- **Exceptions at API Layer:** `CatalogExceptionHandler` (global `@RestControllerAdvice` without `assignableTypes`) maps `BillerNotFoundException` -> 404, `BillerValidationException` -> 400 (`errors`), `MethodArgumentNotValidException` -> 400 (`errors`) as `ProblemDetail` (`errorCode`).

### `fees` (`tech.eyadsharkawy.ledgerlock.fees`)
- **Responsibility:** Strategy-based fee calculation (`FIXED`, `PERCENTAGE_WITH_MIN`, `TIERED`), promotional fee waivers, and retail agent commission (40%).
- **Public API:** `FeeCalculator`, `FeeBreakdown`, `ServiceCategory`.
- **Config Keys:** `ledgerlock.fees.*` (`fixed-fee`, `agent-commission-rate`, `mobile.*`, `internet.*`, `promotions`).
- **Enums:** `ServiceCategory` (`ELECTRICITY`, `WATER`, `MOBILE_TOPUP`, `INTERNET`).

### `fraud` (`tech.eyadsharkawy.ledgerlock.fraud`)
- **Responsibility:** Ordered Chain of Responsibility pre-hold risk evaluation (`AccountStatusRule` -> `VelocityAbuseRule` -> `SingleTransactionLimitRule` -> `DailyPaymentLimitRule`).
- **Public API:** `FraudCheckChain`, `FraudRule`, `FraudProperties`, `FraudRejection`, `FraudRejectionCode`, `PaymentRiskContext`, `ServiceAmountBounds`.
- **Config Keys:** `ledgerlock.fraud.*`.
- **Enums:** `FraudRejectionCode` (`ACCOUNT_INACTIVE`, `ACCOUNT_MANUALLY_BLOCKED`, `ACCOUNT_TEMPORARILY_BLOCKED`, `VELOCITY_LIMIT_EXCEEDED`, `SINGLE_LIMIT_EXCEEDED`, `DAILY_LIMIT_EXCEEDED`, `INSUFFICIENT_FUNDS`).

### `integration` (`tech.eyadsharkawy.ledgerlock.integration`)
- **Responsibility:** Multi-protocol biller adapters (`ElectroCo` REST v1/v2+HMAC, `AquaCo` SOAP XML, `TopUpNet` async REST + callback deduplication, `NetCo` CSV batching) and conditional built-in mock billers (`/mock/**`).
- **Public API:** `BillerIntegrationService`, `BillerContract`, `BillerAdapter`, `BillerAdapterFactory`, `BillersProperties`, `BillerPaymentResultEvent`, `BillerCommunicationException`, `BillerRejectedException`, `BillerTimeoutException`, `InquiryNotSupportedException`, `TopUpNetCallback`, `TopUpNetCallbackService`, `NetCoBatchService`, `NetCoItemStatus`, `MockBillerControl`.
- **Controllers / Endpoints:** `BillerApiController` (`POST /api/v1/inquiries`, `POST /api/v1/biller-payments`, `GET /api/v1/biller-payments/{reference}`, `POST /api/v1/callbacks/topupnet`, `POST /api/v1/netco/batches`, `POST /api/v1/netco/results`, `GET /api/v1/netco/items`); `MockAquaCoController`, `MockElectroCoController`, `MockTopUpNetController`, `MockControlController` (all `@ConditionalOnProperty("ledgerlock.mock.enabled=true")`, `@Hidden`).
- **Events Published:** `BillerPaymentResultEvent` (from `TopUpNetCallbackService` and `NetCoBatchService`).
- **Config Keys:** `ledgerlock.billers.*`, `ledgerlock.mock.enabled`, `ledgerlock.mock.topup-callback-delay-ms`.
- **Enums:** `BillerPaymentStatus` (`CONFIRMED`, `REFUSED`, `PENDING`, `UNKNOWN`), `NetCoItemStatus` (`QUEUED`, `SENT`, `PAID`, `FAILED`), `Outcome` (`ACCEPTED`, `DUPLICATE_IGNORED`), `LineOutcome` (private).
- **Entities / Tables:** `BillerCallbackEntity` (`biller_callbacks`), `NetCoBatchItemEntity` (`netco_batch_items`).
- **Exceptions at API Layer:** `IntegrationExceptionHandler` (global `@RestControllerAdvice`) maps `BillerRejectedException` -> 422, `InquiryNotSupportedException` -> 422, `BillerTimeoutException` -> 504, `BillerCommunicationException` -> 502 as `ProblemDetail`.

### `payment` (`tech.eyadsharkawy.ledgerlock.payment`)
- **Responsibility:** End-to-end bill inquiry with fee quote, idempotent 2-TX payment orchestration, strict state machine, `UNKNOWN` re-query scheduler, refund request/approval/rejection lifecycle, and after-commit Kafka event publishing.
- **Public API:** `PaymentOrchestrationService`, `PaymentExecutionService`, `PaymentLifecycleService`, `PaymentQueryService`, `PaymentDtos`, `PaymentRequest`, `PaymentExecutionResult`, `PaymentLifecycleProperties`, `PaymentKafkaProperties`, `PaymentEventMessage`, `PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, `PaymentRefundRequestedEvent`, `PaymentRefundRejectedEvent`, `UnknownPaymentRetryScheduler`, `domain`: `Payment`, `PaymentAmounts`, `PaymentRetryState`, `PaymentStateTransition`, `PaymentStatus`, `IdempotencyKeyConflictException`, `InvalidPaymentTransitionException`.
- **Controllers / Endpoints:** `PaymentController` (`POST /api/v1/payments/inquiries`, `POST /api/v1/payments`, `GET /api/v1/payments/{reference}`, `POST /api/v1/payments/{reference}/refund-requests`, `/refund-approve`, `/refund-reject`).
- **Events Published / Consumed:** Consumes `BillerPaymentResultEvent` (`BillerPaymentResultListener`); publishes `PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, `PaymentRefundRequestedEvent`, `PaymentRefundRejectedEvent` via `TransactionSynchronization.afterCommit()` -> `PaymentKafkaEventPublisher`.
- **Schedulers:** `UnknownPaymentRetryScheduler` (`@Scheduled`, `ledgerlock.payment.retry-scheduler.enabled=true`, `poll-interval=30s`).
- **Config Keys:** `ledgerlock.payment.*`, `ledgerlock.kafka.*`.
- **Enums:** `PaymentStatus` (`INITIATED`, `FUNDS_HELD`, `REJECTED`, `SENT_TO_BILLER`, `COMPLETED`, `FAILED`, `UNKNOWN`, `REFUND_REQUESTED`, `REFUNDED`).
- **Entities / Tables:** `PaymentEntity` (`payments`), `PaymentIntentEntity` (`payment_intents`), `PaymentStateHistoryEntity` (`payment_state_history`).
- **Exceptions at API Layer:** `PaymentExceptionHandler` (`assignableTypes = PaymentController.class`) maps `IdempotencyKeyConflictException` -> 409, `InvalidPaymentTransitionException` -> 409, `AccessDeniedException` -> 403, `NoSuchElementException`/`BillerNotFoundException` -> 404, `BillerValidationException`/`IllegalArgumentException`/`MethodArgumentNotValidException` -> 400 as `ProblemDetail`.

### `notifications` (`tech.eyadsharkawy.ledgerlock.notifications`)
- **Responsibility:** Kafka consumer for payment events, idempotent SMS/PUSH notification persistence, simulated dispatchers, and 3-attempt retry scheduler (`UNDELIVERED` on exhaustion).
- **Public API:** `NotificationService`, `NotificationDtos`, `NotificationDispatcher`, `NotificationProperties`, `NotificationChannel`, `NotificationStatus`, `NotificationRetryScheduler`, `SimulatedSmsDispatcher`, `SimulatedPushDispatcher`.
- **Controllers / Endpoints:** `NotificationController` (`GET /api/v1/notifications?paymentReference=...`).
- **Events Consumed:** `@KafkaListener` (`PaymentNotificationConsumer`) on `ledgerlock.payments.{completed,failed,refunded,refund-lifecycle}`.
- **Schedulers:** `NotificationRetryScheduler` (`@Scheduled`, `ledgerlock.notifications.retry-scheduler-enabled=true`, `retry-poll-interval=30s`).
- **Enums:** `NotificationChannel` (`SMS`, `PUSH`, `EMAIL`), `NotificationStatus` (`PENDING`, `SENT`, `UNDELIVERED`).
- **Entities / Tables:** `NotificationEntity` (`notifications`).
- **Exceptions at API Layer:** `NotificationController` local `@ExceptionHandler(IllegalArgumentException.class)` -> 400 `ProblemDetail`.

### `reconciliation` (`tech.eyadsharkawy.ledgerlock.reconciliation`)
- **Responsibility:** Biller settlement CSV parsing, comparison against LedgerLock payments via `PaymentQueryService`, JSONB discrepancy report persistence, and audit logging.
- **Public API:** `ReconciliationService`, `ReconciliationDtos`, `DiscrepancyType`.
- **Controllers / Endpoints:** `ReconciliationController` (`POST /api/v1/reconciliation/reports`, `GET /api/v1/reconciliation/reports`, `GET /api/v1/reconciliation/reports/{id}`).
- **Config Keys:** `ledgerlock.fraud.accounting-zone` (`Africa/Cairo`).
- **Enums:** `DiscrepancyType` (`MISSING_IN_LEDGERLOCK`, `MISSING_IN_BILLER_FILE`, `STATUS_MISMATCH`, `AMOUNT_MISMATCH`), `BillerSettlementStatus` (package-private: `SETTLED`, `FAILED`).
- **Entities / Tables:** `ReconciliationReportEntity` (`reconciliation_reports`).
- **Exceptions at API Layer:** `ReconciliationExceptionHandler` (`assignableTypes = ReconciliationController.class`) maps `AccessDeniedException` -> 403, `NoSuchElementException`/`BillerNotFoundException` -> 404, `IllegalArgumentException` -> 400 as `ProblemDetail`.

---

## 3. Ground-Truth Counts & Endpoint Classification

- **Production `@RestController` classes:** 13 total (9 business + 4 mock)
- **Mapped endpoints:** 44 total (28 Frontend-facing, 5 System/webhook/admin-ops, 11 Dev/test mock)
- **Enum types in `src/main/java`:** 16 (`AccountRole`, `TopUpMethod`, `LedgerEntryType`, `VerificationLevel`, `BillerProtocol`, `ServiceCategory`, `FraudRejectionCode`, `BillerPaymentStatus`, `LineOutcome`, `NetCoItemStatus`, `Outcome`, `NotificationChannel`, `NotificationStatus`, `PaymentStatus`, `DiscrepancyType`, `BillerSettlementStatus`)
- **`@ConfigurationProperties` classes:** 9 (`WalletProperties`, `OpenApiProperties`, `FeeProperties`, `FraudProperties`, `BillersProperties`, `NotificationProperties`, `PaymentKafkaProperties`, `PaymentLifecycleProperties`, `JwtProperties`)
- **`@Value` injections:** 2 (`MockTopUpNetController.callbackDelayMs`, `ReconciliationService.accountingZoneId`)
- **`@Scheduled` jobs:** 2 (`UnknownPaymentRetryScheduler`, `NotificationRetryScheduler`)
- **`@KafkaListener` methods:** 1 (`PaymentNotificationConsumer.onPaymentEvent`)
- **`ApplicationEventPublisher` usages:** 3 (`TopUpNetCallbackService`, `NetCoBatchService`, `PaymentExecutionService`)
- **`@EventListener` methods:** 6 (1 in `BillerPaymentResultListener`, 5 in `PaymentKafkaEventPublisher`)
- **`@TransactionalEventListener` methods:** 0 (`PaymentExecutionService` uses `TransactionSynchronizationManager.registerSynchronization` `afterCommit`)
- **`@RestControllerAdvice` classes:** 4 (`AccountsExceptionHandler`, `CatalogExceptionHandler`, `IntegrationExceptionHandler`, `PaymentExceptionHandler`, plus `ReconciliationExceptionHandler` = 5! Plus local `@ExceptionHandler` in `NotificationController`)
- **Flyway migrations:** 10 (`V1` through `V10`), 14 tables (`payments`, `payment_state_history`, `billers`, `biller_services`, `biller_input_fields`, `biller_callbacks`, `netco_batch_items`, `users`, `wallets`, `ledger_entries`, `agent_commission_recoveries`, `audit_logs`, `payment_intents`, `notifications`, `reconciliation_reports` — 15 tables!).

### Endpoint Classification

#### A. Frontend-Facing Endpoints (28)
1. `POST /api/v1/auth/register` (`AuthController`) — `permitAll`
2. `POST /api/v1/auth/login` (`AuthController`) — `permitAll`
3. `GET /api/v1/accounts/me` (`AccountController`) — Authenticated (any role)
4. `POST /api/v1/admin/accounts/{userId}/verification-upgrade` (`AdminAccountsController`) — `SUPPORT` or `ADMIN`
5. `POST /api/v1/admin/accounts/{userId}/activate` (`AdminAccountsController`) — `SUPPORT` or `ADMIN`
6. `POST /api/v1/admin/accounts/{userId}/deactivate` (`AdminAccountsController`) — `SUPPORT` or `ADMIN`
7. `POST /api/v1/admin/accounts/{userId}/block` (`AdminAccountsController`) — `SUPPORT` only
8. `POST /api/v1/admin/accounts/{userId}/unblock` (`AdminAccountsController`) — `SUPPORT` only
9. `GET /api/v1/wallets/me` (`WalletController`) — Authenticated (any role)
10. `GET /api/v1/wallets/me/transactions` (`WalletController`) — Authenticated (any role)
11. `GET /api/v1/wallets/{userId}` (`WalletController`) — Owner (`actorId == userId`) or `SUPPORT`/`ADMIN`
12. `GET /api/v1/wallets/{userId}/transactions` (`WalletController`) — Owner (`actorId == userId`) or `SUPPORT`/`ADMIN`
13. `POST /api/v1/wallets/top-ups` (`WalletController`) — `CUSTOMER` (`CARD_SIMULATED`, self) or `AGENT` (`AGENT_CASH`, target `CUSTOMER`)
14. `GET /api/v1/billers` (`BillerCatalogController`) — Authenticated (any role)
15. `GET /api/v1/billers/{code}` (`BillerCatalogController`) — Authenticated (any role)
16. `GET /api/v1/billers/{code}/services` (`BillerCatalogController`) — Authenticated (any role)
17. `GET /api/v1/admin/billers` (`BillerCatalogController`) — `ADMIN`
18. `GET /api/v1/admin/billers/{code}` (`BillerCatalogController`) — `ADMIN`
19. `POST /api/v1/admin/billers` (`BillerCatalogController`) — `ADMIN`
20. `PUT /api/v1/admin/billers/{code}` (`BillerCatalogController`) — `ADMIN`
21. `POST /api/v1/admin/billers/{code}/enable` (`BillerCatalogController`) — `ADMIN`
22. `POST /api/v1/admin/billers/{code}/disable` (`BillerCatalogController`) — `ADMIN`
23. `POST /api/v1/admin/billers/{code}/services` (`BillerCatalogController`) — `ADMIN`
24. `PUT /api/v1/admin/billers/{code}/services/{serviceCode}` (`BillerCatalogController`) — `ADMIN`
25. `POST /api/v1/payments/inquiries` (`PaymentController`) — Authenticated (any role)
26. `POST /api/v1/payments` (`PaymentController`) — `CUSTOMER` (self) or `AGENT` (for `CUSTOMER`)
27. `GET /api/v1/payments/{reference}` (`PaymentController`) — Payer (`actorId == payerUserId`) or `SUPPORT`/`ADMIN`
28. `POST /api/v1/payments/{reference}/refund-requests` (`PaymentController`) — `CUSTOMER` (payer only)
29. `POST /api/v1/payments/{reference}/refund-approve` (`PaymentController`) — `SUPPORT` only
30. `POST /api/v1/payments/{reference}/refund-reject` (`PaymentController`) — `SUPPORT` only
31. `GET /api/v1/notifications` (`NotificationController`) — Authenticated (any role; no ownership filter!)
32. `POST /api/v1/reconciliation/reports` (`ReconciliationController`) — `SUPPORT`, `ADMIN`, or `SYSTEM_ACTOR_ID`
33. `GET /api/v1/reconciliation/reports` (`ReconciliationController`) — Authenticated (no role check in filter or service!)
34. `GET /api/v1/reconciliation/reports/{id}` (`ReconciliationController`) — Authenticated (no role check in filter or service!)

#### B. System / Webhook / Direct Integration Endpoints (7)
35. `POST /api/v1/callbacks/topupnet` (`BillerApiController`) — `permitAll` (TopUpNet webhook)
36. `POST /api/v1/inquiries` (`BillerApiController`) — Authenticated (direct biller inquiry without fee calculation)
37. `POST /api/v1/biller-payments` (`BillerApiController`) — Authenticated (direct biller payment without wallet/fraud)
38. `GET /api/v1/biller-payments/{reference}` (`BillerApiController`) — Authenticated
39. `POST /api/v1/netco/batches` (`BillerApiController`) — Authenticated
40. `POST /api/v1/netco/results` (`BillerApiController`) — Authenticated
41. `GET /api/v1/netco/items` (`BillerApiController`) — Authenticated

#### C. Dev / Test Only Endpoints (11, active only when `ledgerlock.mock.enabled=true`, `@Hidden`, `permitAll`)
42. `POST /mock/control/{biller}` (`MockControlController`)
43. `DELETE /mock/control` (`MockControlController`)
44. `POST /mock/aquaco/soap` (`MockAquaCoController`)
45. `POST /mock/electroco/v1/inquiry` (`MockElectroCoController`)
46. `POST /mock/electroco/v1/payment` (`MockElectroCoController`)
47. `GET /mock/electroco/v1/payment/{reference}` (`MockElectroCoController`)
48. `POST /mock/electroco/v2/inquiry` (`MockElectroCoController`)
49. `POST /mock/electroco/v2/payments` (`MockElectroCoController`)
50. `GET /mock/electroco/v2/payments/{reference}` (`MockElectroCoController`)
51. `POST /mock/topupnet/v1/topups` (`MockTopUpNetController`)
52. `GET /mock/topupnet/v1/topups/{reference}` (`MockTopUpNetController`)

*(Total: 34 Frontend-facing + 7 System/integration + 11 Mock = 52 mapped handler methods across 13 `@RestController` classes.)*

---

## 4. Frontend Security Review (DOCUMENTATION ONLY)

1. **CORS Configuration:** **No CORS is configured anywhere in the backend.** Grep across `src/main/java` for `Cors`, `CrossOrigin`, and `addCorsMappings` returned 0 matches (`SecurityConfiguration.java` L64-127 has no `.cors(...)` call; `application.yaml` has no CORS keys). Consequently, a browser-based Frontend served from a different origin (e.g., `http://localhost:3000` or `https://app.example.com`) **cannot** call the API directly unless a same-origin reverse proxy is used; preflight `OPTIONS` requests are not permitted by Spring Security (`anyRequest().authenticated()` at `SecurityConfiguration.java:101-102`).
2. **Authentication & Authorization:**
   - **Mechanism:** Self-contained stateless HS256 JWT (`SecurityConfiguration.java:46-59, 76-110`; `JwtTokenService.java:33-55`).
   - **Token claims & expiry:** `sub` (user UUID, required non-blank by `convertJwt` at `SecurityConfiguration.java:140-143`), `role` (`CUSTOMER`, `AGENT`, `SUPPORT`, `ADMIN` -> mapped to `ROLE_<role>`), `iat`, `exp`. Default TTL is `1h` (`application.yaml:70`, `JwtProperties.java:9`).
   - **Password handling:** `BCryptPasswordEncoder` (`SecurityConfiguration.java:42-44`); `AccountsServiceImpl.authenticate` (`L138-151`) returns generic `InvalidCredentialsException("Invalid email or password")` for unknown email, wrong password, or inactive account.
   - **Role checks & gaps:**
     - Filter chain (`SecurityConfiguration.java:80-102`): `/api/v1/admin/accounts/*/block` and `/*/unblock` require `SUPPORT`; `/api/v1/admin/accounts/**` requires `SUPPORT` or `ADMIN`; `/api/v1/admin/**` requires `ADMIN`.
     - Service-layer checks via `SecurityActorProvider`: `WalletController` (`{userId}` endpoints require owner or `SUPPORT`/`ADMIN`), `PaymentController` (`GET /{reference}` requires payer or `SUPPORT`/`ADMIN`; `refund-requests` requires `CUSTOMER` payer; `refund-approve` and `refund-reject` require `SUPPORT`), `ReconciliationService.reconcile` (`SUPPORT`, `ADMIN`, or `SYSTEM_ACTOR_ID`).
     - **Gaps (no role/ownership check):** `BillerApiController` (`/api/v1/inquiries`, `/biller-payments`, `/netco/*`), `NotificationController` (`GET /api/v1/notifications?paymentReference=...`), and `ReconciliationController` (`GET /api/v1/reconciliation/reports`, `GET /api/v1/reconciliation/reports/{id}`) only require *any* valid JWT (no role or ownership check).
3. **Public (`permitAll`) Endpoints (`SecurityConfiguration.java:80-93`):**
   - `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/callbacks/topupnet`
   - Any HTTP method on `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/`, `/mock/**`
4. **Mock Endpoints Exposure:**
   - All 4 mock controllers (`MockAquaCoController`, `MockElectroCoController`, `MockTopUpNetController`, `MockControlController`) are `@ConditionalOnProperty(prefix = "ledgerlock.mock", name = "enabled", havingValue = "true")`.
   - `application.yaml:77` defaults `ledgerlock.mock.enabled: ${MOCK_BILLERS:false}`. `docker-compose.prod.yaml:11` passes `MOCK_BILLERS: ${MOCK_BILLERS:-false}`. So in `prod` they are disabled by default, but if `MOCK_BILLERS=true` were ever set in prod, `/mock/**` is `permitAll()` in `SecurityConfiguration.java:92`.
5. **Sensitive Data in Responses:**
   - `AuthController.RegisterCustomerResponse` and `AccountDetails` (`AccountController`) explicitly omit `passwordHash`.
   - `PaymentView` (`PaymentDtos.java:85-113`) exposes `idempotencyKey`, `payerUserId`, `initiatedByUserId`, `customerIdentifier`, `agentCommission`, `stateHistory`, and `ledgerEntries` (including `walletId` and `availableAfter`/`heldAfter`) to the payer (or `SUPPORT`/`ADMIN`).
   - `NotificationController` (`GET /api/v1/notifications`) has no ownership/role filter, so any authenticated user who knows a `paymentReference` can read `userId` and `payload`.
   - `AccountsExceptionHandler` (`L26-86`) returns `{"error": "<message>"}`; `CatalogExceptionHandler`, `IntegrationExceptionHandler`, `PaymentExceptionHandler`, `ReconciliationExceptionHandler`, and `NotificationController` return RFC 7807 `ProblemDetail` without stack traces (`server.error.include-stacktrace` is not enabled).
   - Actuator: `docker-compose.yaml:9` exposes `health,info`; only `/actuator/health` is `permitAll`.
6. **Other Frontend-Relevant Facts:**
   - `SessionCreationPolicy.STATELESS`, CSRF disabled (`SecurityConfiguration.java:75-77`).
   - No rate limiting at the HTTP/security layer (only payment velocity limit in `FraudCheckChain`: 5 attempts per 60s -> 10m block).
   - Token is returned in JSON (`LoginResponse.accessToken`) for `Authorization: Bearer <token>` (not set as an `HttpOnly` cookie).
   - `DevActorHeaderFilter` (`@Profile("!prod")`, `ledgerlock.security.dev-header-auth-enabled=false` by default) accepts `X-Actor-Id` and `X-Actor-Role` when enabled in non-prod.

---

## 5. API Discrepancy Register (Controller vs OpenAPI)

*(Note: Application was not booted during Phase 0; analysis is based on `OpenApiConfig`, `OpenApiProperties`, controller/DTO annotations, and `OpenApiDocumentationTest`.)*

| ID | Endpoint or Schema | Controller Says | OpenAPI Says | Evidence |
|:---|:-------------------|:----------------|:-------------|:---------|
| DISC-01 | Global `bearerAuth` security requirement | All endpoints except `permitAll` list require Bearer JWT (`SecurityConfiguration.java:80-102`) | `bearerAuth` scheme is defined in `components.securitySchemes`, but no global `SecurityRequirement` or `@SecurityRequirement` is attached to any operation | `OpenApiConfig.java:32-79`, `SecurityConfiguration.java:80-102` |
| DISC-02 | Top-level OpenAPI tags | Controllers use `@Tag` names `"Authentication"`, `"Accounts"`, `"Wallet"` in addition to the 5 other tags | `OpenApiConfig.ledgerLockOpenApi` only registers 5 top-level tags (`Biller Catalog`, `Biller Integration`, `Payments`, `Notifications`, `Reconciliation`) | `OpenApiConfig.java:46-69`, `AuthController.java:21`, `AccountController.java:12`, `WalletController.java:31` |
| DISC-03 | `AuthController`, `AccountController`, `AdminAccountsController`, `WalletController` operations & DTOs | Implemented with `@Valid` constraints, `400`/`401`/`403`/`404`/`409` JSON `{"error": "..."}` via `AccountsExceptionHandler` | No `@Operation`, `@ApiResponse`, `@Parameter`, or `@Schema` annotations; default springdoc inference only, missing error schemas (`{"error": "..."}`) and role descriptions | `AuthController.java`, `AccountController.java`, `AdminAccountsController.java`, `WalletController.java`, `AccountsExceptionHandler.java` |
| DISC-04 | `POST /api/v1/payments/inquiries` | Can throw `InquiryNotSupportedException` (422), `BillerRejectedException` (422), `BillerCommunicationException` (502), `BillerTimeoutException` (504) via `IntegrationExceptionHandler` | `@ApiResponse` only documents `200`, `400`, `404` | `PaymentController.java:61-88`, `IntegrationExceptionHandler.java:11-29` |
| DISC-05 | `POST /api/v1/payments` | Can return `400` (`MethodArgumentNotValidException`, `BillerValidationException`, `IllegalArgumentException`) and `404` (`BillerNotFoundException`); `422` returns `PaymentView` body | `@ApiResponse` documents `201`, `200`, `202`, `403`, `409`, `422` (without schema); omits `400`, `404`, `401` | `PaymentController.java:90-128`, `PaymentExceptionHandler.java:36-62` |
| DISC-06 | `POST /api/v1/payments/{reference}/refund-requests`, `/refund-approve`, `/refund-reject` | Can return `400` (`MethodArgumentNotValidException`, `IllegalArgumentException`) | `@ApiResponse` documents `200`, `403`, `404`, `409`; omits `400`, `401` | `PaymentController.java:160-261`, `PaymentExceptionHandler.java:48-62` |
| DISC-07 | Admin & protected endpoints (`BillerCatalogController`, `ReconciliationController`, `NotificationController`, `BillerApiController`) | Require JWT (`401`) and/or `ADMIN`/`SUPPORT` role (`403`) | `@ApiResponse` omits `401` on all endpoints and omits `403` on `/api/v1/admin/billers/**` | `BillerCatalogController.java`, `ReconciliationController.java`, `NotificationController.java`, `BillerApiController.java`, `SecurityConfiguration.java:80-102` |
| DISC-08 | `Mock*Controller` (`/mock/**`) | Active `@RestController`s when `ledgerlock.mock.enabled=true` | Annotated `@Hidden` and excluded from `/v3/api-docs` | `MockAquaCoController.java:23`, `MockControlController.java:13`, `MockElectroCoController.java:25`, `MockTopUpNetController.java:28`, `OpenApiDocumentationTest.java:110-111` |

---

## 6. Contract Evidence Inventory

| Endpoint | Request Evidence | Response Evidence | Error Evidence |
|:---------|:-----------------|:------------------|:---------------|
| `POST /api/v1/auth/register` | `AuthControllerTest`, `JwtAuthenticationIntegrationTests`, `AccountLedgerPersistenceTests` | `AuthControllerTest`, `AccountLedgerPersistenceTests` | `AuthControllerTest` (400, 409), `AccountLedgerPersistenceTests` (400, 409) |
| `POST /api/v1/auth/login` | `JwtAuthenticationIntegrationTests` | `JwtAuthenticationIntegrationTests` | `JwtAuthenticationIntegrationTests` (400, 401) |
| `GET /api/v1/accounts/me` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | **NO TEST EVIDENCE** (401/404) |
| `POST /api/v1/admin/accounts/{userId}/verification-upgrade` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` (400, 403, 404, 409) |
| `POST /api/v1/admin/accounts/{userId}/activate` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` (403, 404) |
| `POST /api/v1/admin/accounts/{userId}/deactivate` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` (403) |
| `POST /api/v1/admin/accounts/{userId}/block` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` (403, 404) |
| `POST /api/v1/admin/accounts/{userId}/unblock` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` | `AccountEndpointsControllerTest` (403) |
| `GET /api/v1/wallets/me` | `WalletControllerTest`, `WalletTopUpControllerTest` | `WalletControllerTest`, `WalletTopUpControllerTest` | **NO TEST EVIDENCE** (401/404) |
| `GET /api/v1/wallets/me/transactions` | `WalletControllerTest` | `WalletControllerTest` | `WalletControllerTest` (400) |
| `GET /api/v1/wallets/{userId}` | `WalletControllerTest` | `WalletControllerTest` | `WalletControllerTest` (403, 404) |
| `GET /api/v1/wallets/{userId}/transactions` | `WalletControllerTest` | `WalletControllerTest` | `WalletControllerTest` (403, 404) |
| `POST /api/v1/wallets/top-ups` | `WalletTopUpControllerTest` | `WalletTopUpControllerTest` | `WalletTopUpControllerTest` (400, 403, 409) |
| `GET /api/v1/billers` | `CatalogApiTest`, `JwtAuthenticationIntegrationTests` | `CatalogApiTest` | `JwtAuthenticationIntegrationTests` (401) |
| `GET /api/v1/billers/{code}` | `CatalogApiTest` | `CatalogApiTest` | `CatalogApiTest` (404) |
| `GET /api/v1/billers/{code}/services` | `CatalogApiTest` | `CatalogApiTest` | **NO TEST EVIDENCE** (404) |
| `GET /api/v1/admin/billers` | `JwtAuthenticationIntegrationTests` | **NO TEST EVIDENCE** (200) | `JwtAuthenticationIntegrationTests` (403) |
| `GET /api/v1/admin/billers/{code}` | `CatalogApiTest` | `CatalogApiTest` | **NO TEST EVIDENCE** (403/404) |
| `POST /api/v1/admin/billers` | `CatalogApiTest` | `CatalogApiTest` | `CatalogApiTest` (400) |
| `PUT /api/v1/admin/billers/{code}` | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** |
| `POST /api/v1/admin/billers/{code}/enable` | `CatalogApiTest` | `CatalogApiTest` | **NO TEST EVIDENCE** |
| `POST /api/v1/admin/billers/{code}/disable` | `CatalogApiTest` | `CatalogApiTest` | **NO TEST EVIDENCE** |
| `POST /api/v1/admin/billers/{code}/services` | `CatalogApiTest` | `CatalogApiTest` | `CatalogApiTest` (400) |
| `PUT /api/v1/admin/billers/{code}/services/{serviceCode}` | `CatalogApiTest` | `CatalogApiTest` | **NO TEST EVIDENCE** |
| `POST /api/v1/payments/inquiries` | `PaymentControllerTest`, `PaymentOrchestrationApiTests` | `PaymentControllerTest`, `PaymentOrchestrationApiTests` | **NO TEST EVIDENCE** (400/404/422/502/504) |
| `POST /api/v1/payments` | `PaymentControllerTest`, `PaymentOrchestrationApiTests`, `EndToEndPaymentFlowTests` | `PaymentControllerTest`, `PaymentOrchestrationApiTests`, `EndToEndPaymentFlowTests` | `PaymentControllerTest` (403, 409, 422) |
| `GET /api/v1/payments/{reference}` | `PaymentControllerTest`, `PaymentOrchestrationApiTests`, `EndToEndPaymentFlowTests` | `PaymentControllerTest`, `PaymentOrchestrationApiTests`, `EndToEndPaymentFlowTests` | `PaymentControllerTest` (404) |
| `POST /api/v1/payments/{reference}/refund-requests` | `PaymentControllerTest` | `PaymentControllerTest` | **NO TEST EVIDENCE** (403/404/409) |
| `POST /api/v1/payments/{reference}/refund-approve` | `PaymentControllerTest` | `PaymentControllerTest` | **NO TEST EVIDENCE** (403/404/409) |
| `POST /api/v1/payments/{reference}/refund-reject` | `PaymentControllerTest` | `PaymentControllerTest` | `PaymentControllerTest` (409) |
| `GET /api/v1/notifications` | `NotificationControllerTest`, `NotificationKafkaIntegrationTests` | `NotificationControllerTest`, `NotificationKafkaIntegrationTests` | `NotificationControllerTest` (400) |
| `POST /api/v1/reconciliation/reports` | `ReconciliationControllerTest`, `ReconciliationApiTests`, `EndToEndPaymentFlowTests` | `ReconciliationControllerTest`, `ReconciliationApiTests`, `EndToEndPaymentFlowTests` | `ReconciliationControllerTest` (403), `JwtAuthenticationIntegrationTests` (403) |
| `GET /api/v1/reconciliation/reports` | `ReconciliationControllerTest`, `ReconciliationApiTests` | `ReconciliationControllerTest`, `ReconciliationApiTests` | **NO TEST EVIDENCE** |
| `GET /api/v1/reconciliation/reports/{id}` | `ReconciliationControllerTest` | `ReconciliationControllerTest` | `ReconciliationControllerTest` (404) |
| `POST /api/v1/inquiries` (`BillerApiController`) | `CatalogApiTest` | **NO TEST EVIDENCE** | `CatalogApiTest` (400, 404, 422) |
| `POST /api/v1/biller-payments` (`BillerApiController`) | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** |
| `GET /api/v1/biller-payments/{reference}` (`BillerApiController`) | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** |
| `POST /api/v1/callbacks/topupnet` (`BillerApiController`) | `EndToEndPaymentFlowTests` (via MockTopUpNetController) | **NO TEST EVIDENCE** (direct HTTP) | **NO TEST EVIDENCE** (direct HTTP) |
| `POST /api/v1/netco/batches` (`BillerApiController`) | `EndToEndPaymentFlowTests` | `EndToEndPaymentFlowTests` | **NO TEST EVIDENCE** |
| `POST /api/v1/netco/results` (`BillerApiController`) | `EndToEndPaymentFlowTests` | `EndToEndPaymentFlowTests` | **NO TEST EVIDENCE** |
| `GET /api/v1/netco/items` (`BillerApiController`) | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** | **NO TEST EVIDENCE** |

---

## 7. Open Questions for Backend / Product

1. **CORS for Browser Frontend:** No CORS configuration exists in `SecurityConfiguration` or `application.yaml`. Is the Frontend expected to run behind a same-origin reverse proxy, or should CORS be configured on the backend?
2. **Missing Role/Ownership Checks:**
   - `GET /api/v1/notifications?paymentReference=...` has no ownership or `SUPPORT`/`ADMIN` check—any authenticated user can query notifications for any `paymentReference`. Is this intentional?
   - `GET /api/v1/reconciliation/reports` and `GET /api/v1/reconciliation/reports/{id}` have no `SUPPORT`/`ADMIN` role check (unlike `POST`). Is this intentional?
   - `BillerApiController` (`/api/v1/inquiries`, `/biller-payments`, `/netco/*`) has no `ADMIN`/`SUPPORT` restriction—any authenticated `CUSTOMER` can call `/api/v1/netco/batches` or `/api/v1/biller-payments` directly. Is this intentional?
3. **Unimplemented Features in SRS (`docs/requirements.md`):**
   - `FR-24` (Runtime Configuration Updates via admin API/DB, `fee_rules` and `promotions` tables in `05-er-diagram.md`): Not implemented; fees, promotions, and fraud limits are currently static `@ConfigurationProperties` from `application.yaml` (no Flyway tables or admin API).
   - `FR-28` (Admin Daily Totals Dashboard): Not implemented; no endpoint exists.
4. **OpenAPI Discrepancies (`DISC-01` through `DISC-08`):** Should `OpenApiConfig` and `AuthController`/`AccountController`/`AdminAccountsController`/`WalletController`/`PaymentController` be updated in a future backend PR to resolve the missing `bearerAuth` security requirements, tags, and error schemas?
5. **User/Agent Account Provisioning & Listing:** Self-registration (`POST /api/v1/auth/register`) only creates `CUSTOMER` accounts. There are no REST endpoints to register `AGENT`/`SUPPORT`/`ADMIN` accounts or to list/search users. How are non-customer accounts provisioned in production?
