package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.accounts.domain.Wallet;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@Service
class AccountsServiceImpl implements AccountsService {

  private static final String ACCOUNT_NOT_FOUND = "Account not found: ";
  private static final String WALLET_NOT_FOUND = "Wallet not found: ";
  private static final String PLATFORM_FEE_REVENUE = "PLATFORM_FEE_REVENUE";
  private static final String PLATFORM_COMMISSION_EXPENSE = "PLATFORM_COMMISSION_EXPENSE";

  private final UserAccountRepository accountRepository;
  private final WalletRepository walletRepository;
  private final LedgerEntryRepository ledgerEntryRepository;
  private final CommissionRecoveryRepository commissionRecoveryRepository;
  private final AuditService auditService;
  private final SecurityActorProvider actorProvider;
  private final Clock clock;

  AccountsServiceImpl(
      UserAccountRepository accountRepository,
      WalletRepository walletRepository,
      LedgerEntryRepository ledgerEntryRepository,
      CommissionRecoveryRepository commissionRecoveryRepository,
      AuditService auditService,
      SecurityActorProvider actorProvider,
      Clock clock) {
    this.accountRepository = accountRepository;
    this.walletRepository = walletRepository;
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.commissionRecoveryRepository = commissionRecoveryRepository;
    this.auditService = auditService;
    this.actorProvider = actorProvider;
    this.clock = clock;
  }

  @Override
  @Transactional
  public AccountProfile registerAccount(
      UUID id, AccountRole role, VerificationLevel verificationLevel) {
    Objects.requireNonNull(id, "id must not be null");
    Objects.requireNonNull(role, "role must not be null");
    Objects.requireNonNull(verificationLevel, "verificationLevel must not be null");
    if (accountRepository.existsById(id)) {
      throw new IllegalArgumentException("Account already exists: " + id);
    }
    UserAccountEntity account =
        accountRepository.save(
            UserAccountEntity.create(id, role, verificationLevel, Instant.now(clock)));
    walletRepository.save(WalletEntity.create(UUID.randomUUID(), id, clock));
    auditService.record("ACCOUNT_REGISTERED", "USER", id.toString(), "Account registered");
    return account.toProfile();
  }

  @Override
  @Transactional(readOnly = true)
  public AccountProfile getAccount(UUID userId) {
    return accountRepository
        .findById(userId)
        .orElseThrow(() -> new NoSuchElementException(ACCOUNT_NOT_FOUND + userId))
        .toProfile();
  }

  @Override
  @Transactional(readOnly = true)
  public WalletSnapshot getWallet(UUID userId) {
    return walletRepository
        .findByUserId(userId)
        .orElseThrow(() -> new NoSuchElementException(WALLET_NOT_FOUND + userId))
        .toSnapshot();
  }

  @Override
  @Transactional
  public void lockWalletForPaymentReview(UUID userId) {
    lockWallet(userId);
  }

  @Override
  @Transactional
  public LedgerEntry creditTopUp(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "WALLET_TOP_UP",
        reason,
        wallet ->
            wallet.credit(LedgerEntryType.TOP_UP, amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry creditRefund(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "WALLET_REFUND_CREDITED",
        reason,
        wallet ->
            wallet.credit(LedgerEntryType.REFUND, amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry placeHold(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "PAYMENT_HOLD_PLACED",
        reason,
        wallet -> wallet.hold(amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public boolean tryPlaceHold(UUID userId, BigDecimal amount, String reference, String reason) {
    WalletEntity entity = lockWallet(userId);
    Wallet wallet = entity.toDomain();
    LedgerEntry movement;
    try {
      movement = wallet.hold(amount, reference, reason, Instant.now(clock));
    } catch (tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException exception) {
      return false;
    }
    persistMovement(entity, wallet, movement);
    auditService.record("PAYMENT_HOLD_PLACED", "PAYMENT", reference, reason);
    return true;
  }

  @Override
  @Transactional
  public LedgerEntry releaseHold(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "PAYMENT_HOLD_RELEASED",
        reason,
        wallet -> wallet.release(amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry captureHold(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "PAYMENT_FUNDS_CAPTURED",
        reason,
        wallet -> wallet.capture(amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry recordFeeRevenue(BigDecimal amount, String reference, String reason) {
    BigDecimal value = positiveAmount(amount);
    LedgerEntry entry =
        LedgerEntry.systemAccount(
            PLATFORM_FEE_REVENUE,
            LedgerEntryType.FEE_REVENUE,
            value,
            reference,
            reason,
            Instant.now(clock));
    ledgerEntryRepository.save(LedgerEntryEntity.from(entry));
    auditService.record("FEE_REVENUE_RECORDED", "PAYMENT", reference, reason);
    return entry;
  }

  @Override
  @Transactional
  public LedgerEntry reverseFeeRevenue(BigDecimal amount, String reference, String reason) {
    BigDecimal value = positiveAmount(amount);
    LedgerEntry entry =
        LedgerEntry.systemAccount(
            PLATFORM_FEE_REVENUE,
            LedgerEntryType.REFUND,
            value,
            reference,
            reason,
            Instant.now(clock));
    ledgerEntryRepository.save(LedgerEntryEntity.from(entry));
    auditService.record("FEE_REVENUE_REVERSED", "PAYMENT", reference, reason);
    return entry;
  }

  @Override
  @Transactional
  public BigDecimal creditAgentCommission(
      UUID agentId, BigDecimal amount, String reference, String reason) {
    AccountProfile agent = getAccountForUpdate(agentId);
    if (agent.role() != AccountRole.AGENT) {
      throw new IllegalArgumentException("Commission recipient must have the AGENT role");
    }
    BigDecimal commission = positiveAmount(amount);
    Instant now = Instant.now(clock);
    BigDecimal recovered = BigDecimal.ZERO.setScale(2);
    for (CommissionRecoveryEntity recovery :
        commissionRecoveryRepository.findOpenForAgentForUpdate(agentId)) {
      BigDecimal applied = recovery.applyRecovery(commission.subtract(recovered), now);
      recovered = recovered.add(applied);
      if (recovered.compareTo(commission) >= 0) {
        break;
      }
    }
    BigDecimal payout = commission.subtract(recovered);
    if (recovered.signum() > 0) {
      ledgerEntryRepository.save(
          LedgerEntryEntity.from(
              LedgerEntry.systemAccount(
                  receivableAccountCode(agentId),
                  LedgerEntryType.COMMISSION_RECOVERY,
                  recovered,
                  reference,
                  "Offset prior commission recovery",
                  now)));
    }
    if (payout.signum() > 0) {
      move(
          agentId,
          reference,
          "AGENT_COMMISSION_PAID",
          reason,
          wallet ->
              wallet.credit(LedgerEntryType.AGENT_COMMISSION, payout, reference, reason, now));
    }
    ledgerEntryRepository.save(
        LedgerEntryEntity.from(
            LedgerEntry.systemAccount(
                PLATFORM_COMMISSION_EXPENSE,
                LedgerEntryType.AGENT_COMMISSION,
                commission,
                reference,
                "Agent commission expense recognized",
                now)));
    auditService.record("AGENT_COMMISSION_RECOGNIZED", "PAYMENT", reference, reason);
    return payout;
  }

  @Override
  @Transactional
  public BigDecimal reverseAgentCommission(
      UUID agentId, BigDecimal amount, String reference, String reason) {
    AccountProfile agent = getAccountForUpdate(agentId);
    if (agent.role() != AccountRole.AGENT) {
      throw new IllegalArgumentException("Commission recipient must have the AGENT role");
    }
    WalletEntity entity = lockWallet(agentId);
    Wallet wallet = entity.toDomain();
    BigDecimal recovered = wallet.reverseCommission(amount, reference, reason, Instant.now(clock));
    if (recovered.signum() > 0) {
      persistMovement(entity, wallet, wallet.entries().getLast());
    }
    BigDecimal commission = positiveAmount(amount);
    BigDecimal outstanding = commission.subtract(recovered);
    Instant now = Instant.now(clock);
    if (outstanding.signum() > 0) {
      commissionRecoveryRepository.save(
          CommissionRecoveryEntity.create(agentId, reference, outstanding, now));
      ledgerEntryRepository.save(
          LedgerEntryEntity.from(
              LedgerEntry.systemAccount(
                  receivableAccountCode(agentId),
                  LedgerEntryType.COMMISSION_REVERSAL,
                  outstanding,
                  reference,
                  "Unrecovered agent commission recorded as a receivable",
                  now)));
    }
    ledgerEntryRepository.save(
        LedgerEntryEntity.from(
            LedgerEntry.systemAccount(
                PLATFORM_COMMISSION_EXPENSE,
                LedgerEntryType.COMMISSION_REVERSAL,
                commission,
                reference,
                "Commission expense reversed for refund",
                now)));
    auditService.record("AGENT_COMMISSION_REVERSED", "PAYMENT", reference, reason);
    return recovered;
  }

  private static String receivableAccountCode(UUID agentId) {
    return "AGENT_COMMISSION_RECEIVABLE:" + agentId;
  }

  private static BigDecimal positiveAmount(BigDecimal amount) {
    Objects.requireNonNull(amount, "amount must not be null");
    BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
    if (value.signum() <= 0) {
      throw new IllegalArgumentException("amount must be positive");
    }
    return value;
  }

  @Override
  @Transactional
  public AccountProfile setManualBlock(UUID userId, boolean blocked, String reason) {
    actorProvider.requireRole("SUPPORT");
    UserAccountEntity account = lockAccount(userId);
    account.setManualBlock(blocked);
    accountRepository.save(account);
    auditService.record(
        blocked ? "ACCOUNT_MANUALLY_BLOCKED" : "ACCOUNT_MANUALLY_UNBLOCKED",
        "USER",
        userId.toString(),
        reason);
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile blockForVelocity(UUID userId, Instant blockedUntil, String reason) {
    Objects.requireNonNull(blockedUntil, "blockedUntil must not be null");
    UserAccountEntity account = lockAccount(userId);
    account.blockUntil(blockedUntil);
    accountRepository.save(account);
    auditService.record("ACCOUNT_VELOCITY_BLOCKED", "USER", userId.toString(), reason);
    return account.toProfile();
  }

  private LedgerEntry move(
      UUID userId,
      String reference,
      String action,
      String reason,
      Function<Wallet, LedgerEntry> operation) {
    WalletEntity entity = lockWallet(userId);
    Wallet wallet = entity.toDomain();
    LedgerEntry movement = operation.apply(wallet);
    persistMovement(entity, wallet, movement);
    auditService.record(action, "PAYMENT", reference, reason);
    return movement;
  }

  private void persistMovement(WalletEntity entity, Wallet wallet, LedgerEntry movement) {
    entity.apply(wallet, clock);
    walletRepository.save(entity);
    ledgerEntryRepository.save(LedgerEntryEntity.from(movement));
  }

  private UserAccountEntity lockAccount(UUID userId) {
    return accountRepository
        .findByIdForUpdate(userId)
        .orElseThrow(() -> new NoSuchElementException(ACCOUNT_NOT_FOUND + userId));
  }

  private AccountProfile getAccountForUpdate(UUID userId) {
    return lockAccount(userId).toProfile();
  }

  private WalletEntity lockWallet(UUID userId) {
    return walletRepository
        .findByUserIdForUpdate(userId)
        .orElseThrow(() -> new NoSuchElementException(WALLET_NOT_FOUND + userId));
  }
}
