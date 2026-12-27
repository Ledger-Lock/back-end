package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException;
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
  private static final String ENTITY_TYPE_PAYMENT = "PAYMENT";
  private static final String ENTITY_TYPE_USER = "USER";
  private static final String ENTITY_TYPE_WALLET = "WALLET";
  private static final String PAYMENT_REFERENCE_SUFFIX = " for payment reference: ";
  private static final int MONEY_PRECISION = 19;

  private final UserAccountRepository accountRepository;
  private final WalletRepository walletRepository;
  private final LedgerEntryRepository ledgerEntryRepository;
  private final CommissionRecoveryRepository commissionRecoveryRepository;
  private final AuditService auditService;
  private final SecurityActorProvider actorProvider;
  private final PasswordEncoder passwordEncoder;
  private final WalletProperties walletProperties;
  private final Clock clock;

  AccountsServiceImpl(
      UserAccountRepository accountRepository,
      WalletRepository walletRepository,
      LedgerEntryRepository ledgerEntryRepository,
      CommissionRecoveryRepository commissionRecoveryRepository,
      AuditService auditService,
      SecurityActorProvider actorProvider,
      PasswordEncoder passwordEncoder,
      WalletProperties walletProperties,
      Clock clock) {
    this.accountRepository = accountRepository;
    this.walletRepository = walletRepository;
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.commissionRecoveryRepository = commissionRecoveryRepository;
    this.auditService = auditService;
    this.actorProvider = actorProvider;
    this.passwordEncoder = passwordEncoder;
    this.walletProperties = walletProperties;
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
    auditService.log("ACCOUNT_REGISTERED", ENTITY_TYPE_USER, id.toString(), "Account registered");
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile registerCustomer(
      String fullName, String email, String phoneNumber, String rawPassword) {
    UserAccountEntity account =
        createAccountWithCredentials(
            AccountRole.CUSTOMER,
            VerificationLevel.BASIC,
            fullName,
            email,
            phoneNumber,
            rawPassword);
    actorProvider.runAsSystem(
        () -> {
          auditService.log(
              "CUSTOMER_REGISTERED",
              ENTITY_TYPE_USER,
              account.id().toString(),
              "Customer self-registered");
          return null;
        });
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountDetails provisionAccount(
      String fullName,
      String email,
      String phoneNumber,
      String rawPassword,
      AccountRole role,
      String reason) {
    actorProvider.requireRole("ADMIN");
    Objects.requireNonNull(role, "role must not be null");
    if (role == AccountRole.CUSTOMER) {
      throw new IllegalArgumentException(
          "Only AGENT, SUPPORT, and ADMIN accounts can be provisioned via admin endpoint");
    }
    String normalizedReason = requireNonBlank(reason, "reason");
    UserAccountEntity account =
        createAccountWithCredentials(
            role, VerificationLevel.VERIFIED, fullName, email, phoneNumber, rawPassword);
    auditService.log(
        "ACCOUNT_PROVISIONED", ENTITY_TYPE_USER, account.id().toString(), normalizedReason);
    return account.toAccountDetails();
  }

  @Override
  @Transactional
  public Optional<AccountProfile> bootstrapAdmin(
      String fullName, String email, String phoneNumber, String rawPassword) {
    if (accountRepository.existsByRoleAndEmailIsNotNullAndPasswordHashIsNotNull(
        AccountRole.ADMIN)) {
      return Optional.empty();
    }
    UserAccountEntity account =
        createAccountWithCredentials(
            AccountRole.ADMIN,
            VerificationLevel.VERIFIED,
            fullName,
            email,
            phoneNumber,
            rawPassword);
    actorProvider.runAsSystem(
        () -> {
          auditService.log(
              "ADMIN_BOOTSTRAPPED",
              ENTITY_TYPE_USER,
              account.id().toString(),
              "Default admin bootstrapped on startup");
          return null;
        });
    return Optional.of(account.toProfile());
  }

  private UserAccountEntity createAccountWithCredentials(
      AccountRole role,
      VerificationLevel verificationLevel,
      String fullName,
      String email,
      String phoneNumber,
      String rawPassword) {
    String normalizedName = requireNonBlank(fullName, "fullName");
    String normalizedEmail = requireNonBlank(email, "email").toLowerCase(Locale.ROOT);
    if (!isValidEmail(normalizedEmail)) {
      throw new IllegalArgumentException("email must be a valid email address");
    }
    String normalizedPhone = requireNonBlank(phoneNumber, "phoneNumber");
    String validatedPassword = requireNonBlank(rawPassword, "password");

    if (accountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
      throw new DuplicateAccountException("Email already registered");
    }
    if (accountRepository.existsByPhoneNumber(normalizedPhone)) {
      throw new DuplicateAccountException("Phone number already registered");
    }

    UUID id = UUID.randomUUID();
    String passwordHash = passwordEncoder.encode(validatedPassword);
    UserAccountEntity account =
        accountRepository.save(
            UserAccountEntity.createWithCredentials(
                id,
                role,
                verificationLevel,
                new UserAccountEntity.Credentials(
                    normalizedName, normalizedEmail, normalizedPhone, passwordHash),
                Instant.now(clock)));
    walletRepository.save(WalletEntity.create(UUID.randomUUID(), id, clock));
    return account;
  }

  @Override
  @Transactional(readOnly = true)
  public AccountProfile authenticate(String email, String rawPassword) {
    if (email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
      throw new InvalidCredentialsException();
    }
    String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
    UserAccountEntity account =
        accountRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(InvalidCredentialsException::new);
    if (!account.matchesPassword(rawPassword, passwordEncoder) || !account.toProfile().active()) {
      throw new InvalidCredentialsException();
    }
    return account.toProfile();
  }

  private static boolean isValidEmail(String email) {
    for (int i = 0; i < email.length(); i++) {
      if (Character.isWhitespace(email.charAt(i))) {
        return false;
      }
    }
    int atIndex = email.indexOf('@');
    if (atIndex <= 0 || atIndex != email.lastIndexOf('@')) {
      return false;
    }
    String domain = email.substring(atIndex + 1);
    int dotIndex = domain.indexOf('.');
    return dotIndex > 0 && !domain.endsWith(".") && !domain.contains("..");
  }

  private static String requireNonBlank(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
    return trimmed;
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
  public AccountDetails getAccountDetails(UUID userId) {
    return accountRepository
        .findById(userId)
        .orElseThrow(() -> new NoSuchElementException(ACCOUNT_NOT_FOUND + userId))
        .toAccountDetails();
  }

  @Override
  @Transactional(readOnly = true)
  public Page<AccountDetails> searchAccounts(String query, AccountRole role, Pageable pageable) {
    String normalizedQuery = query == null ? "" : query.trim();
    return accountRepository
        .searchAccounts(normalizedQuery, role, pageable)
        .map(UserAccountEntity::toAccountDetails);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findAccountIdsMatching(String query) {
    String normalizedQuery = query == null ? "" : query.trim();
    if (normalizedQuery.isEmpty()) {
      return List.of();
    }
    return accountRepository.findAccountIdsMatching(normalizedQuery, PageRequest.of(0, 200));
  }

  @Override
  @Transactional
  public AccountProfile lockAccount(UUID userId) {
    return lockAccountEntity(userId).toProfile();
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
  @Transactional(readOnly = true)
  public List<LedgerEntry> getLedgerHistory(UUID userId) {
    WalletEntity wallet =
        walletRepository
            .findByUserId(userId)
            .orElseThrow(() -> new NoSuchElementException(WALLET_NOT_FOUND + userId));
    return ledgerEntryRepository.findByWalletIdOrderByCreatedAtAscIdAsc(wallet.id()).stream()
        .map(LedgerEntryEntity::toDomain)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Page<LedgerEntry> getLedgerHistory(
      UUID userId, LedgerEntryType type, String query, Pageable pageable) {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(pageable, "pageable must not be null");
    WalletEntity wallet =
        walletRepository
            .findByUserId(userId)
            .orElseThrow(() -> new NoSuchElementException(WALLET_NOT_FOUND + userId));
    Pageable effectivePageable =
        pageable.getSort().isSorted()
            ? pageable
            : PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.ASC, "createdAt", "id"));
    String normalizedQuery = query == null ? "" : query.trim();
    Page<LedgerEntryEntity> page;
    if (!normalizedQuery.isEmpty()) {
      page =
          ledgerEntryRepository.searchByWalletId(
              wallet.id(), type, normalizedQuery, effectivePageable);
    } else {
      page =
          type == null
              ? ledgerEntryRepository.findByWalletId(wallet.id(), effectivePageable)
              : ledgerEntryRepository.findByWalletIdAndType(wallet.id(), type, effectivePageable);
    }
    return page.map(LedgerEntryEntity::toDomain);
  }

  @Override
  @Transactional
  public LedgerEntry creditTopUp(UUID userId, BigDecimal amount, String reference, String reason) {
    requireActiveAccount(userId);
    return move(
        userId,
        reference,
        "WALLET_TOP_UP",
        ENTITY_TYPE_WALLET,
        reason,
        wallet ->
            wallet.credit(LedgerEntryType.TOP_UP, amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry topUp(
      UUID targetUserId, BigDecimal amount, TopUpMethod method, String idempotencyKey) {
    Objects.requireNonNull(method, "method must not be null");
    String normalizedKey = requireNonBlank(idempotencyKey, "idempotencyKey");
    validateTopUpAmount(amount);

    UUID actorId = actorProvider.requireActorId();
    AccountProfile actor =
        accountRepository
            .findById(actorId)
            .orElseThrow(() -> new AccessDeniedException("Authenticated actor account not found"))
            .toProfile();
    if (!actor.active()) {
      throw new IllegalStateException("Authenticated actor account is inactive");
    }

    UUID resolvedTargetUserId = resolveTopUpTarget(actor, targetUserId, method);
    AccountProfile target = lockAccountEntity(resolvedTargetUserId).toProfile();
    if (actor.role() == AccountRole.AGENT && target.role() != AccountRole.CUSTOMER) {
      throw new IllegalArgumentException("Agent top-up target must be a CUSTOMER account");
    }
    if (!target.active()) {
      throw new IllegalStateException("Account is inactive: " + resolvedTargetUserId);
    }

    WalletEntity wallet = lockWallet(resolvedTargetUserId);
    String reference = deriveTopUpReference(actorId, normalizedKey);
    String reason = topUpReason(method);

    Optional<LedgerEntryEntity> existingSameWallet =
        ledgerEntryRepository.findByWalletIdAndPaymentReferenceAndType(
            wallet.id(), reference, LedgerEntryType.TOP_UP);
    if (existingSameWallet.isPresent()) {
      LedgerEntry existing = existingSameWallet.get().toDomain();
      if (matchesTopUp(existing, amount, method)) {
        return existing;
      }
      throw new IllegalStateException(
          "Idempotency key already used with different top-up parameters");
    }

    if (!ledgerEntryRepository.findByPaymentReferenceOrderByCreatedAtAsc(reference).isEmpty()) {
      throw new IllegalStateException(
          "Idempotency key already used for a different target account");
    }

    return applyTopUp(wallet, amount, reference, reason);
  }

  private LedgerEntry applyTopUp(
      WalletEntity entity, BigDecimal amount, String reference, String reason) {
    Wallet wallet = entity.toDomain();
    LedgerEntry movement =
        wallet.credit(LedgerEntryType.TOP_UP, amount, reference, reason, Instant.now(clock));
    persistMovement(entity, wallet, movement);
    auditService.log("WALLET_TOP_UP", ENTITY_TYPE_WALLET, reference, reason);
    return movement;
  }

  private void validateTopUpAmount(BigDecimal amount) {
    if (amount == null || amount.signum() <= 0) {
      throw new IllegalArgumentException("Top-up amount must be positive");
    }
    if (amount.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException("Top-up amount must have at most 2 decimal places");
    }
    if (amount.compareTo(walletProperties.minTopUpAmount()) < 0
        || amount.compareTo(walletProperties.maxTopUpAmount()) > 0) {
      throw new IllegalArgumentException(
          "Top-up amount must be between "
              + walletProperties.minTopUpAmount()
              + " and "
              + walletProperties.maxTopUpAmount());
    }
  }

  private static UUID resolveTopUpTarget(
      AccountProfile actor, UUID targetUserId, TopUpMethod method) {
    if (actor.role() == AccountRole.CUSTOMER) {
      if (method != TopUpMethod.CARD_SIMULATED) {
        throw new AccessDeniedException("Customers may only top up using CARD_SIMULATED");
      }
      if (targetUserId != null && !targetUserId.equals(actor.id())) {
        throw new AccessDeniedException("Customers can only top up their own wallet");
      }
      return actor.id();
    }
    if (actor.role() == AccountRole.AGENT) {
      if (method != TopUpMethod.AGENT_CASH) {
        throw new AccessDeniedException("Agents may only top up using AGENT_CASH");
      }
      if (targetUserId == null) {
        throw new IllegalArgumentException("targetUserId is required for AGENT_CASH top-ups");
      }
      return targetUserId;
    }
    throw new AccessDeniedException("Only customers and agents may perform wallet top-ups");
  }

  private static String topUpReason(TopUpMethod method) {
    return "Wallet top-up via " + method.name();
  }

  private static boolean matchesTopUp(LedgerEntry existing, BigDecimal amount, TopUpMethod method) {
    return existing.amount().compareTo(amount) == 0
        && topUpReason(method).equals(existing.reason());
  }

  private static String deriveTopUpReference(UUID actorId, String idempotencyKey) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      String scopedKey = actorId + ":" + idempotencyKey;
      byte[] hash = digest.digest(scopedKey.getBytes(StandardCharsets.UTF_8));
      return "TOPUP:" + HexFormat.of().formatHex(hash).substring(0, 58);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }

  @Override
  @Transactional
  public LedgerEntry creditRefund(UUID userId, BigDecimal amount, String reference, String reason) {
    return move(
        userId,
        reference,
        "WALLET_REFUND_CREDITED",
        ENTITY_TYPE_PAYMENT,
        reason,
        wallet ->
            wallet.credit(LedgerEntryType.REFUND, amount, reference, reason, Instant.now(clock)));
  }

  @Override
  @Transactional
  public LedgerEntry placeHold(UUID userId, BigDecimal amount, String reference, String reason) {
    requireActiveAccount(userId);
    WalletEntity entity = lockWallet(userId);
    requireNoExistingMovement(entity.id(), reference, LedgerEntryType.HOLD, "Hold already exists");
    Wallet wallet = entity.toDomain();
    LedgerEntry movement = wallet.hold(amount, reference, reason, Instant.now(clock));
    persistMovement(entity, wallet, movement);
    auditService.log("PAYMENT_HOLD_PLACED", ENTITY_TYPE_PAYMENT, reference, reason);
    return movement;
  }

  @Override
  @Transactional
  public boolean tryPlaceHold(UUID userId, BigDecimal amount, String reference, String reason) {
    requireActiveAccountCached(userId);
    WalletEntity entity = lockWallet(userId);
    requireNoExistingMovement(entity.id(), reference, LedgerEntryType.HOLD, "Hold already exists");
    Wallet wallet = entity.toDomain();
    LedgerEntry movement;
    try {
      movement = wallet.hold(amount, reference, reason, Instant.now(clock));
    } catch (InsufficientFundsException _) {
      return false;
    }
    persistMovement(entity, wallet, movement);
    auditService.log("PAYMENT_HOLD_PLACED", ENTITY_TYPE_PAYMENT, reference, reason);
    return true;
  }

  @Override
  @Transactional
  public LedgerEntry releaseHold(UUID userId, BigDecimal amount, String reference, String reason) {
    WalletEntity entity = lockWallet(userId);
    requireHoldForSettlement(entity.id(), reference, amount);
    Wallet wallet = entity.toDomain();
    LedgerEntry movement = wallet.release(amount, reference, reason, Instant.now(clock));
    persistMovement(entity, wallet, movement);
    auditService.log("PAYMENT_HOLD_RELEASED", ENTITY_TYPE_PAYMENT, reference, reason);
    return movement;
  }

  @Override
  @Transactional
  public LedgerEntry captureHold(UUID userId, BigDecimal amount, String reference, String reason) {
    WalletEntity entity = lockWallet(userId);
    requireHoldForSettlement(entity.id(), reference, amount);
    Wallet wallet = entity.toDomain();
    LedgerEntry movement = wallet.capture(amount, reference, reason, Instant.now(clock));
    persistMovement(entity, wallet, movement);
    auditService.log("PAYMENT_FUNDS_CAPTURED", ENTITY_TYPE_PAYMENT, reference, reason);
    return movement;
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
    auditService.log("FEE_REVENUE_RECORDED", ENTITY_TYPE_PAYMENT, reference, reason);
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
    auditService.log("FEE_REVENUE_REVERSED", ENTITY_TYPE_PAYMENT, reference, reason);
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
      applyMovement(
          agentId,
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
    auditService.log("AGENT_COMMISSION_RECOGNIZED", ENTITY_TYPE_PAYMENT, reference, reason);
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
    auditService.log("AGENT_COMMISSION_REVERSED", ENTITY_TYPE_PAYMENT, reference, reason);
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
    if (value.precision() > MONEY_PRECISION) {
      throw new IllegalArgumentException("amount must fit NUMERIC(19,2)");
    }
    return value;
  }

  @Override
  @Transactional
  public AccountProfile setManualBlock(UUID userId, boolean blocked, String reason) {
    actorProvider.requireRole("SUPPORT");
    UserAccountEntity account = lockAccountEntity(userId);
    account.setManualBlock(blocked);
    accountRepository.save(account);
    auditService.log(
        blocked ? "ACCOUNT_MANUALLY_BLOCKED" : "ACCOUNT_MANUALLY_UNBLOCKED",
        ENTITY_TYPE_USER,
        userId.toString(),
        reason);
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile blockForVelocity(UUID userId, Instant blockedUntil, String reason) {
    Objects.requireNonNull(blockedUntil, "blockedUntil must not be null");
    UserAccountEntity account = lockAccountEntity(userId);
    account.blockUntil(blockedUntil);
    accountRepository.save(account);
    auditService.log("ACCOUNT_VELOCITY_BLOCKED", ENTITY_TYPE_USER, userId.toString(), reason);
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile activateAccount(UUID userId, String reason) {
    requireSupportOrAdmin();
    UserAccountEntity account = lockAccountEntity(userId);
    account.activate();
    accountRepository.save(account);
    auditService.log("ACCOUNT_ACTIVATED", ENTITY_TYPE_USER, userId.toString(), reason);
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile deactivateAccount(UUID userId, String reason) {
    requireSupportOrAdmin();
    UserAccountEntity account = lockAccountEntity(userId);
    account.deactivate();
    accountRepository.save(account);
    auditService.log("ACCOUNT_DEACTIVATED", ENTITY_TYPE_USER, userId.toString(), reason);
    return account.toProfile();
  }

  @Override
  @Transactional
  public AccountProfile upgradeVerification(UUID userId, String reason) {
    requireSupportOrAdmin();
    UserAccountEntity account = lockAccountEntity(userId);
    account.upgradeVerification();
    accountRepository.save(account);
    auditService.log("ACCOUNT_VERIFICATION_UPGRADED", ENTITY_TYPE_USER, userId.toString(), reason);
    return account.toProfile();
  }

  private void requireSupportOrAdmin() {
    try {
      actorProvider.requireRole("SUPPORT");
    } catch (AccessDeniedException _) {
      actorProvider.requireRole("ADMIN");
    }
  }

  @Transactional(readOnly = true)
  public List<LedgerEntry> getEntriesForPaymentReference(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference must not be blank");
    }
    return ledgerEntryRepository
        .findByPaymentReferenceOrderByCreatedAtAsc(paymentReference)
        .stream()
        .map(LedgerEntryEntity::toDomain)
        .toList();
  }

  private LedgerEntry move(
      UUID userId,
      String reference,
      String action,
      String entityType,
      String reason,
      Function<Wallet, LedgerEntry> operation) {
    LedgerEntry movement = applyMovement(userId, operation);
    auditService.log(action, entityType, reference, reason);
    return movement;
  }

  private LedgerEntry applyMovement(UUID userId, Function<Wallet, LedgerEntry> operation) {
    WalletEntity entity = lockWallet(userId);
    Wallet wallet = entity.toDomain();
    LedgerEntry movement = operation.apply(wallet);
    persistMovement(entity, wallet, movement);
    return movement;
  }

  private void persistMovement(WalletEntity entity, Wallet wallet, LedgerEntry movement) {
    entity.apply(wallet, clock);
    walletRepository.save(entity);
    ledgerEntryRepository.save(LedgerEntryEntity.from(movement));
  }

  private UserAccountEntity lockAccountEntity(UUID userId) {
    return accountRepository
        .findByIdForUpdate(userId)
        .orElseThrow(() -> new NoSuchElementException(ACCOUNT_NOT_FOUND + userId));
  }

  private AccountProfile getAccountForUpdate(UUID userId) {
    return lockAccountEntity(userId).toProfile();
  }

  private void requireActiveAccount(UUID userId) {
    if (!lockAccountEntity(userId).toProfile().active()) {
      throw new IllegalStateException("Account is inactive: " + userId);
    }
  }

  private void requireActiveAccountCached(UUID userId) {
    UserAccountEntity account =
        accountRepository
            .findById(userId)
            .orElseThrow(() -> new NoSuchElementException(ACCOUNT_NOT_FOUND + userId));
    if (!account.toProfile().active()) {
      throw new IllegalStateException("Account is inactive: " + userId);
    }
  }

  private WalletEntity lockWallet(UUID userId) {
    return walletRepository
        .findByUserIdForUpdate(userId)
        .orElseThrow(() -> new NoSuchElementException(WALLET_NOT_FOUND + userId));
  }

  private void requireHoldForSettlement(UUID walletId, String reference, BigDecimal amount) {
    Objects.requireNonNull(amount, "amount must not be null");
    List<LedgerEntryEntity> entries =
        ledgerEntryRepository.findByWalletIdAndPaymentReference(walletId, reference);
    LedgerEntryEntity hold = null;
    for (LedgerEntryEntity entry : entries) {
      if (entry.type() == LedgerEntryType.HOLD) {
        hold = entry;
      } else if (entry.type() == LedgerEntryType.RELEASE) {
        throw new IllegalStateException(
            "Hold already released" + PAYMENT_REFERENCE_SUFFIX + reference);
      } else if (entry.type() == LedgerEntryType.CAPTURE) {
        throw new IllegalStateException(
            "Hold already captured" + PAYMENT_REFERENCE_SUFFIX + reference);
      }
    }
    if (hold == null) {
      throw new IllegalStateException("Hold not found" + PAYMENT_REFERENCE_SUFFIX + reference);
    }
    if (hold.amount().compareTo(amount) != 0) {
      throw new IllegalArgumentException(
          "Settlement amount does not match original hold" + PAYMENT_REFERENCE_SUFFIX + reference);
    }
  }

  private void requireNoExistingMovement(
      UUID walletId, String reference, LedgerEntryType type, String message) {
    if (ledgerEntryRepository.existsByWalletIdAndPaymentReferenceAndType(
        walletId, reference, type)) {
      throw new IllegalStateException(message + PAYMENT_REFERENCE_SUFFIX + reference);
    }
  }
}
