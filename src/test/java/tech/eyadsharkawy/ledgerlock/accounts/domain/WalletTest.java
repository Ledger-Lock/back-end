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
}
