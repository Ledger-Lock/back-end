package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallet")
class WalletController {

  private static final String ROLE_SUPPORT = "SUPPORT";
  private static final String ROLE_ADMIN = "ADMIN";

  private final AccountsService accountsService;
  private final SecurityActorProvider actorProvider;
  private final WalletProperties walletProperties;

  WalletController(
      AccountsService accountsService,
      SecurityActorProvider actorProvider,
      WalletProperties walletProperties) {
    this.accountsService = accountsService;
    this.actorProvider = actorProvider;
    this.walletProperties = walletProperties;
  }

  @GetMapping("/me")
  WalletResponse myWallet() {
    UUID actorId = actorProvider.requireActorId();
    return loadWallet(actorId);
  }

  @GetMapping("/me/transactions")
  WalletTransactionsResponse myTransactions(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(required = false) Integer size,
      @RequestParam(required = false) LedgerEntryType type,
      @RequestParam(defaultValue = "asc") String sort) {
    UUID actorId = actorProvider.requireActorId();
    return loadTransactions(actorId, page, size, type, sort);
  }

  @GetMapping("/{userId}")
  WalletResponse userWallet(@PathVariable UUID userId) {
    actorProvider.requireActorOrRole(userId, ROLE_SUPPORT, ROLE_ADMIN);
    return loadWallet(userId);
  }

  @GetMapping("/{userId}/transactions")
  WalletTransactionsResponse userTransactions(
      @PathVariable UUID userId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(required = false) Integer size,
      @RequestParam(required = false) LedgerEntryType type,
      @RequestParam(defaultValue = "asc") String sort) {
    actorProvider.requireActorOrRole(userId, ROLE_SUPPORT, ROLE_ADMIN);
    return loadTransactions(userId, page, size, type, sort);
  }

  @PostMapping("/top-ups")
  LedgerEntryResponse topUp(@Valid @RequestBody TopUpRequest request) {
    try {
      LedgerEntry entry =
          accountsService.topUp(
              request.targetUserId(), request.amount(), request.method(), request.idempotencyKey());
      return LedgerEntryResponse.from(entry);
    } catch (DataIntegrityViolationException ex) {
      String message = ex.getMostSpecificCause().getMessage();
      if (message != null
          && (message.contains("uq_ledger_payment_movement")
              || message.contains("uq_ledger_topup_reference"))) {
        LedgerEntry entry =
            accountsService.topUp(
                request.targetUserId(),
                request.amount(),
                request.method(),
                request.idempotencyKey());
        return LedgerEntryResponse.from(entry);
      }
      throw ex;
    }
  }

  private WalletResponse loadWallet(UUID userId) {
    WalletSnapshot snapshot = accountsService.getWallet(userId);
    return new WalletResponse(
        snapshot.id(), snapshot.currency(), snapshot.availableBalance(), snapshot.heldBalance());
  }

  private WalletTransactionsResponse loadTransactions(
      UUID userId, int page, Integer size, LedgerEntryType type, String sort) {
    if (page < 0) {
      throw new IllegalArgumentException("page must be >= 0");
    }
    int effectiveSize = size == null ? walletProperties.defaultPageSize() : size;
    if (effectiveSize < 1 || effectiveSize > walletProperties.maxPageSize()) {
      throw new IllegalArgumentException(
          "size must be between 1 and " + walletProperties.maxPageSize());
    }
    Sort.Direction direction = parseSortDirection(sort);
    Pageable pageable = PageRequest.of(page, effectiveSize, Sort.by(direction, "createdAt", "id"));
    Page<LedgerEntry> result = accountsService.getLedgerHistory(userId, type, pageable);
    List<LedgerEntryResponse> items =
        result.getContent().stream().map(LedgerEntryResponse::from).toList();
    return new WalletTransactionsResponse(
        items,
        result.getNumber(),
        result.getSize(),
        result.getTotalElements(),
        result.getTotalPages());
  }

  private static Sort.Direction parseSortDirection(String sort) {
    if (sort == null) {
      return Sort.Direction.ASC;
    }
    return switch (sort.trim().toLowerCase(Locale.ROOT)) {
      case "asc" -> Sort.Direction.ASC;
      case "desc" -> Sort.Direction.DESC;
      default -> throw new IllegalArgumentException("sort must be 'asc' or 'desc'");
    };
  }

  record WalletResponse(
      UUID walletId, String currency, BigDecimal availableBalance, BigDecimal heldBalance) {}

  record LedgerEntryResponse(
      UUID id,
      LedgerEntryType type,
      BigDecimal amount,
      String paymentReference,
      String reason,
      BigDecimal availableAfter,
      BigDecimal heldAfter,
      Instant createdAt) {

    static LedgerEntryResponse from(LedgerEntry entry) {
      return new LedgerEntryResponse(
          entry.id(),
          entry.type(),
          entry.amount(),
          entry.paymentReference(),
          entry.reason(),
          entry.availableAfter(),
          entry.heldAfter(),
          entry.createdAt());
    }
  }

  record TopUpRequest(
      @NotNull BigDecimal amount,
      @NotNull TopUpMethod method,
      @NotBlank @Size(max = 128) String idempotencyKey,
      UUID targetUserId) {}

  record WalletTransactionsResponse(
      List<LedgerEntryResponse> items, int page, int size, long totalElements, int totalPages) {}
}
