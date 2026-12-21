package br.rafapilates.service;

public final class PhoneNumbers {
  private PhoneNumbers() {}

  public static String digitsOnly(String value) {
    if (value == null) {
      return "";
    }
    return value.replaceAll("\\D", "");
  }

  public static String normalizeWhatsAppNumber(String phone) {
    String digits = digitsOnly(phone);
    if (digits.isEmpty()) {
      return null;
    }
    if (digits.startsWith("55") && (digits.length() == 12 || digits.length() == 13)) {
      return digits;
    }
    if (digits.length() == 10 || digits.length() == 11) {
      return "55" + digits;
    }
    return null;
  }
}
