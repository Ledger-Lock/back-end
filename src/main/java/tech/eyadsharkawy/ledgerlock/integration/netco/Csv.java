package tech.eyadsharkawy.ledgerlock.integration.netco;

import java.util.ArrayList;
import java.util.List;

final class Csv {

  private Csv() {}

  static String escape(String value) {
    if (value == null) {
      return "";
    }
    if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
      return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    return value;
  }

  static List<String> parseLine(String line) {
    List<String> out = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean quoted = false;
    int index = 0;
    while (index < line.length()) {
      char ch = line.charAt(index);
      if (quoted) {
        if (ch == '"' && index + 1 < line.length() && line.charAt(index + 1) == '"') {
          current.append('"');
          index += 2;
          continue;
        }
        if (ch == '"') {
          quoted = false;
        } else {
          current.append(ch);
        }
      } else if (ch == '"') {
        quoted = true;
      } else if (ch == ',') {
        out.add(current.toString().trim());
        current.setLength(0);
      } else {
        current.append(ch);
      }
      index++;
    }
    out.add(current.toString().trim());
    return out;
  }
}
