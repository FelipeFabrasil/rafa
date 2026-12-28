package br.rafapilates.service;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê valores em reais como a equipe digita. A tela usa a mesma regra em format.ts. */
final class MoneyInput {
  private static final Pattern BRAZILIAN =
      Pattern.compile("(\\d{1,6}|\\d{1,3}\\.\\d{3})(?:,(\\d{1,2}))?");
  private static final Pattern DECIMAL_POINT = Pattern.compile("(\\d{1,6})\\.(\\d{1,2})");

  private MoneyInput() {}

  /** Devolve os centavos, ou null quando o texto não é um valor. */
  static Integer parseCents(Object raw) {
    if (raw == null) {
      return null;
    }
    // Um número JSON 1.234 não é "1.234" digitado, que vale mil duzentos e trinta e quatro.
    String value =
        raw instanceof Number
            ? new BigDecimal(raw.toString()).stripTrailingZeros().toPlainString().replace('.', ',')
            : raw.toString().replaceAll("(?i)R\\$|[\\s\\u00A0]", "");
    Matcher match = BRAZILIAN.matcher(value);
    if (!match.matches()) {
      match = DECIMAL_POINT.matcher(value);
      if (!match.matches()) {
        return null;
      }
    }
    int reais = Integer.parseInt(match.group(1).replace(".", ""));
    String cents = match.group(2) == null ? "00" : (match.group(2) + "0").substring(0, 2);
    return reais * 100 + Integer.parseInt(cents);
  }
}
