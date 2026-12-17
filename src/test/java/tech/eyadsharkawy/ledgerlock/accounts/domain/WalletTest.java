package tech.eyadsharkawy.ledgerlock.accounts.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
  void validatesMonetaryAmountsForScaleZeroNegativeAndNull() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("10"), "TOPUP-INT", "Integer", NOW);
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("5.5"), "TOPUP-DEC", "One decimal", NOW);
    assertEquals(new BigDecimal("15.50"), wallet.availableBalance());

    BigDecimal extraScale = new BigDecimal("10.005");
    BigDecimal zero = BigDecimal.ZERO;
    BigDecimal negative = new BigDecimal("-1.00");

    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.credit(LedgerEntryType.TOP_UP, extraScale, "TOPUP-SCALE", "Too precise", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.hold(extraScale, "PAY-SCALE", "Too precise", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.release(zero, "PAY-ZERO", "Zero release", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.capture(negative, "PAY-NEG", "Negative capture", NOW));
    assertThrows(
        NullPointerException.class,
        () -> wallet.credit(LedgerEntryType.TOP_UP, null, "TOPUP-NULL", "Null amount", NOW));
    assertThrows(
        NullPointerException.class, () -> wallet.hold(null, "PAY-NULL", "Null amount", NOW));
  }

  @Test
  void rejectsReleaseAndCaptureExceedingHeldBalanceOrWithInvalidAmounts() {
    Wallet wallet = new Wallet(UUID.randomUUID());
    wallet.credit(LedgerEntryType.TOP_UP, new BigDecimal("50.00"), "TOPUP-1", "Deposit", NOW);
    wallet.hold(new BigDecimal("20.00"), "PAY-1", "Hold", NOW);

    BigDecimal tooMuch = new BigDecimal("20.01");
    BigDecimal zero = BigDecimal.ZERO;
    BigDecimal negative = new BigDecimal("-5.00");
    BigDecimal extraScale = new BigDecimal("1.005");

    assertThrows(
        InsufficientFundsException.class,
        () -> wallet.release(tooMuch, "PAY-1", "Exceeds held", NOW));
    assertThrows(
        InsufficientFundsException.class,
        () -> wallet.capture(tooMuch, "PAY-1", "Exceeds held", NOW));
    assertThrows(
        IllegalArgumentException.class, () -> wallet.release(zero, "PAY-1", "Zero release", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.release(negative, "PAY-1", "Negative release", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.release(extraScale, "PAY-1", "Extra scale release", NOW));
    assertThrows(
        IllegalArgumentException.class, () -> wallet.capture(zero, "PAY-1", "Zero capture", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.capture(negative, "PAY-1", "Negative capture", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> wallet.capture(extraScale, "PAY-1", "Extra scale capture", NOW));
  }

  @Test
  void handlesCommissionReversalEdgeCases() {
    Wallet emptyWallet = new Wallet(UUID.randomUUID());
    BigDecimal recoveredZero =
        emptyWallet.reverseCommission(new BigDecimal("5.00"), "PAY-0", "No funds", NOW);
    assertEquals(new BigDecimal("0.00"), recoveredZero);
    assertTrue(emptyWallet.entries().isEmpty());

    Wallet walletWithHold = new Wallet(UUID.randomUUID());
    walletWithHold.credit(
        LedgerEntryType.TOP_UP, new BigDecimal("10.00"), "TOPUP-1", "Deposit", NOW);
    walletWithHold.hold(new BigDecimal("10.00"), "PAY-H", "Held", NOW);
    BigDecimal recoveredWithOnlyHeld =
        walletWithHold.reverseCommission(new BigDecimal("5.00"), "PAY-1", "Held untouched", NOW);
    assertEquals(new BigDecimal("0.00"), recoveredWithOnlyHeld);
    assertEquals(new BigDecimal("0.00"), walletWithHold.availableBalance());
    assertEquals(new BigDecimal("10.00"), walletWithHold.heldBalance());

    BigDecimal zero = BigDecimal.ZERO;
    BigDecimal negative = new BigDecimal("-1.00");
    BigDecimal extraScale = new BigDecimal("1.005");
    assertThrows(
        IllegalArgumentException.class,
        () -> emptyWallet.reverseCommission(zero, "PAY-2", "Zero", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> emptyWallet.reverseCommission(negative, "PAY-3", "Negative", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () -> emptyWallet.reverseCommission(extraScale, "PAY-4", "Extra scale", NOW));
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
