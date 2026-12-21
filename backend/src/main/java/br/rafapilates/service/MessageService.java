package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {
  private final MessageLogRepository messages;
  private final MonthlyFeeRepository fees;
  private final PatientRepository patients;
  private final EvolutionClient evolution;
  private final StudioClock clock;
  private final RafaProperties properties;

  public MessageService(
      MessageLogRepository messages,
      MonthlyFeeRepository fees,
      PatientRepository patients,
      EvolutionClient evolution,
      StudioClock clock,
      RafaProperties properties) {
    this.messages = messages;
    this.fees = fees;
    this.patients = patients;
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
        appointmentMessage(patient.getName(), appointment, rescheduled),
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
      error = "Paciente sem telefone válido para WhatsApp.";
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

  private String appointmentMessage(String patientName, Appointment appointment, boolean rescheduled) {
    String when = clock.formatDateTimeBR(appointment.getStartsAt());
    String action = rescheduled ? "foi reagendado" : "foi agendado";
    return "Olá, "
        + patientName
        + "! Seu horário no "
        + properties.getStudioName()
        + " "
        + action
        + " para "
        + when
        + " ("
        + kindLabel(appointment.getKind())
        + "). Se precisar remarcar, é só responder esta mensagem.";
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

  private String kindLabel(String kind) {
    if ("dupla".equals(kind)) return "aula em dupla";
    if ("grupo".equals(kind)) return "aula em grupo";
    return "aula individual";
  }

  public record DispatchResult(boolean skipped, String status, String error) {}

  public record ReminderSummary(int considered, int sent, int failed, int skipped) {}
}
