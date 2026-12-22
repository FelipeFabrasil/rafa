package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.domain.PersonKinds;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {
  static final int APPOINTMENT_REMINDER_HOURS = 24;
  static final String APPOINTMENT_REMINDER_KIND = "lembrete_horario";

  private final MessageLogRepository messages;
  private final MonthlyFeeRepository fees;
  private final PatientRepository patients;
  private final AppointmentRepository appointments;
  private final EvolutionClient evolution;
  private final StudioClock clock;
  private final RafaProperties properties;

  public MessageService(
      MessageLogRepository messages,
      MonthlyFeeRepository fees,
      PatientRepository patients,
      AppointmentRepository appointments,
      EvolutionClient evolution,
      StudioClock clock,
      RafaProperties properties) {
    this.messages = messages;
    this.fees = fees;
    this.patients = patients;
    this.appointments = appointments;
    this.evolution = evolution;
    this.clock = clock;
    this.properties = properties;
  }

  public DispatchResult notifyAppointment(Appointment appointment, Patient patient, boolean rescheduled) {
    String kind = rescheduled ? "reagendamento" : "agendamento";
    String stamp = rescheduled ? appointment.getUpdatedAt() : appointment.getCreatedAt();
    return dispatch(
        kind,
        patient,
        appointmentMessage(patient, appointment, rescheduled),
        kind + ":" + appointment.getId() + ":" + stamp,
        appointment.getId(),
        null,
        true);
  }

  @Transactional
  public ReminderSummary runFeeReminders() {
    String today = clock.todayISO();
    String horizon = clock.addDaysISO(today, properties.getReminderDays());
    List<MonthlyFee> pending = fees.findByStatusAndDueDateLessThanEqual("pendente", horizon);
    int sent = 0;
    int failed = 0;
    int skipped = 0;
    int considered = 0;

    for (MonthlyFee fee : pending) {
      Patient patient = patients.findById(fee.getPatientId()).orElse(null);
      if (patient == null || !"ativo".equals(patient.getStatus())) {
        continue;
      }
      considered += 1;
      boolean overdue = fee.getDueDate().compareTo(today) < 0;
      String kind = overdue ? "cobranca_vencimento" : "lembrete_vencimento";
      String body = overdue ? feeOverdueMessage(fee, patient) : feeReminderMessage(fee, patient, today);
      DispatchResult result =
          dispatch(
              kind,
              patient,
              body,
              kind + ":" + fee.getId(),
              null,
              fee.getId(),
              true);
      if (result.skipped() && "ignorado".equals(result.status())) {
        skipped += 1;
      } else if ("enviado".equals(result.status())) {
        sent += 1;
      } else {
        failed += 1;
      }
    }
    return new ReminderSummary(considered, sent, failed, skipped);
  }

  @Transactional
  public ReminderSummary runAppointmentReminders() {
    String now = clock.nowLocalDateTime();
    String windowEnd = clock.plusHoursLocal(now, APPOINTMENT_REMINDER_HOURS);
    List<Appointment> due =
        appointments.findByStatusAndStartsAtGreaterThanAndStartsAtLessThanEqualOrderByStartsAtAsc(
            "agendado", now, windowEnd);
    int sent = 0;
    int failed = 0;
    int skipped = 0;
    int considered = 0;

    for (Appointment appointment : due) {
      Patient patient = patients.findById(appointment.getPatientId()).orElse(null);
      if (patient == null || !"ativo".equals(patient.getStatus())) {
        continue;
      }
      if (bookedInsideReminderWindow(appointment)) {
        continue;
      }
      considered += 1;
      DispatchResult result = dispatchAppointmentReminder(appointment, patient);
      if (result.skipped() && "ignorado".equals(result.status())) {
        skipped += 1;
      } else if ("enviado".equals(result.status())) {
        sent += 1;
      } else {
        failed += 1;
      }
    }
    return new ReminderSummary(considered, sent, failed, skipped);
  }

  @Transactional
  public DispatchResult retryAppointmentReminder(Appointment appointment, Patient patient) {
    if (!"agendado".equals(appointment.getStatus())) {
      return new DispatchResult(true, "ignorado", "Agendamento cancelado ou encerrado.");
    }
    String now = clock.nowLocalDateTime();
    if (appointment.getStartsAt().compareTo(now) <= 0) {
      return new DispatchResult(true, "ignorado", "O horário já começou.");
    }
    if (appointment.getStartsAt().compareTo(clock.plusHoursLocal(now, APPOINTMENT_REMINDER_HOURS)) > 0) {
      return new DispatchResult(true, "ignorado", "Ainda faltam mais de 24 horas para o horário.");
    }
    if (bookedInsideReminderWindow(appointment)) {
      return new DispatchResult(true, "ignorado", "Horário marcado com menos de 24 horas de antecedência.");
    }
    return dispatchAppointmentReminder(appointment, patient);
  }

  @Transactional
  public DispatchResult retry(MessageLog log) {
    if (log.getAppointmentId() != null) {
      return new DispatchResult(false, log.getStatus(), "Use o reenvio a partir do agendamento.");
    }
    runFeeReminders();
    return messages
        .findById(log.getId())
        .map(updated -> new DispatchResult(false, updated.getStatus(), updated.getError()))
        .orElse(new DispatchResult(false, "falhou", "Mensagem não encontrada"));
  }

  private DispatchResult dispatch(
      String kind,
      Patient patient,
      String body,
      String dedupeKey,
      Long appointmentId,
      Long feeId,
      boolean retryFailed) {
    MessageLog existing = messages.findByDedupeKey(dedupeKey).orElse(null);
    if (existing != null && "enviado".equals(existing.getStatus())) {
      return new DispatchResult(true, "ignorado", null);
    }
    if (existing != null && "falhou".equals(existing.getStatus()) && !retryFailed) {
      return new DispatchResult(true, "falhou", "Envio anterior falhou.");
    }

    String now = clock.nowLocalDateTime();
    String phone = PhoneNumbers.normalizeWhatsAppNumber(patient.getPhone());
    String status = "falhou";
    String error = null;
    String providerId = null;

    if (phone == null) {
      error = PersonKinds.missingPhoneError(patient.getKind());
    } else {
      EvolutionClient.SendResult result = evolution.sendText(phone, body);
      if (result.ok()) {
        status = "enviado";
        providerId = result.providerId();
      } else {
        error = result.error();
      }
    }

    MessageLog log = existing == null ? new MessageLog() : existing;
    if (existing == null) {
      log.setCreatedAt(now);
      log.setDedupeKey(dedupeKey);
    }
    log.setKind(kind);
    log.setPatientId(patient.getId());
    log.setAppointmentId(appointmentId);
    log.setFeeId(feeId);
    log.setPhone(phone);
    log.setBody(body);
    log.setStatus(status);
    log.setError(error);
    log.setProviderId(providerId);
    log.setUpdatedAt(now);
    messages.save(log);
    return new DispatchResult(false, status, error);
  }

  private DispatchResult dispatchAppointmentReminder(Appointment appointment, Patient patient) {
    return dispatch(
        APPOINTMENT_REMINDER_KIND,
        patient,
        appointmentReminderMessage(patient, appointment),
        appointmentReminderDedupeKey(appointment),
        appointment.getId(),
        null,
        true);
  }

  static String appointmentReminderDedupeKey(Appointment appointment) {
    return APPOINTMENT_REMINDER_KIND + ":" + appointment.getId() + ":" + appointment.getStartsAt();
  }

  private boolean bookedInsideReminderWindow(Appointment appointment) {
    String bookedAt =
        appointment.getBookedAt() == null || appointment.getBookedAt().isBlank()
            ? appointment.getCreatedAt()
            : appointment.getBookedAt();
    LocalDateTime booked = clock.parseLocalDateTime(bookedAt);
    LocalDateTime start = clock.parseLocalDateTime(appointment.getStartsAt());
    return Duration.between(booked, start).compareTo(Duration.ofHours(APPOINTMENT_REMINDER_HOURS)) < 0;
  }

  private String appointmentReminderMessage(Patient patient, Appointment appointment) {
    String when = clock.formatDateTimeBR(appointment.getStartsAt());
    return "Olá, "
        + patient.getName()
        + "! Lembrete: "
        + sessionNoun(patient)
        + " no "
        + properties.getStudioName()
        + " é em "
        + when
        + " ("
        + kindLabel(appointment.getKind(), patient.getKind())
        + "). Se precisar remarcar, é só responder esta mensagem.";
  }

  private String appointmentMessage(Patient patient, Appointment appointment, boolean rescheduled) {
    String when = clock.formatDateTimeBR(appointment.getStartsAt());
    String action = rescheduled ? "foi reagendado" : "foi agendado";
    return "Olá, "
        + patient.getName()
        + "! "
        + capitalize(sessionNoun(patient))
        + " no "
        + properties.getStudioName()
        + " "
        + action
        + " para "
        + when
        + " ("
        + kindLabel(appointment.getKind(), patient.getKind())
        + "). Se precisar remarcar, é só responder esta mensagem.";
  }

  private String sessionNoun(Patient patient) {
    if (PersonKinds.isPaciente(patient.getKind())) {
      return "sua sessão de fisioterapia";
    }
    if (PersonKinds.isAluno(patient.getKind())) {
      return "sua aula de Pilates";
    }
    return "seu horário";
  }

  private String capitalize(String value) {
    if (value == null || value.isBlank()) return value;
    return Character.toUpperCase(value.charAt(0)) + value.substring(1);
  }

  private String feeReminderMessage(MonthlyFee fee, Patient patient, String today) {
    String valor = clock.formatMoney(fee.getAmountCents());
    String competencia = clock.competenceLabel(fee.getCompetence());
    if (fee.getDueDate().equals(today)) {
      return "Olá, "
          + patient.getName()
          + "! A mensalidade de "
          + competencia
          + " do "
          + properties.getStudioName()
          + ", no valor de "
          + valor
          + ", vence hoje ("
          + clock.formatDateBR(fee.getDueDate())
          + "). Qualquer dúvida, estamos à disposição.";
    }
    return "Olá, "
        + patient.getName()
        + "! A mensalidade de "
        + competencia
        + " do "
        + properties.getStudioName()
        + ", no valor de "
        + valor
        + ", vence em "
        + clock.formatDateBR(fee.getDueDate())
        + ". Qualquer dúvida, estamos à disposição.";
  }

  private String feeOverdueMessage(MonthlyFee fee, Patient patient) {
    String valor = clock.formatMoney(fee.getAmountCents());
    String competencia = clock.competenceLabel(fee.getCompetence());
    return "Olá, "
        + patient.getName()
        + "! A mensalidade de "
        + competencia
        + " do "
        + properties.getStudioName()
        + ", no valor de "
        + valor
        + ", venceu em "
        + clock.formatDateBR(fee.getDueDate())
        + " e ainda consta em aberto. Podemos ajudar com o pagamento?";
  }

  private String kindLabel(String kind, String personKind) {
    if (PersonKinds.isPaciente(personKind)) {
      return "atendimento individual";
    }
    if ("dupla".equals(kind)) return "aula em dupla";
    if ("grupo".equals(kind)) return "aula em grupo";
    return "aula individual";
  }

  public record DispatchResult(boolean skipped, String status, String error) {}

  public record ReminderSummary(int considered, int sent, int failed, int skipped) {}
}
