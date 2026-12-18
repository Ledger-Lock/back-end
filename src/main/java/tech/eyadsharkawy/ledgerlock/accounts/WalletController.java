package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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
@Tag(
    name = "Wallet",
    description =
        "Query wallet balances, inspect immutable ledger history, and execute idempotent top-ups.")
class WalletController {

  private static final String ROLE_SUPPORT = "SUPPORT";
  private static final String ROLE_ADMIN = "ADMIN";
  private static final String MEDIA_JSON = "application/json";
  private static final String DESC_UNAUTHORIZED = "Authentication required";
  private static final String DESC_FORBIDDEN =
      "Authenticated actor lacks required role or ownership";
  private static final String DESC_WALLET_NOT_FOUND = "Wallet not found for target user";
  private static final String DESC_INVALID_QUERY = "Invalid pagination, sort, or query parameters";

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
  @Operation(
      summary = "Get current user wallet",
      description =
          "Returns the authenticated user's wallet currency, available balance, and held balance.")
  @ApiResponse(responseCode = "200", description = "Wallet balance retrieved")
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_WALLET_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Wallet not found\"}")))
  WalletResponse myWallet() {
    UUID actorId = actorProvider.requireActorId();
    return loadWallet(actorId);
  }

  @GetMapping("/me/transactions")
  @Operation(
      summary = "List current user ledger transactions",
      description =
          "Returns paginated immutable ledger entries for the authenticated user's wallet,"
              + " optionally filtered by movement type.")
  @ApiResponse(responseCode = "200", description = "Wallet ledger transactions retrieved")
  @ApiResponse(
      responseCode = "400",
      description = DESC_INVALID_QUERY,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_WALLET_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Wallet not found\"}")))
  WalletTransactionsResponse myTransactions(
      @Parameter(description = "Zero-based page index", example = "0")
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(
              description = "Page size (defaults to configured wallet page size)",
              example = "20")
          @RequestParam(required = false)
          Integer size,
      @Parameter(description = "Optional ledger movement type filter")
          @RequestParam(required = false)
          LedgerEntryType type,
      @Parameter(description = "Optional substring search matching paymentReference or reason")
          @RequestParam(required = false)
          String query,
      @Parameter(description = "Sort direction by createdAt (asc or desc)", example = "asc")
          @RequestParam(defaultValue = "asc")
          String sort) {
    UUID actorId = actorProvider.requireActorId();
    return loadTransactions(actorId, page, size, type, query, sort);
  }

  @GetMapping("/{userId}")
  @Operation(
      summary = "Get wallet by user ID",
      description =
          "Returns wallet balances for the specified user (accessible by the owner, SUPPORT, or"
              + " ADMIN).")
  @ApiResponse(responseCode = "200", description = "Wallet balance retrieved")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid userId UUID format",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema =
                  @Schema(type = "object", example = "{\"error\":\"Invalid parameter: userId\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_WALLET_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Wallet not found\"}")))
  WalletResponse userWallet(
      @Parameter(description = "Target user UUID") @PathVariable UUID userId) {
    actorProvider.requireActorOrRole(userId, ROLE_SUPPORT, ROLE_ADMIN);
    return loadWallet(userId);
  }

  @GetMapping("/{userId}/transactions")
  @Operation(
      summary = "List wallet transactions by user ID",
      description =
          "Returns paginated immutable ledger entries for a user's wallet (accessible by the"
              + " owner, SUPPORT, or ADMIN).")
  @ApiResponse(responseCode = "200", description = "Wallet ledger transactions retrieved")
  @ApiResponse(
      responseCode = "400",
      description = DESC_INVALID_QUERY,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_WALLET_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Wallet not found\"}")))
  WalletTransactionsResponse userTransactions(
      @Parameter(description = "Target user UUID") @PathVariable UUID userId,
      @Parameter(description = "Zero-based page index", example = "0")
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(
              description = "Page size (defaults to configured wallet page size)",
              example = "20")
          @RequestParam(required = false)
          Integer size,
      @Parameter(description = "Optional ledger movement type filter")
          @RequestParam(required = false)
          LedgerEntryType type,
      @Parameter(description = "Optional substring search matching paymentReference or reason")
          @RequestParam(required = false)
          String query,
      @Parameter(description = "Sort direction by createdAt (asc or desc)", example = "asc")
          @RequestParam(defaultValue = "asc")
          String sort) {
    actorProvider.requireActorOrRole(userId, ROLE_SUPPORT, ROLE_ADMIN);
    return loadTransactions(userId, page, size, type, query, sort);
  }

  @PostMapping("/top-ups")
  @Operation(
      summary = "Top up wallet balance",
      description =
          "Idempotently credits an active wallet by appending an immutable TOP_UP ledger entry"
              + " (CARD_SIMULATED for customers, AGENT_CASH for agents).")
  @ApiResponse(responseCode = "200", description = "Top-up credited or idempotently replayed")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid top-up amount, scale, or missing targetUserId for agent top-up",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema =
                  @Schema(
                      type = "object",
                      example = "{\"error\":\"Top-up amount must be positive\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = "Actor role cannot use the requested top-up method or target wallet",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_WALLET_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Wallet not found\"}")))
  @ApiResponse(
      responseCode = "409",
      description = "Idempotency key reused with different parameters or inactive account",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema =
                  @Schema(
                      type = "object",
                      example =
                          "{\"error\":\"Idempotency key already used with different top-up"
                              + " parameters\"}")))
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
      UUID userId, int page, Integer size, LedgerEntryType type, String query, String sort) {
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
    Page<LedgerEntry> result = accountsService.getLedgerHistory(userId, type, query, pageable);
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

  @Schema(description = "Current wallet balances for a user account.")
  record WalletResponse(
      @Schema(description = "Wallet UUID") UUID walletId,
      @Schema(description = "ISO currency code", example = "EGP") String currency,
      @Schema(description = "Available spendable balance in EGP", example = "450.00")
          BigDecimal availableBalance,
      @Schema(description = "Funds currently held for in-flight payments in EGP", example = "50.00")
          BigDecimal heldBalance) {}

  @Schema(description = "Immutable ledger movement entry.")
  record LedgerEntryResponse(
      @Schema(description = "Ledger entry UUID") UUID id,
      @Schema(description = "Ledger movement type") LedgerEntryType type,
      @Schema(description = "Movement amount in EGP", example = "100.00") BigDecimal amount,
      @Schema(description = "Associated payment or top-up reference", example = "TOPUP:9f86d081...")
          String paymentReference,
      @Schema(
              description = "Human-readable posting reason",
              example = "Wallet top-up via CARD_SIMULATED")
          String reason,
      @Schema(description = "Wallet available balance after this movement", example = "550.00")
          BigDecimal availableAfter,
      @Schema(description = "Wallet held balance after this movement", example = "0.00")
          BigDecimal heldAfter,
      @Schema(description = "UTC timestamp when the ledger entry was recorded") Instant createdAt) {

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

  @Schema(description = "Idempotent wallet top-up request payload.")
  record TopUpRequest(
      @Schema(description = "Top-up amount in EGP (scale <= 2)", example = "250.00") @NotNull BigDecimal amount,
      @Schema(description = "Funding method", example = "CARD_SIMULATED") @NotNull TopUpMethod method,
      @Schema(description = "Client-generated idempotency key", example = "topup-20261217-001")
          @NotBlank @Size(max = 128) String idempotencyKey,
      @Schema(description = "Target customer UUID (required for AGENT_CASH top-ups)")
          UUID targetUserId) {}

  @Schema(description = "Paginated wallet ledger transaction history.")
  record WalletTransactionsResponse(
      @Schema(description = "Ledger entries for the requested page")
          List<LedgerEntryResponse> items,
      @Schema(description = "Zero-based current page index", example = "0") int page,
      @Schema(description = "Requested page size", example = "20") int size,
      @Schema(description = "Total matching ledger entries", example = "42") long totalElements,
      @Schema(description = "Total available pages", example = "3") int totalPages) {}
}
