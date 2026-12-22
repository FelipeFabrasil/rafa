package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.EvolutionNote;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.web.ApiException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudioService {
  private static final Set<String> KINDS = Set.of("individual", "dupla", "grupo");
  private static final Set<String> APPOINTMENT_STATUSES =
      Set.of("agendado", "realizado", "cancelado", "faltou");

  private final PatientRepository patients;
  private final EvolutionNoteRepository notes;
  private final AppointmentRepository appointments;
  private final MonthlyFeeRepository fees;
  private final MessageLogRepository messages;
  private final MessageService messageService;
  private final EvolutionClient evolution;
  private final StudioClock clock;
  private final RafaProperties properties;

  public StudioService(
      PatientRepository patients,
      EvolutionNoteRepository notes,
      AppointmentRepository appointments,
      MonthlyFeeRepository fees,
      MessageLogRepository messages,
      MessageService messageService,
      EvolutionClient evolution,
      StudioClock clock,
      RafaProperties properties) {
    this.patients = patients;
    this.notes = notes;
    this.appointments = appointments;
    this.fees = fees;
    this.messages = messages;
    this.messageService = messageService;
    this.evolution = evolution;
    this.clock = clock;
    this.properties = properties;
  }

  public List<Map<String, Object>> listPatients(boolean includeInactive) {
    List<Patient> list =
        includeInactive ? patients.findAllByOrderByNameAsc() : patients.findByStatusOrderByNameAsc("ativo");
    return list.stream().map(this::patientView).toList();
  }

  public Map<String, Object> getPatient(long id) {
    Patient patient = requirePatient(id);
    Map<String, Object> view = patientView(patient);
    view.put("notesCount", notes.countByPatientId(id));
    return view;
  }

  @Transactional
  public Map<String, Object> createPatient(Map<String, Object> body) {
    String name = text(body, "name");
    String phone = text(body, "phone");
    if (name.isBlank() || phone.isBlank()) {
      throw new ApiException(400, "Informe nome e telefone");
    }
    Patient patient = new Patient();
    patient.setName(name);
    patient.setPhone(phone);
    patient.setEmail(blankToNull(text(body, "email")));
    patient.setBirthDate(blankToNull(text(body, "birthDate")));
    patient.setAnamnesis(blankToNull(text(body, "anamnesis")));
    patient.setStatus("ativo");
    patient.setCreatedAt(clock.nowLocalDateTime());
    patients.save(patient);

    double amount = number(body.get("mensalidade"), 320);
    int dueDay = clampDueDay(number(body.get("vencimento"), 10));
    String competence = clock.currentCompetence();
    createFeeIfMissing(patient.getId(), competence, (int) Math.round(amount * 100), competence + "-" + pad(dueDay));
    return patientView(patient);
  }

  @Transactional
  public Map<String, Object> updatePatient(long id, Map<String, Object> body) {
    Patient patient = requirePatient(id);
    if (!text(body, "name").isBlank()) patient.setName(text(body, "name"));
    if (!text(body, "phone").isBlank()) patient.setPhone(text(body, "phone"));
    patient.setEmail(blankToNull(text(body, "email")));
    patient.setBirthDate(blankToNull(text(body, "birthDate")));
    patient.setAnamnesis(blankToNull(text(body, "anamnesis")));
    patient.setStatus("inativo".equals(text(body, "status")) ? "inativo" : "ativo");
    patients.save(patient);
    return patientView(patient);
  }

  public List<Map<String, Object>> listNotes(long patientId) {
    requirePatient(patientId);
    return notes.findByPatientIdOrderByRecordedAtDescIdDesc(patientId).stream().map(this::noteView).toList();
  }

  @Transactional
  public Map<String, Object> addNote(long patientId, Map<String, Object> body) {
    requirePatient(patientId);
    String content = text(body, "content");
    if (content.isBlank()) {
      throw new ApiException(400, "Descreva a evolução");
    }
    EvolutionNote note = new EvolutionNote();
    note.setPatientId(patientId);
    note.setRecordedAt(text(body, "recordedAt").isBlank() ? clock.todayISO() : text(body, "recordedAt"));
    note.setProfessional(text(body, "professional").isBlank() ? "Equipe" : text(body, "professional"));
    note.setContent(content);
    Object pain = body.get("painLevel");
    if (pain != null && !String.valueOf(pain).isBlank()) {
      note.setPainLevel((int) number(pain, 0));
    }
    note.setCreatedAt(clock.nowLocalDateTime());
    notes.save(note);
    return noteView(note);
  }

  public List<Map<String, Object>> listAppointments(String from, String to) {
    return appointments
        .findByStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(from, to)
        .stream()
        .map(this::appointmentView)
        .toList();
  }

  @Transactional
  public Map<String, Object> createAppointment(Map<String, Object> body) {
    long patientId = (long) number(body.get("patientId"), 0);
    Patient patient = patients.findById(patientId).orElseThrow(() -> new ApiException(400, "Preencha paciente, data e horário"));
    String date = text(body, "date");
    String time = text(body, "time");
    if (date.isBlank() || time.isBlank()) {
      throw new ApiException(400, "Preencha paciente, data e horário");
    }
    String now = clock.nowLocalDateTime();
    Appointment appointment = new Appointment();
    appointment.setPatientId(patient.getId());
    appointment.setStartsAt(date + "T" + time.substring(0, Math.min(5, time.length())));
    appointment.setDurationMin((int) number(body.get("durationMin"), 50));
    appointment.setKind(parseKind(text(body, "kind")));
    appointment.setStatus("agendado");
    appointment.setNotes(blankToNull(text(body, "notes")));
    appointment.setCreatedAt(now);
    appointment.setUpdatedAt(now);
    appointment.setBookedAt(now);
    appointments.save(appointment);

    MessageService.DispatchResult sent = messageService.notifyAppointment(appointment, patient, false);
    String aviso =
        "enviado".equals(sent.status())
            ? "Horário agendado e mensagem de confirmação enviada."
            : "Horário agendado, mas a mensagem não foi enviada: "
                + (sent.error() == null ? "falha desconhecida" : sent.error());
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("appointment", appointmentView(appointment));
    result.put("aviso", aviso);
    result.put("mensagem", sent);
    return result;
  }

  @Transactional
  public Map<String, Object> rescheduleAppointment(long id, Map<String, Object> body) {
    Appointment appointment =
        appointments.findById(id).orElseThrow(() -> new ApiException(400, "Agendamento indisponível"));
    if ("cancelado".equals(appointment.getStatus())) {
      throw new ApiException(400, "Agendamento indisponível");
    }
    String date = text(body, "date");
    String time = text(body, "time");
    if (date.isBlank() || time.isBlank()) {
      throw new ApiException(400, "Informe a nova data e o horário");
    }
    appointment.setStartsAt(date + "T" + time.substring(0, Math.min(5, time.length())));
    appointment.setStatus("agendado");
    String now = clock.nowLocalDateTime();
    appointment.setUpdatedAt(now);
    appointment.setBookedAt(now);
    appointments.save(appointment);

    Patient patient = requirePatient(appointment.getPatientId());
    MessageService.DispatchResult sent = messageService.notifyAppointment(appointment, patient, true);
    String aviso =
        "enviado".equals(sent.status())
            ? "Horário remarcado e paciente avisado."
            : "Horário remarcado, mas a mensagem não foi enviada: "
                + (sent.error() == null ? "falha desconhecida" : sent.error());
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("appointment", appointmentView(appointment));
    result.put("aviso", aviso);
    result.put("mensagem", sent);
    return result;
  }

  @Transactional
  public Map<String, Object> setAppointmentStatus(long id, String status) {
    if (!APPOINTMENT_STATUSES.contains(status)) {
      throw new ApiException(400, "Status inválido");
    }
    Appointment appointment =
        appointments.findById(id).orElseThrow(() -> new ApiException(404, "Agendamento não encontrado"));
    appointment.setStatus(status);
    appointment.setUpdatedAt(clock.nowLocalDateTime());
    appointments.save(appointment);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("appointment", appointmentView(appointment));
    result.put("aviso", "cancelado".equals(status) ? "Agendamento cancelado." : "Agendamento atualizado.");
    return result;
  }

  public List<Map<String, Object>> listFees() {
    String today = clock.todayISO();
    List<MonthlyFee> list = new ArrayList<>(fees.findAllByOrderByDueDateAsc());
    list.sort(
        Comparator.comparing(MonthlyFee::getDueDate)
            .thenComparing(fee -> requirePatient(fee.getPatientId()).getName(), String.CASE_INSENSITIVE_ORDER));
    return list.stream().map(fee -> feeView(fee, today)).toList();
  }

  @Transactional
  public Map<String, Object> markFeePaid(long id) {
    MonthlyFee fee = fees.findById(id).orElseThrow(() -> new ApiException(404, "Mensalidade não encontrada"));
    fee.setStatus("pago");
    fee.setPaidAt(clock.nowLocalDateTime());
    fees.save(fee);
    return feeView(fee, clock.todayISO());
  }

  @Transactional
  public Map<String, Object> reopenFee(long id) {
    MonthlyFee fee = fees.findById(id).orElseThrow(() -> new ApiException(404, "Mensalidade não encontrada"));
    fee.setStatus("pendente");
    fee.setPaidAt(null);
    fees.save(fee);
    return feeView(fee, clock.todayISO());
  }

  @Transactional
  public Map<String, Object> generateFees(Map<String, Object> body) {
    String competence = text(body, "competence").isBlank() ? clock.currentCompetence() : text(body, "competence");
    int dueDay = clampDueDay(number(body.get("dueDay"), 10));
    double amount = number(body.get("amount"), 320);
    String due = competence + "-" + pad(dueDay);
    int created = 0;
    for (Patient patient : patients.findByStatusOrderByNameAsc("ativo")) {
      if (createFeeIfMissing(patient.getId(), competence, (int) Math.round(amount * 100), due)) {
        created += 1;
      }
    }
    return Map.of("created", created, "competence", competence, "aviso", created + " mensalidade(s) gerada(s) para " + competence + ".");
  }

  public List<Map<String, Object>> listMessages() {
    return messages.findTop100ByOrderByIdDesc().stream().map(this::messageView).toList();
  }

  public Map<String, Object> evolutionStatus() {
    EvolutionClient.Status status = evolution.status();
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("configured", status.configured());
    view.put("missing", status.missing());
    view.put("baseUrlDefined", status.baseUrl() != null);
    view.put("apiKeyDefined", status.apiKeySet());
    view.put("instance", status.instance());
    view.put("instanceDefined", status.instance() != null);
    return view;
  }

  public Map<String, Object> dashboard() {
    String today = clock.todayISO();
    List<Map<String, Object>> todayAppointments =
        listAppointments(today + "T00:00", clock.addDaysISO(today, 1) + "T00:00").stream()
            .filter(item -> !"cancelado".equals(item.get("status")))
            .toList();
    List<Map<String, Object>> feeViews = listFees();
    List<Map<String, Object>> overdue =
        feeViews.stream().filter(fee -> "atrasado".equals(fee.get("viewStatus"))).toList();
    List<Map<String, Object>> soon =
        feeViews.stream().filter(fee -> "vence_em_breve".equals(fee.get("viewStatus"))).toList();
    int openAmount =
        feeViews.stream()
            .filter(fee -> !"pago".equals(fee.get("status")))
            .mapToInt(fee -> (Integer) fee.get("amountCents"))
            .sum();
    List<Map<String, Object>> recentMessages = listMessages();
    List<Map<String, Object>> failed =
        recentMessages.stream().filter(item -> "falhou".equals(item.get("status"))).toList();
    boolean whatsappConnected = evolution.status().configured() && evolution.connectionState(false).connected();
    Long latestSuccessId =
        recentMessages.stream()
            .filter(item -> "enviado".equals(item.get("status")))
            .map(item -> ((Number) item.get("id")).longValue())
            .max(Long::compareTo)
            .orElse(null);
    int staleFailed = 0;
    int currentFailed = 0;
    for (Map<String, Object> item : failed) {
      if (isStaleMessageFailure(item, whatsappConnected, latestSuccessId)) {
        staleFailed += 1;
      } else {
        currentFailed += 1;
      }
    }

    Map<String, Object> view = new LinkedHashMap<>();
    view.put("today", today);
    view.put("activePatients", patients.findByStatusOrderByNameAsc("ativo").size());
    view.put("todayAppointments", todayAppointments);
    view.put("openAmountCents", openAmount);
    view.put("overdueFees", overdue);
    view.put("soonFees", soon);
    view.put("failedMessages", failed.size());
    view.put("currentFailedMessages", currentFailed);
    view.put("staleFailedMessages", staleFailed);
    view.put("whatsappConnected", whatsappConnected);
    view.put("evolution", evolutionStatus());
    return view;
  }

  static boolean looksLikePreConnectionFailure(String error) {
    if (error == null || error.isBlank()) {
      return false;
    }
    String normalized = error.toLowerCase(Locale.ROOT);
    return normalized.contains("não configurad")
        || normalized.contains("nao configurad")
        || normalized.contains("evolution_base_url")
        || normalized.contains("evolution_api_key")
        || normalized.contains("evolution_instance")
        || normalized.contains("variáveis de ambiente")
        || normalized.contains("variaveis de ambiente");
  }

  static boolean looksLikeUnavailableWhatsApp(String error) {
    if (looksLikePreConnectionFailure(error)) {
      return true;
    }
    if (error == null || error.isBlank()) {
      return false;
    }
    String normalized = error.toLowerCase(Locale.ROOT);
    return normalized.contains("evolution")
        || normalized.contains("instância")
        || normalized.contains("instancia")
        || normalized.contains("inacessível")
        || normalized.contains("inacessivel")
        || normalized.contains("whatsapp não")
        || normalized.contains("whatsapp nao")
        || normalized.contains("não conect")
        || normalized.contains("nao conect");
  }

  private static boolean isStaleMessageFailure(
      Map<String, Object> item, boolean whatsappConnected, Long latestSuccessId) {
    String error = item.get("error") == null ? "" : String.valueOf(item.get("error"));
    if (looksLikePreConnectionFailure(error)) {
      return true;
    }
    if (!whatsappConnected || latestSuccessId == null || item.get("id") == null) {
      return false;
    }
    long id = ((Number) item.get("id")).longValue();
    return id < latestSuccessId && looksLikeUnavailableWhatsApp(error);
  }

  @Transactional
  public Map<String, Object> retryMessage(long id) {
    MessageLog log = messages.findById(id).orElseThrow(() -> new ApiException(404, "Mensagem não encontrada"));
    if (log.getAppointmentId() != null) {
      Appointment appointment =
          appointments
              .findById(log.getAppointmentId())
              .orElseThrow(() -> new ApiException(404, "Agendamento não encontrado"));
      Patient patient = requirePatient(appointment.getPatientId());
      if ("lembrete_horario".equals(log.getKind())) {
        if (!MessageService.appointmentReminderDedupeKey(appointment).equals(log.getDedupeKey())) {
          return Map.of("aviso", "Este lembrete era de um horário anterior. O lembrete atual segue a nova data.");
        }
        messageService.retryAppointmentReminder(appointment, patient);
      } else {
        messageService.notifyAppointment(appointment, patient, "reagendamento".equals(log.getKind()));
      }
    } else {
      messageService.runFeeReminders();
    }
    return Map.of("aviso", "Reenvio processado. Confira o status no histórico.");
  }

  public String feeViewStatus(MonthlyFee fee, String today) {
    if ("pago".equals(fee.getStatus())) return "pago";
    if (fee.getDueDate().compareTo(today) < 0) return "atrasado";
    if (fee.getDueDate().compareTo(clock.addDaysISO(today, properties.getReminderDays())) <= 0) {
      return "vence_em_breve";
    }
    return "pendente";
  }

  private boolean createFeeIfMissing(Long patientId, String competence, int amountCents, String due) {
    if (fees.findByPatientIdAndCompetence(patientId, competence).isPresent()) {
      return false;
    }
    MonthlyFee fee = new MonthlyFee();
    fee.setPatientId(patientId);
    fee.setCompetence(competence);
    fee.setAmountCents(amountCents);
    fee.setDueDate(due);
    fee.setStatus("pendente");
    fee.setCreatedAt(clock.nowLocalDateTime());
    fees.save(fee);
    return true;
  }

  private Patient requirePatient(long id) {
    return patients.findById(id).orElseThrow(() -> new ApiException(404, "Paciente não encontrado"));
  }

  private Map<String, Object> patientView(Patient patient) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", patient.getId());
    view.put("name", patient.getName());
    view.put("phone", patient.getPhone());
    view.put("email", patient.getEmail());
    view.put("birthDate", patient.getBirthDate());
    view.put("anamnesis", patient.getAnamnesis());
    view.put("status", patient.getStatus());
    view.put("createdAt", patient.getCreatedAt());
    return view;
  }

  private Map<String, Object> noteView(EvolutionNote note) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", note.getId());
    view.put("patientId", note.getPatientId());
    view.put("recordedAt", note.getRecordedAt());
    view.put("professional", note.getProfessional());
    view.put("content", note.getContent());
    view.put("painLevel", note.getPainLevel());
    view.put("createdAt", note.getCreatedAt());
    return view;
  }

  private Map<String, Object> appointmentView(Appointment appointment) {
    Patient patient = patients.findById(appointment.getPatientId()).orElse(null);
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", appointment.getId());
    view.put("patientId", appointment.getPatientId());
    view.put("patientName", patient == null ? null : patient.getName());
    view.put("patientPhone", patient == null ? null : patient.getPhone());
    view.put("startsAt", appointment.getStartsAt());
    view.put("durationMin", appointment.getDurationMin());
    view.put("kind", appointment.getKind());
    view.put("status", appointment.getStatus());
    view.put("notes", appointment.getNotes());
    view.put("createdAt", appointment.getCreatedAt());
    view.put("updatedAt", appointment.getUpdatedAt());
    return view;
  }

  private Map<String, Object> feeView(MonthlyFee fee, String today) {
    Patient patient = patients.findById(fee.getPatientId()).orElse(null);
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", fee.getId());
    view.put("patientId", fee.getPatientId());
    view.put("patientName", patient == null ? null : patient.getName());
    view.put("patientPhone", patient == null ? null : patient.getPhone());
    view.put("patientStatus", patient == null ? null : patient.getStatus());
    view.put("competence", fee.getCompetence());
    view.put("amountCents", fee.getAmountCents());
    view.put("dueDate", fee.getDueDate());
    view.put("status", fee.getStatus());
    view.put("paidAt", fee.getPaidAt());
    view.put("viewStatus", feeViewStatus(fee, today));
    return view;
  }

  private Map<String, Object> messageView(MessageLog log) {
    Patient patient = log.getPatientId() == null ? null : patients.findById(log.getPatientId()).orElse(null);
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", log.getId());
    view.put("kind", log.getKind());
    view.put("patientId", log.getPatientId());
    view.put("patientName", patient == null ? null : patient.getName());
    view.put("appointmentId", log.getAppointmentId());
    view.put("feeId", log.getFeeId());
    view.put("phone", log.getPhone());
    view.put("body", log.getBody());
    view.put("status", log.getStatus());
    view.put("error", log.getError());
    view.put("providerId", log.getProviderId());
    view.put("createdAt", log.getCreatedAt());
    view.put("updatedAt", log.getUpdatedAt());
    return view;
  }

  private String parseKind(String value) {
    return KINDS.contains(value) ? value : "individual";
  }

  private String text(Map<String, Object> body, String key) {
    Object value = body.get(key);
    return value == null ? "" : String.valueOf(value).trim();
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private double number(Object value, double fallback) {
    if (value == null || String.valueOf(value).isBlank()) return fallback;
    try {
      return Double.parseDouble(String.valueOf(value).replace(",", "."));
    } catch (NumberFormatException error) {
      return fallback;
    }
  }

  private int clampDueDay(double value) {
    int day = (int) value;
    if (day < 1) return 1;
    if (day > 28) return 28;
    return day;
  }

  private String pad(int day) {
    return day < 10 ? "0" + day : String.valueOf(day);
  }
}
