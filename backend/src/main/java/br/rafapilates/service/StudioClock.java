package br.rafapilates.service;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class StudioClock {
  public static final ZoneId TZ = ZoneId.of("America/Sao_Paulo");
  private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
  private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
  private static final String[] MONTHS = {
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"
  };
  private static final String[] WEEKDAYS = {
    "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado", "domingo"
  };

  public String todayISO() {
    return LocalDate.now(TZ).format(DATE);
  }

  public String nowLocalDateTime() {
    return LocalDateTime.now(TZ).format(DATE_TIME);
  }

  public LocalDateTime parseLocalDateTime(String localDateTime) {
    return LocalDateTime.parse(localDateTime, DATE_TIME);
  }

  public String formatLocalDateTime(LocalDateTime localDateTime) {
    return localDateTime.format(DATE_TIME);
  }

  public String plusHoursLocal(String localDateTime, int hours) {
    return formatLocalDateTime(parseLocalDateTime(localDateTime).plusHours(hours));
  }

  public String currentCompetence() {
    return todayISO().substring(0, 7);
  }

  public String addDaysISO(String isoDate, int days) {
    return LocalDate.parse(isoDate).plusDays(days).format(DATE);
  }

  public int weekdayMondayIndex(String isoDate) {
    return LocalDate.parse(isoDate).getDayOfWeek().getValue() - 1;
  }

  public String startOfWeekISO(String isoDate) {
    return addDaysISO(isoDate, -weekdayMondayIndex(isoDate));
  }

  public List<String> weekDates(String isoDate) {
    String start = startOfWeekISO(isoDate);
    List<String> days = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      days.add(addDaysISO(start, i));
    }
    return days;
  }

  public String formatDateBR(String isoDate) {
    if (isoDate == null || isoDate.length() < 10) {
      return isoDate;
    }
    return isoDate.substring(8, 10) + "/" + isoDate.substring(5, 7) + "/" + isoDate.substring(0, 4);
  }

  public String formatDateTimeBR(String localDateTime) {
    String[] parts = localDateTime.split("T");
    String time = parts.length > 1 ? parts[1].substring(0, Math.min(5, parts[1].length())) : "";
    return formatDateBR(parts[0]) + " às " + time;
  }

  public String competenceLabel(String competence) {
    String[] parts = competence.split("-");
    int idx = Integer.parseInt(parts[1]) - 1;
    String month = idx >= 0 && idx < MONTHS.length ? MONTHS[idx] : parts[1];
    return month + " de " + parts[0];
  }

  public String formatMoney(int cents) {
    return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(cents / 100.0);
  }

  public String weekdayLongBR(String isoDate) {
    return WEEKDAYS[weekdayMondayIndex(isoDate)];
  }
}
