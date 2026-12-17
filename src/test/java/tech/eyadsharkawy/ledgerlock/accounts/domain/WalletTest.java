package tech.eyadsharkawy.ledgerlock.accounts.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WalletTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

  @Test
  void recordsTopUpHoldCaptureAndRefundAsAppendOnlyMovements() {
    Wallet wallet = new Wallet(UUID.randomUUID());

    wallet.credit(
        LedgerEntryType.TOP_UP, new BigDecimal("100.00"), "TOPUP-0", "Opening top-up", NOW);
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("25.00"), "TOPUP-1", "Cash deposit", NOW);
    wallet.hold(new BigDecimal("40.00"), "PAY-1", "Payment hold", NOW);
    wallet.capture(new BigDecimal("40.00"), "PAY-1", "Biller confirmed", NOW);
    wallet.credit(LedgerEntryType.REFUND, new BigDecimal("10.00"), "PAY-2", "Refund", NOW);

    assertEquals(new BigDecimal("95.00"), wallet.availableBalance());
    assertEquals(new BigDecimal("0.00"), wallet.heldBalance());
    assertEquals(5, wallet.entries().size());
    assertEquals(LedgerEntryType.TOP_UP, wallet.entries().getFirst().type());
    List<LedgerEntry> entries = wallet.entries();
    assertThrows(UnsupportedOperationException.class, entries::clear);
  }

  @Test
  void releasesHeldFundsAndRejectsInsufficientOrDuplicateMovements() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("50.00"), "TOPUP-1", "Deposit", NOW);
    wallet.hold(new BigDecimal("30.00"), "PAY-1", "Payment hold", NOW);

    wallet.release(new BigDecimal("30.00"), "PAY-1", "Biller refused", NOW);

    assertEquals(new BigDecimal("50.00"), wallet.availableBalance());
    assertEquals(new BigDecimal("0.00"), wallet.heldBalance());
    BigDecimal overBalance = new BigDecimal("51.00");
    assertThrows(
        InsufficientFundsException.class,
        () -> wallet.hold(overBalance, "PAY-2", "Insufficient", NOW));
    BigDecimal zeroAmount = new BigDecimal("0.00");
    assertThrows(
        IllegalArgumentException.class, () -> wallet.hold(zeroAmount, "PAY-3", "Invalid", NOW));
  }

  @Test
  void commissionReversalDoesNotCreateNegativeBalance() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    wallet.credit(
        LedgerEntryType.AGENT_COMMISSION, new BigDecimal("0.25"), "PAY-0", "Paid commission", NOW);

    BigDecimal recovered = wallet.reverseCommission(new BigDecimal("1.00"), "PAY-1", "Refund", NOW);

    assertEquals(new BigDecimal("0.25"), recovered);
    assertEquals(new BigDecimal("0.00"), wallet.availableBalance());
    assertEquals(LedgerEntryType.COMMISSION_REVERSAL, wallet.entries().getLast().type());
    assertEquals(new BigDecimal("0.25"), wallet.entries().getLast().amount());
  }

  @Test
  void rejectsSubCentAmountsThatRoundToZero() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    BigDecimal subCent = new BigDecimal("0.001");
    UUID walletId = wallet.id();
    UUID entryId = UUID.randomUUID();
    BigDecimal zero = BigDecimal.ZERO.setScale(2);

    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.credit(LedgerEntryType.TOP_UP, subCent, "TOPUP-TINY", "Too small", NOW));
    assertThrows(
        IllegalArgumentException.class, () -> wallet.hold(subCent, "PAY-TINY", "Too small", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new LedgerEntry(
                entryId,
                walletId,
                null,
                LedgerEntryType.TOP_UP,
                subCent,
                "PAY-TINY",
                "Too small",
                zero,
                zero,
                NOW));
  }

  @Test
  void invalidMovementMetadataDoesNotChangeWalletBalancesOrHistory() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("10.00"), "TOPUP-VALID", "Deposit", NOW);
    WalletSnapshotState before = state(wallet);
    BigDecimal two = new BigDecimal("2.00");

    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.credit(LedgerEntryType.REFUND, BigDecimal.ONE, " ", "Refund", NOW));
    assertThrows(IllegalArgumentException.class, () -> wallet.hold(two, "PAY-INVALID", " ", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.reverseCommission(BigDecimal.ONE, " ", "Refund", NOW));

    assertEquals(before, state(wallet));

    wallet.hold(two, "PAY-VALID-HOLD", "Reserve", NOW);
    WalletSnapshotState afterHold = state(wallet);
    assertThrows(IllegalArgumentException.class, () -> wallet.release(two, " ", "Release", NOW));
    assertThrows(
        IllegalArgumentException.class, () -> wallet.capture(two, "PAY-INVALID", " ", NOW));

    assertEquals(afterHold, state(wallet));
  }

  @Test
  void enforcesNumericNineteenTwoForAmountsAndResultingBalances() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    BigDecimal maximum = new BigDecimal("99999999999999999.99");
    BigDecimal overflow = new BigDecimal("100000000000000000.00");
    BigDecimal oneCent = new BigDecimal("0.01");
    UUID restoreWalletId = UUID.randomUUID();
    wallet.credit(LedgerEntryType.TOP_UP, maximum, "TOPUP-MAX", "Maximum balance", NOW);
    WalletSnapshotState atMaximum = state(wallet);

    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.credit(LedgerEntryType.TOP_UP, oneCent, "TOPUP-OVER", "Overflow", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> Wallet.restore(restoreWalletId, overflow, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            LedgerEntry.systemAccount(
                "PLATFORM_FEE_REVENUE",
                LedgerEntryType.FEE_REVENUE,
                overflow,
                "PAY-OVER",
                "Overflow posting",
                NOW));

    assertEquals(atMaximum, state(wallet));
  }

  @Test
  void rejectsLedgerMovementTypesThatDoNotMatchTheirAccountKind() {
    UUID entryId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
    BigDecimal amount = new BigDecimal("1.00");
    BigDecimal balance = BigDecimal.ZERO.setScale(2);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            new LedgerEntry(
                entryId,
                walletId,
                null,
                LedgerEntryType.FEE_REVENUE,
                amount,
                "PAY-INVALID-TYPE",
                "Fee revenue cannot post to a wallet",
                balance,
                balance,
                NOW));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            LedgerEntry.systemAccount(
                "PLATFORM_FEE_REVENUE",
                LedgerEntryType.TOP_UP,
                amount,
                "PAY-INVALID-TYPE",
                "Top-ups require a wallet account",
                NOW));
  }

  private static WalletSnapshotState state(Wallet wallet) {
    return new WalletSnapshotState(
        wallet.availableBalance(), wallet.heldBalance(), wallet.entries().size());
  }

  private record WalletSnapshotState(
      BigDecimal availableBalance, BigDecimal heldBalance, int movementCount) {}
}
