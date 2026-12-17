package tech.eyadsharkawy.ledgerlock.reconciliation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parses biller settlement CSV files into validated rows. */
final class SettlementCsvParser {

  private SettlementCsvParser() {}

  record SettlementRow(
      String reference,
      BigDecimal amount,
      BillerSettlementStatus status,
      String billerTransactionId) {

    enum BillerSettlementStatus {
      SETTLED,
      FAILED
    }
  }

  static List<SettlementRow> parse(String csvContent) {
    if (csvContent == null || csvContent.isBlank()) {
      throw new IllegalArgumentException("Settlement CSV payload must not be blank");
    }
    String[] lines = csvContent.split("\\R");
    List<SettlementRow> rows = new ArrayList<>();
    boolean headerSeen = false;
    for (String rawLine : lines) {
      String line = rawLine.trim();
      if (!line.isEmpty()) {
        List<String> columns = parseCsvLine(line);
        if (!headerSeen) {
          validateHeader(columns);
          headerSeen = true;
        } else {
          rows.add(parseRow(columns));
        }
      }
    }
    if (!headerSeen) {
      throw new IllegalArgumentException("Settlement CSV header is missing");
    }
    return List.copyOf(rows);
  }

  private static void validateHeader(List<String> columns) {
    if (columns.size() < 3
        || !"reference".equalsIgnoreCase(columns.get(0))
        || !"amount".equalsIgnoreCase(columns.get(1))
        || !"status".equalsIgnoreCase(columns.get(2))) {
      throw new IllegalArgumentException(
          "Settlement CSV header must start with: reference,amount,status");
    }
  }

  private static SettlementRow parseRow(List<String> columns) {
    if (columns.size() < 3) {
      throw new IllegalArgumentException("Settlement CSV row must have at least 3 columns");
    }
    String reference = columns.get(0).trim();
    if (reference.isBlank()) {
      throw new IllegalArgumentException("Settlement CSV row reference must not be blank");
    }
    BigDecimal amount = parsePositiveAmount(columns.get(1).trim());
    SettlementRow.BillerSettlementStatus status = parseStatus(columns.get(2).trim());
    String billerTx =
        columns.size() > 3 && !columns.get(3).isBlank() ? columns.get(3).trim() : null;
    return new SettlementRow(reference, amount, status, billerTx);
  }

  private static BigDecimal parsePositiveAmount(String raw) {
    BigDecimal parsed;
    try {
      parsed = new BigDecimal(raw).setScale(2, RoundingMode.HALF_UP);
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Invalid settlement amount: " + raw, ex);
    }
    if (parsed.signum() <= 0) {
      throw new IllegalArgumentException("Settlement amount must be positive: " + raw);
    }
    return parsed;
  }

  private static SettlementRow.BillerSettlementStatus parseStatus(String raw) {
    return switch (raw.toUpperCase(Locale.ROOT)) {
      case "SETTLED", "PAID", "CONFIRMED", "SUCCESS" ->
          SettlementRow.BillerSettlementStatus.SETTLED;
      case "FAILED", "REFUSED" -> SettlementRow.BillerSettlementStatus.FAILED;
      default -> throw new IllegalArgumentException("Unsupported biller settlement status: " + raw);
    };
  }

  private static List<String> parseCsvLine(String line) {
    List<String> cells = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean quoted = false;
    int index = 0;
    while (index < line.length()) {
      char ch = line.charAt(index);
      if (ch == '"') {
        if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
          current.append('"');
          index++;
        } else {
          quoted = !quoted;
        }
      } else if (ch == ',' && !quoted) {
        cells.add(current.toString().trim());
        current.setLength(0);
      } else {
        current.append(ch);
      }
      index++;
    }
    cells.add(current.toString().trim());
    return cells;
  }
}
