# 02 — Domain & Architecture Class Diagram

```mermaid
classDiagram
    direction TB

    %% ================= ACCOUNTS & LEDGER =================
    class UserAccountEntity {
        +UUID id
        +String email
        +String phoneNumber
        +String passwordHash
        +AccountRole role
        +VerificationLevel verificationLevel
        +boolean active
        +boolean manuallyBlocked
        +Instant velocityBlockedUntil
    }

    class Wallet {
        +UUID id
        +UUID userId
        +String currency
        +BigDecimal availableBalance
        +BigDecimal heldBalance
        +Long version
        +hold(BigDecimal amount, String ref) LedgerEntry
        +captureHold(BigDecimal amount, String ref) LedgerEntry
        +releaseHold(BigDecimal amount, String ref) LedgerEntry
        +credit(BigDecimal amount, LedgerEntryType type, String ref) LedgerEntry
    }

    class LedgerEntry {
        +UUID id
        +UUID walletId
        +String paymentReference
        +LedgerEntryType entryType
        +BigDecimal amount
        +BigDecimal availableAfter
        +BigDecimal heldAfter
        +Instant createdAt
    }

    %% ================= CATALOG =================
    class BillerEntity {
        +UUID id
        +String code
        +String name
        +BillerProtocol protocol
        +boolean active
    }

    class BillerServiceEntity {
        +UUID id
        +UUID billerId
        +String serviceCode
        +ServiceCategory category
        +BigDecimal minAmount
        +BigDecimal maxAmount
        +boolean active
    }

    class BillerInputFieldEntity {
        +UUID id
        +UUID serviceId
        +String name
        +String label
        +String pattern
        +boolean required
    }

    %% ================= PAYMENT & STATE MACHINE =================
    class Payment {
        +UUID id
        +String paymentReference
        +String idempotencyKey
        +UUID payerUserId
        +UUID initiatedByUserId
        +String billerCode
        +String serviceCode
        +String customerIdentifier
        +BigDecimal billAmount
        +BigDecimal serviceFee
        +BigDecimal totalAmount
        +BigDecimal agentCommission
        +PaymentStatus status
        +String billerTransactionId
        +int retryCount
        +Instant nextRetryAt
        +transitionTo(PaymentStatus target, String reason) PaymentStateHistory
    }

    class PaymentStatus {
        <<enumeration>>
        INITIATED
        FUNDS_HELD
        REJECTED
        SENT_TO_BILLER
        COMPLETED
        FAILED
        UNKNOWN
        REFUND_REQUESTED
        REFUNDED
        +canTransitionTo(PaymentStatus target) boolean
    }

    class PaymentStateHistoryEntity {
        +UUID id
        +UUID paymentId
        +PaymentStatus fromStatus
        +PaymentStatus toStatus
        +String reason
        +Instant transitionedAt
    }

    %% ================= FRAUD (CHAIN OF RESPONSIBILITY) =================
    class FraudCheckChain {
        -List~FraudRule~ rules
        +evaluate(PaymentRiskContext ctx) void
    }

    class FraudRule {
        <<interface>>
        +validate(PaymentRiskContext ctx) void
    }

    class AccountStatusRule {
        +validate(PaymentRiskContext ctx) void
    }

    class VelocityAbuseRule {
        -int maxAttemptsPerMinute
        -Duration blockDuration
        +validate(PaymentRiskContext ctx) void
    }

    class SingleTransactionLimitRule {
        -BigDecimal minSingleAmount
        -BigDecimal maxSingleAmount
        +validate(PaymentRiskContext ctx) void
    }

    class DailyPaymentLimitRule {
        -BigDecimal basicDailyLimit
        -BigDecimal verifiedDailyLimit
        +validate(PaymentRiskContext ctx) void
    }

    %% ================= FEES (STRATEGY) =================
    class FeeCalculator {
        -Map~ServiceCategory, FeeStrategy~ strategies
        -PromotionService promotionService
        -BigDecimal agentCommissionRate
        -Clock clock
        +calculate(String billerCode, ServiceCategory category, BigDecimal billAmount, boolean isAgent) FeeBreakdown
    }

    class FeeStrategy {
        <<interface>>
        +supportedCategories() Set~ServiceCategory~
        +calculate(BigDecimal billAmount) BigDecimal
    }

    class FixedFeeStrategy {
        -BigDecimal fixedFee
        +supportedCategories() Set~ServiceCategory~
        +calculate(BigDecimal billAmount) BigDecimal
    }

    class PercentageWithMinimumFeeStrategy {
        -BigDecimal percentageRate
        -BigDecimal minimumFee
        +supportedCategories() Set~ServiceCategory~
        +calculate(BigDecimal billAmount) BigDecimal
    }

    class TieredInternetFeeStrategy {
        -BigDecimal tierThreshold
        -BigDecimal lowTierFee
        -BigDecimal highTierFee
        +supportedCategories() Set~ServiceCategory~
        +calculate(BigDecimal billAmount) BigDecimal
    }

    class PromotionService {
        <<interface>>
        +hasActivePromotion(String billerCode, Instant instant) boolean
    }

    class ConfiguredPromotionService {
        -List~Promotion~ promotions
        +hasActivePromotion(String billerCode, Instant instant) boolean
    }

    class Promotion {
        -String billerCode
        -Instant startsAt
        -Instant endsAt
    }

    class FeeBreakdown {
        -BigDecimal billAmount
        -BigDecimal serviceFee
        -BigDecimal agentCommission
        -boolean promotionApplied
        +totalAmount() BigDecimal
    }

    %% ================= INTEGRATION (ADAPTER) =================
    class BillerAdapterFactory {
        -Map~String, BillerAdapter~ adapters
        +forBiller(String billerCode) BillerAdapter
    }

    class BillerAdapter {
        <<interface>>
        +billerCode() String
        +inquire(InquiryRequest req) InquiryResult
        +pay(BillerPaymentRequest req) BillerPaymentResult
        +queryPayment(String reference) BillerPaymentResult
    }

    class ElectroCoAdapter {
        +billerCode() String
        +inquire(InquiryRequest req) InquiryResult
        +pay(BillerPaymentRequest req) BillerPaymentResult
        +queryPayment(String reference) BillerPaymentResult
    }

    class AquaCoAdapter {
        +billerCode() String
        +inquire(InquiryRequest req) InquiryResult
        +pay(BillerPaymentRequest req) BillerPaymentResult
        +queryPayment(String reference) BillerPaymentResult
    }

    class TopUpNetAdapter {
        +billerCode() String
        +inquire(InquiryRequest req) InquiryResult
        +pay(BillerPaymentRequest req) BillerPaymentResult
        +queryPayment(String reference) BillerPaymentResult
    }

    class NetCoAdapter {
        +billerCode() String
        +inquire(InquiryRequest req) InquiryResult
        +pay(BillerPaymentRequest req) BillerPaymentResult
        +queryPayment(String reference) BillerPaymentResult
    }

    %% ================= AUDIT, NOTIFICATIONS & RECONCILIATION =================
    class AuditLogEntity {
        +UUID id
        +UUID actorId
        +String action
        +String entityType
        +String entityId
        +String reason
        +Instant createdAt
    }

    class NotificationEntity {
        +UUID id
        +UUID userId
        +String paymentReference
        +String eventType
        +NotificationChannel channel
        +NotificationStatus status
        +int attemptCount
        +markSent() void
        +recordFailure(...) void
    }

    class ReconciliationReportEntity {
        +UUID id
        +UUID billerId
        +String billerCode
        +LocalDate settlementDate
        +int totalBillerRecords
        +int matchedCount
        +int discrepancyCount
        +List~ReconciliationDiscrepancy~ discrepancies
        +Instant createdAt
    }

    %% Relationships
    UserAccountEntity "1" --> "1" Wallet : owns
    Wallet "1" --> "*" LedgerEntry : appends
    UserAccountEntity "1" --> "*" Payment : initiates
    BillerEntity "1" --> "*" BillerServiceEntity : offers
    BillerServiceEntity "1" --> "*" BillerInputFieldEntity : requires
    BillerServiceEntity "1" --> "*" Payment : paid under
    Payment "1" --> "1" PaymentStatus : current
    Payment "1" --> "*" PaymentStateHistoryEntity : records
    Payment "1" --> "*" NotificationEntity : triggers
    UserAccountEntity "1" --> "*" AuditLogEntity : performs
    BillerEntity "1" --> "*" ReconciliationReportEntity : reconciled in

    FraudCheckChain o--> "*" FraudRule
    FraudRule <|.. AccountStatusRule
    FraudRule <|.. VelocityAbuseRule
    FraudRule <|.. SingleTransactionLimitRule
    FraudRule <|.. DailyPaymentLimitRule

    FeeCalculator o--> "*" FeeStrategy
    FeeStrategy <|.. FixedFeeStrategy
    FeeStrategy <|.. PercentageWithMinimumFeeStrategy
    FeeStrategy <|.. TieredInternetFeeStrategy
    FeeCalculator --> PromotionService
    PromotionService <|.. ConfiguredPromotionService
    ConfiguredPromotionService o--> "*" Promotion
    FeeCalculator ..> FeeBreakdown

    BillerAdapterFactory o--> "*" BillerAdapter
    BillerAdapter <|.. ElectroCoAdapter
    BillerAdapter <|.. AquaCoAdapter
    BillerAdapter <|.. TopUpNetAdapter
    BillerAdapter <|.. NetCoAdapter
```
