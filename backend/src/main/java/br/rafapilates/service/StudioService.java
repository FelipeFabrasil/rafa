package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.EvolutionNote;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.domain.PersonKinds;
import br.rafapilates.domain.PilatesEvolution;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.repo.PilatesEvolutionRepository;
import br.rafapilates.web.ApiException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudioService {
  private static final Set<String> KINDS = Set.of("individual", "dupla", "grupo");
  private static final Set<String> APPOINTMENT_STATUSES =
      Set.of("agendado", "realizado", "cancelado", "faltou");
  private static final int DEFAULT_AMOUNT_CENTS = 32_000;
  static final List<String> PILATES_ENTRADA =
      List.of(
          "CADILAC",
          "REFORMER",
          "CHAIR",
          "BARREL",
          "SOLO",
          "OUTROS_APARELHO",
          "ALONG",
          "FORT",
          "MMSS",
          "MMII",
          "MOBILIZACAO",
          "CADEIA_ANT",
          "CADEIA_POST",
          "GLUTEO",
          "ABDOMEN",
          "OUTROS_EXERCICIO");

  private final PatientRepository patients;
  private final EvolutionNoteRepository notes;
  private final PilatesEvolutionRepository pilatesEvolutions;
  private final AppointmentRepository appointments;
  private final MonthlyFeeRepository fees;
  private final MessageLogRepository messages;
  private final MessageService messageService;
  private final EvolutionClient evolution;
  private final StudioClock clock;
  private final RafaProperties properties;
  private final PilatesSheetPdf pilatesSheetPdf;
  private final PatientRecordPdf patientRecordPdf;

  public StudioService(
      PatientRepository patients,
      EvolutionNoteRepository notes,
      PilatesEvolutionRepository pilatesEvolutions,
      AppointmentRepository appointments,
      MonthlyFeeRepository fees,
      MessageLogRepository messages,
      MessageService messageService,
      EvolutionClient evolution,
      StudioClock clock,
      RafaProperties properties,
      PilatesSheetPdf pilatesSheetPdf,
      PatientRecordPdf patientRecordPdf) {
    this.patients = patients;
    this.notes = notes;
    this.pilatesEvolutions = pilatesEvolutions;
    this.appointments = appointments;
    this.fees = fees;
    this.messages = messages;
    this.messageService = messageService;
    this.evolution = evolution;
    this.clock = clock;
    this.properties = properties;
    this.pilatesSheetPdf = pilatesSheetPdf;
    this.patientRecordPdf = patientRecordPdf;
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
    view.put("pilatesEvolutionsCount", pilatesEvolutions.countByPatientId(id));
    return view;
  }

  @Transactional
  public Map<String, Object> createPatient(Map<String, Object> body) {
    String name = text(body, "name");
    String phone = text(body, "phone");
    if (name.isBlank() || phone.isBlank()) {
      throw new ApiException(400, "Informe nome e telefone");
    }
    requirePhoneWithDdd(phone);
    String kind = parsePersonKind(text(body, "kind"), true);
    Patient patient = new Patient();
    patient.setName(name);
    patient.setPhone(phone);
    patient.setEmail(blankToNull(text(body, "email")));
    patient.setBirthDate(blankToNull(text(body, "birthDate")));
    patient.setAnamnesis(blankToNull(text(body, "anamnesis")));
    patient.setStatus("ativo");
    patient.setKind(kind);
    patient.setCreatedAt(clock.nowLocalDateTime());
    patients.save(patient);

    int amountCents = cadastroAmountCents(body.get("mensalidade"));
    int dueDay = clampDueDay(number(body.get("vencimento"), 10));
    createCadastroFee(
        patient.getId(),
        amountCents,
        dueDay,
        flag(body.get("mensalidadePaga")));
    return patientView(patient);
  }

  @Transactional
  public Map<String, Object> updatePatient(long id, Map<String, Object> body) {
    Patient patient = requirePatient(id);
    if (!text(body, "name").isBlank()) patient.setName(text(body, "name"));
    String phone = text(body, "phone");
    // Cadastros antigos podem ter telefone sem DDD e ainda precisam ser editados.
    if (!phone.isBlank() && !phone.equals(patient.getPhone().trim())) {
      requirePhoneWithDdd(phone);
      patient.setPhone(phone);
    }
    patient.setEmail(blankToNull(text(body, "email")));
    patient.setBirthDate(blankToNull(text(body, "birthDate")));
    patient.setAnamnesis(blankToNull(text(body, "anamnesis")));
    patient.setStatus("inativo".equals(text(body, "status")) ? "inativo" : "ativo");
    if (!PersonKinds.isKnown(patient.getKind())) {
      patient.setKind(parsePersonKind(text(body, "kind"), true));
    } else if (body.containsKey("kind") && !text(body, "kind").isBlank()) {
      patient.setKind(parsePersonKind(text(body, "kind"), true));
    }
    patients.save(patient);
    return patientView(patient);
  }

  public List<Map<String, Object>> listNotes(long patientId) {
    Patient patient = requirePatient(patientId);
    requirePacienteRecord(patient);
    return notes.findByPatientIdOrderByRecordedAtDescIdDesc(patientId).stream().map(this::noteView).toList();
  }

  @Transactional
  public Map<String, Object> addNote(long patientId, Map<String, Object> body) {
    Patient patient = requirePatient(patientId);
    requirePacienteRecord(patient);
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

  public List<Map<String, Object>> listPilatesEvolutions(long patientId) {
    Patient patient = requirePatient(patientId);
    requireAlunoRecord(patient);
    return pilatesEvolutions.findByPatientIdOrderBySessionDateDescIdDesc(patientId).stream()
        .map(this::pilatesEvolutionView)
        .toList();
  }

  @Transactional
  public Map<String, Object> addPilatesEvolution(long patientId, Map<String, Object> body) {
    Patient patient = requirePatient(patientId);
    requireAlunoRecord(patient);
    String sessionDate = text(body, "sessionDate");
    if (sessionDate.isBlank()) {
      sessionDate = clock.todayISO();
    }
    String signature = text(body, "therapistSignature");
    if (signature.isBlank()) {
      throw new ApiException(400, "Informe a assinatura da fisioterapeuta");
    }
    PilatesEvolution evolution = new PilatesEvolution();
    evolution.setPatientId(patientId);
    evolution.setSessionDate(sessionDate);
    evolution.setEntrada(normalizeEntrada(body.get("entrada")));
    evolution.setSaida(blankToNull(text(body, "saida")));
    evolution.setTherapistSignature(signature);
    evolution.setCreatedAt(clock.nowLocalDateTime());
    pilatesEvolutions.save(evolution);
    return pilatesEvolutionView(evolution);
  }

  public byte[] pilatesSheetPdf(long patientId) {
    return pilatesSheetPdf(patientId, null);
  }

  public byte[] pilatesSheetPdf(long patientId, String date) {
    Patient patient = requirePatient(patientId);
    requireAlunoRecord(patient);
    if (date == null || date.isBlank()) {
      return pilatesSheetPdf.render(
          patient.getName(), pilatesEvolutions.findByPatientIdOrderBySessionDateDescIdDesc(patientId));
    }
    String day = requireIsoDate(date);
    List<PilatesEvolution> sessions =
        pilatesEvolutions.findByPatientIdAndSessionDateOrderByIdDesc(patientId, day);
    if (sessions.isEmpty()) {
      throw new ApiException(404, "Nenhuma sessão registrada em " + clock.formatDateBR(day) + ".");
    }
    return pilatesSheetPdf.render(patient.getName(), sessions);
  }

  public String pilatesSheetFilename(long patientId) {
    return pilatesSheetFilename(patientId, null);
  }

  public String pilatesSheetFilename(long patientId, String date) {
    Patient patient = requirePatient(patientId);
    requireAlunoRecord(patient);
    String slug = nameSlug(patient.getName(), "aluno");
    if (date == null || date.isBlank()) {
      return "ficha-evolucao-pilates-" + slug + ".pdf";
    }
    return "ficha-evolucao-pilates-" + slug + "-" + requireIsoDate(date) + ".pdf";
  }

  public byte[] patientRecordPdf(long patientId) {
    return patientRecordPdf(patientId, null);
  }

  public byte[] patientRecordPdf(long patientId, String date) {
    Patient patient = requirePatient(patientId);
    requirePacienteRecord(patient);
    if (date == null || date.isBlank()) {
      return patientRecordPdf.render(
          patient.getName(), notes.findByPatientIdOrderByRecordedAtDescIdDesc(patientId));
    }
    String day = requireIsoDate(date);
    List<EvolutionNote> dayNotes = notes.findByPatientIdAndRecordedAtOrderByIdDesc(patientId, day);
    if (dayNotes.isEmpty()) {
      throw new ApiException(404, "Nenhuma evolução registrada em " + clock.formatDateBR(day) + ".");
    }
    return patientRecordPdf.render(patient.getName(), dayNotes, day);
  }

  public String patientRecordFilename(long patientId) {
    return patientRecordFilename(patientId, null);
  }

  public String patientRecordFilename(long patientId, String date) {
    Patient patient = requirePatient(patientId);
    requirePacienteRecord(patient);
    String slug = nameSlug(patient.getName(), "paciente");
    if (date == null || date.isBlank()) {
      return "prontuario-" + slug + ".pdf";
    }
    return "prontuario-" + slug + "-" + requireIsoDate(date) + ".pdf";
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
    Patient patient = patients.findById(patientId).orElseThrow(() -> new ApiException(400, "Preencha cadastro, data e horário"));
    String date = text(body, "date");
    String time = text(body, "time");
    if (date.isBlank() || time.isBlank()) {
      throw new ApiException(400, "Preencha cadastro, data e horário");
    }
    String startsAt = date + "T" + normalizeTime(time);
    int durationMin = (int) number(body.get("durationMin"), 50);
    assertAgendaFree(patient, startsAt, durationMin, null);
    String now = clock.nowLocalDateTime();
    Appointment appointment = new Appointment();
    appointment.setPatientId(patient.getId());
    appointment.setStartsAt(startsAt);
    appointment.setDurationMin(durationMin);
    appointment.setKind(parseKind(text(body, "kind"), patient.getKind()));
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
    String startsAt = date + "T" + normalizeTime(time);
    Patient booked = requirePatient(appointment.getPatientId());
    assertAgendaFree(booked, startsAt, appointment.getDurationMin(), appointment.getId());
    appointment.setStartsAt(startsAt);
    appointment.setStatus("agendado");
    String now = clock.nowLocalDateTime();
    appointment.setUpdatedAt(now);
    appointment.setBookedAt(now);
    appointments.save(appointment);

    Patient patient = booked;
    MessageService.DispatchResult sent = messageService.notifyAppointment(appointment, patient, true);
    String aviso =
        "enviado".equals(sent.status())
            ? "Horário remarcado e " + PersonKinds.noun(patient.getKind()) + " avisado."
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
    if ("agendado".equals(status)) {
      Patient booked = requirePatient(appointment.getPatientId());
      assertAgendaFree(booked, appointment.getStartsAt(), appointment.getDurationMin(), appointment.getId());
    }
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

  /** Quem ainda não tem mensalidade no mês, com o valor e o dia que a pessoa já paga. */
  @Transactional(readOnly = true)
  public Map<String, Object> feeDraft(String rawCompetence) {
    String competence = requireCompetence(rawCompetence);
    Map<Long, List<MonthlyFee>> feesByPatient =
        fees.findAll().stream().collect(Collectors.groupingBy(MonthlyFee::getPatientId));
    List<Map<String, Object>> rows = new ArrayList<>();
    List<String> alreadyCharged = new ArrayList<>();
    for (Patient patient : patients.findByStatusOrderByNameAsc("ativo")) {
      List<MonthlyFee> own = feesByPatient.getOrDefault(patient.getId(), List.of());
      if (own.stream().anyMatch(fee -> competence.equals(fee.getCompetence()))) {
        alreadyCharged.add(patient.getName());
        continue;
      }
      MonthlyFee base = baseFee(own, competence);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("patientId", patient.getId());
      row.put("patientName", patient.getName());
      row.put("patientKind", patient.getKind());
      row.put("registeredAt", patient.getCreatedAt() == null ? "" : patient.getCreatedAt());
      row.put("amountCents", base == null || base.getAmountCents() <= 0 ? null : base.getAmountCents());
      row.put("dueDay", base == null ? null : LocalDate.parse(base.getDueDate()).getDayOfMonth());
      row.put("hasLaterFee", own.stream().anyMatch(fee -> fee.getCompetence().compareTo(competence) > 0));
      rows.add(row);
    }
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("competence", competence);
    view.put("today", clock.todayISO());
    view.put("reminderDays", properties.getReminderDays());
    view.put("rows", rows);
    view.put("alreadyCharged", alreadyCharged);
    return view;
  }

  @Transactional
  public Map<String, Object> generateFees(Map<String, Object> body) {
    // Uma página aberta antes desta versão ainda manda um valor só para todos.
    if (!(body.get("items") instanceof List<?> items)) {
      throw new ApiException(400, "Esta tela mudou. Atualize a página e abra a lista do mês antes de gerar.");
    }
    String competence = requireCompetence(text(body, "competence"));
    Map<Long, FeeItem> chosen = new LinkedHashMap<>();
    for (Object item : items) {
      FeeItem row = parseFeeItem(item);
      if (chosen.put(row.patient().getId(), row) != null) {
        throw new ApiException(400, row.patient().getName() + " aparece mais de uma vez na lista.");
      }
    }
    if (chosen.isEmpty()) {
      throw new ApiException(400, "Marque ao menos uma pessoa.");
    }

    String today = clock.todayISO();
    int created = 0;
    List<String> leftOut = new ArrayList<>();
    for (FeeItem row : chosen.values()) {
      Patient patient = row.patient();
      String due = competence + "-" + pad(row.dueDay());
      if (!"ativo".equals(patient.getStatus())) {
        leftOut.add(patient.getName() + " (cadastro inativo)");
      } else if (skipOverdueGenerate(patient, competence, due, today)) {
        leftOut.add(patient.getName() + " (entrou depois do vencimento)");
      } else if (createGeneratedFee(patient.getId(), competence, row.amountCents(), due)) {
        created += 1;
      } else {
        leftOut.add(patient.getName() + " (já tinha mensalidade)");
      }
    }
    String month = clock.competenceLabel(competence);
    String aviso =
        switch (created) {
          case 0 -> "Nenhuma mensalidade gerada para " + month + ".";
          case 1 -> "1 mensalidade gerada para " + month + ".";
          default -> created + " mensalidades geradas para " + month + ".";
        };
    if (!leftOut.isEmpty()) {
      aviso += " Fora da geração: " + String.join(", ", leftOut) + ".";
    }
    return Map.of("created", created, "competence", competence, "aviso", aviso);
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

  private void createCadastroFee(Long patientId, int amountCents, int dueDay, boolean monthPaid) {
    String today = clock.todayISO();
    String competence = clock.currentCompetence();
    String dueThisMonth = competence + "-" + pad(dueDay);
    if (monthPaid) {
      createFeeIfMissing(patientId, competence, amountCents, dueThisMonth, "pago", clock.nowLocalDateTime());
      return;
    }
    if (dueThisMonth.compareTo(today) < 0) {
      String nextCompetence = nextCompetence(competence);
      createFeeIfMissing(patientId, nextCompetence, amountCents, nextCompetence + "-" + pad(dueDay));
      return;
    }
    createFeeIfMissing(patientId, competence, amountCents, dueThisMonth);
  }

  private record FeeItem(Patient patient, int amountCents, int dueDay) {}

  private FeeItem parseFeeItem(Object raw) {
    if (!(raw instanceof Map<?, ?> item) || !(item.get("patientId") instanceof Number id)) {
      throw new ApiException(400, "Não foi possível ler a lista. Abra a lista do mês de novo.");
    }
    Patient patient = requirePatient(id.longValue());
    Integer amountCents = wholeNumber(item.get("amountCents"));
    if (amountCents == null || amountCents <= 0) {
      throw new ApiException(400, "Informe o valor de " + patient.getName() + ".");
    }
    Integer dueDay = wholeNumber(item.get("dueDay"));
    if (dueDay == null || dueDay < 1 || dueDay > 28) {
      throw new ApiException(400, "Informe um vencimento de 1 a 28 para " + patient.getName() + ".");
    }
    return new FeeItem(patient, amountCents, dueDay);
  }

  private Integer wholeNumber(Object value) {
    return value instanceof Integer number ? number : null;
  }

  /** A última mensalidade antes do mês. Sem nenhuma, a primeira depois dele, que guarda o valor do cadastro. */
  private MonthlyFee baseFee(List<MonthlyFee> own, String competence) {
    Comparator<MonthlyFee> byMonth = Comparator.comparing(MonthlyFee::getCompetence);
    return own.stream()
        .filter(fee -> fee.getCompetence().compareTo(competence) < 0)
        .max(byMonth)
        .or(() -> own.stream().min(byMonth))
        .orElse(null);
  }

  private boolean createGeneratedFee(Long patientId, String competence, int amountCents, String due) {
    try {
      return createFeeIfMissing(patientId, competence, amountCents, due);
    } catch (DataIntegrityViolationException error) {
      throw new ApiException(409, "Este mês acabou de ser gerado em outra tela. Abra a lista de novo para conferir.");
    }
  }

  private int cadastroAmountCents(Object raw) {
    if (raw == null) {
      return DEFAULT_AMOUNT_CENTS;
    }
    Integer cents = MoneyInput.parseCents(raw);
    if (cents == null) {
      throw new ApiException(400, "Informe o valor da mensalidade, por exemplo 320,00.");
    }
    return cents;
  }

  private String requireCompetence(String value) {
    if (value == null || !value.matches("\\d{4}-(0[1-9]|1[0-2])")) {
      throw new ApiException(400, "Escolha o mês.");
    }
    return value;
  }

  private boolean skipOverdueGenerate(Patient patient, String competence, String due, String today) {
    if (due.compareTo(today) >= 0) {
      return false;
    }
    if (fees.findByPatientIdAndCompetence(patient.getId(), competence).isPresent()) {
      return false;
    }
    String createdDate =
        patient.getCreatedAt() == null || patient.getCreatedAt().length() < 10
            ? ""
            : patient.getCreatedAt().substring(0, 10);
    return createdDate.compareTo(due) > 0;
  }

  private String nextCompetence(String competence) {
    return LocalDate.parse(competence + "-01").plusMonths(1).toString().substring(0, 7);
  }

  private boolean createFeeIfMissing(Long patientId, String competence, int amountCents, String due) {
    return createFeeIfMissing(patientId, competence, amountCents, due, "pendente", null);
  }

  private boolean createFeeIfMissing(
      Long patientId, String competence, int amountCents, String due, String status, String paidAt) {
    if (fees.findByPatientIdAndCompetence(patientId, competence).isPresent()) {
      return false;
    }
    MonthlyFee fee = new MonthlyFee();
    fee.setPatientId(patientId);
    fee.setCompetence(competence);
    fee.setAmountCents(amountCents);
    fee.setDueDate(due);
    fee.setStatus(status);
    fee.setPaidAt(paidAt);
    fee.setCreatedAt(clock.nowLocalDateTime());
    fees.save(fee);
    return true;
  }

  private Patient requirePatient(long id) {
    return patients.findById(id).orElseThrow(() -> new ApiException(404, "Cadastro não encontrado"));
  }

  private void requirePhoneWithDdd(String phone) {
    if (!PhoneNumbers.isValidForCadastro(phone)) {
      throw new ApiException(400, "Informe o WhatsApp com DDD, por exemplo 11 97000-0000.");
    }
  }

  private String requireIsoDate(String date) {
    String value = date == null ? "" : date.trim();
    if (value.isBlank()) {
      throw new ApiException(400, "Informe a data");
    }
    try {
      return LocalDate.parse(value).toString();
    } catch (DateTimeParseException error) {
      throw new ApiException(400, "Data inválida");
    }
  }

  private String nameSlug(String name, String fallback) {
    String slug =
        Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("(^-|-$)", "");
    return slug.isBlank() ? fallback : slug;
  }

  private void requirePacienteRecord(Patient patient) {
    if (PersonKinds.isAluno(patient.getKind())) {
      throw new ApiException(400, "A evolução clínica é do paciente de fisioterapia. O aluno usa a ficha de evolução diária de Pilates.");
    }
  }

  private void requireAlunoRecord(Patient patient) {
    if (!PersonKinds.isAluno(patient.getKind())) {
      throw new ApiException(400, "A ficha de evolução diária de Pilates é só para aluno.");
    }
  }

  private void assertAgendaFree(Patient person, String startsAt, int durationMin, Long ignoreId) {
    List<Appointment> occupying = appointments.findByStatus("agendado");
    Map<Long, Patient> people =
        patients.findAll().stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
    AgendaBookingRules.assertCanBook(person, startsAt, durationMin, ignoreId, occupying, people, clock);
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
    view.put("kind", patient.getKind());
    view.put("createdAt", patient.getCreatedAt());
    return view;
  }

  private Map<String, Object> pilatesEvolutionView(PilatesEvolution evolution) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("id", evolution.getId());
    view.put("patientId", evolution.getPatientId());
    view.put("sessionDate", evolution.getSessionDate());
    view.put("entrada", splitEntrada(evolution.getEntrada()));
    view.put("saida", evolution.getSaida());
    view.put("therapistSignature", evolution.getTherapistSignature());
    view.put("createdAt", evolution.getCreatedAt());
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
    view.put("patientKind", patient == null ? null : patient.getKind());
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
    view.put("patientKind", patient == null ? null : patient.getKind());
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
    view.put("patientKind", patient == null ? null : patient.getKind());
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

  private String parseKind(String value, String personKind) {
    if (PersonKinds.isPaciente(personKind)) {
      return "individual";
    }
    return KINDS.contains(value) ? value : "individual";
  }

  private String parsePersonKind(String value, boolean required) {
    if (PersonKinds.isKnown(value)) {
      return value;
    }
    if (required) {
      throw new ApiException(400, "Escolha se o cadastro é paciente (fisioterapia) ou aluno (pilates).");
    }
    return null;
  }

  private String normalizeTime(String time) {
    String trimmed = time.trim();
    return trimmed.substring(0, Math.min(5, trimmed.length()));
  }

  private String normalizeEntrada(Object raw) {
    LinkedHashSet<String> selected = new LinkedHashSet<>();
    if (raw instanceof List<?> list) {
      for (Object item : list) {
        String code = String.valueOf(item).trim().toUpperCase(Locale.ROOT);
        if (PILATES_ENTRADA.contains(code)) {
          selected.add(code);
        }
      }
    } else if (raw != null && !String.valueOf(raw).isBlank()) {
      for (String part : String.valueOf(raw).split(",")) {
        String code = part.trim().toUpperCase(Locale.ROOT);
        if (PILATES_ENTRADA.contains(code)) {
          selected.add(code);
        }
      }
    }
    return String.join(",", selected);
  }

  private List<String> splitEntrada(String entrada) {
    if (entrada == null || entrada.isBlank()) {
      return List.of();
    }
    List<String> items = new ArrayList<>();
    for (String part : entrada.split(",")) {
      if (!part.isBlank()) items.add(part.trim());
    }
    return items;
  }

  private String text(Map<String, Object> body, String key) {
    Object value = body.get(key);
    return value == null ? "" : String.valueOf(value).trim();
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private boolean flag(Object value) {
    if (value instanceof Boolean bool) {
      return bool;
    }
    if (value == null) {
      return false;
    }
    String text = String.valueOf(value).trim();
    return "true".equalsIgnoreCase(text)
        || "on".equalsIgnoreCase(text)
        || "1".equals(text)
        || "sim".equalsIgnoreCase(text);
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
