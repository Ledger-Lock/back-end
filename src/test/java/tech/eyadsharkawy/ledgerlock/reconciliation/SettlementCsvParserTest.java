package tech.eyadsharkawy.ledgerlock.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.reconciliation.SettlementCsvParser.SettlementRow;

class SettlementCsvParserTest {

  @Test
  void parsesValidSettlementCsvAndScalesAmountsToTwoDecimals() {
    String csv =
        """
        reference,amount,status,billerTransactionId
        LL-1,100.5,SETTLED,ELC-1
        LL-2,50,FAILED,
        """;

    List<SettlementRow> rows = SettlementCsvParser.parse(csv);

    assertEquals(2, rows.size());
    assertEquals("LL-1", rows.get(0).reference());
    assertEquals(new BigDecimal("100.50"), rows.get(0).amount());
    assertEquals(SettlementRow.BillerSettlementStatus.SETTLED, rows.get(0).status());
    assertEquals("ELC-1", rows.get(0).billerTransactionId());
    assertEquals(SettlementRow.BillerSettlementStatus.FAILED, rows.get(1).status());
  }

  @Test
  void rejectsMalformedHeadersInvalidAmountsAndUnknownStatuses() {
    assertThrows(IllegalArgumentException.class, () -> SettlementCsvParser.parse("   "));
    assertThrows(
        IllegalArgumentException.class,
        () -> SettlementCsvParser.parse("bad_col,amount,status\nLL-1,10.00,SETTLED"));
    assertThrows(
        IllegalArgumentException.class,
        () -> SettlementCsvParser.parse("reference,amount,status\nLL-1,notanumber,SETTLED"));
    assertThrows(
        IllegalArgumentException.class,
        () -> SettlementCsvParser.parse("reference,amount,status\nLL-1,10.00,UNKNOWN_STATE"));
    assertThrows(
        IllegalArgumentException.class,
        () -> SettlementCsvParser.parse("reference,amount,status\nLL-1,-5.00,SETTLED"));
  }
}
