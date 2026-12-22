package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.EvolutionNote;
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
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeedService {
  private final RafaProperties properties;
  private final PatientRepository patients;
  private final EvolutionNoteRepository notes;
  private final PilatesEvolutionRepository pilatesEvolutions;
  private final AppointmentRepository appointments;
  private final MonthlyFeeRepository fees;
  private final MessageLogRepository messages;
  private final StudioClock clock;

  public SeedService(
      RafaProperties properties,
      PatientRepository patients,
      EvolutionNoteRepository notes,
      PilatesEvolutionRepository pilatesEvolutions,
      AppointmentRepository appointments,
      MonthlyFeeRepository fees,
      MessageLogRepository messages,
      StudioClock clock) {
    this.properties = properties;
    this.patients = patients;
    this.notes = notes;
    this.pilatesEvolutions = pilatesEvolutions;
    this.appointments = appointments;
    this.fees = fees;
    this.messages = messages;
    this.clock = clock;
  }

  @PostConstruct
  public void seedOnStartup() {
    if (properties.isSeedDemo()) {
      seedDemoData(false);
    }
  }

  @Transactional
  public boolean seedDemoData(boolean force) {
    if (!force && patients.count() > 0) {
      return false;
    }

    messages.deleteAll();
    fees.deleteAll();
    appointments.deleteAll();
    pilatesEvolutions.deleteAll();
    notes.deleteAll();
    patients.deleteAll();

    String today = clock.todayISO();
    String competence = clock.currentCompetence();
    String created = clock.nowLocalDateTime();

    List<Long> ids = new ArrayList<>();
    ids.add(savePatient("Ana Beatriz Costa", "11900000001", "ana.costa@exemplo.local", "1991-04-12",
        "Queixa de dor lombar leve após longos períodos sentada. Sem cirurgias recentes. Objetivo: mobilidade e fortalecimento de core.",
        "ativo", PersonKinds.PACIENTE, created));
    ids.add(savePatient("Bruno Henrique Lima", "11900000002", "bruno.lima@exemplo.local", "1986-09-03",
        "Retorno ao exercício após pausa. Relata rigidez em ombros. Objetivo: postura e condicionamento.",
        "ativo", PersonKinds.ALUNO, created));
    ids.add(savePatient("Camila Duarte", "11900000003", "camila.duarte@exemplo.local", "1998-01-22",
        "Pós-parto há 8 meses, liberada para atividade. Objetivo: fortalecimento de assoalho pélvico e estabilidade.",
        "ativo", PersonKinds.PACIENTE, created));
    ids.add(savePatient("Diego Martins", "11900000004", "diego.martins@exemplo.local", "1979-11-30",
        "Histórico de condromalácia patelar controlada. Evitar impacto. Objetivo: fortalecimento de membros inferiores.",
        "ativo", PersonKinds.PACIENTE, created));
    ids.add(savePatient("Elena Souza", "11900000005", "elena.souza@exemplo.local", "2001-07-18",
        "Praticante iniciante, sem restrições relatadas. Objetivo: flexibilidade e consciência corporal.",
        "ativo", PersonKinds.ALUNO, created));
    ids.add(savePatient("Fabio Nogueira", "11900000006", "fabio.nogueira@exemplo.local", "1990-02-09",
        "Aluno inativo. Último ciclo encerrado a pedido.",
        "inativo", PersonKinds.ALUNO, created));

    saveNote(ids.get(0), clock.addDaysISO(today, -14),
        "Primeira sessão: avaliação de mobilidade de quadril e coluna. Dor lombar 4/10 ao final do dia. Iniciado trabalho de respiração e ativação de transverso.",
        4, created);
    saveNote(ids.get(0), clock.addDaysISO(today, -7),
        "Melhora na consciência da pelve neutra. Dor lombar reduzida para 2/10. Progrediu para ponte e Hundred com boa execução.",
        2, created);
    saveNote(ids.get(2), clock.addDaysISO(today, -10),
        "Sessão focada em ativação de assoalho pélvico e estabilidade de tronco. Sem desconforto. Combinado evitar flexão excessiva de tronco nesta fase.",
        0, created);
    saveNote(ids.get(3), clock.addDaysISO(today, -3),
        "Joelho estável durante agachamento no reformer com carga leve. Sem crepitação dolorosa. Mantida restrição de impacto.",
        1, created);
    savePilatesEvolution(ids.get(1), clock.addDaysISO(today, -7), "REFORMER,ALONG,FORT,MMSS",
        "Boa estabilidade escapular. Progredir carga no reformer.", "Rafaela Mendes", created);
    savePilatesEvolution(ids.get(4), clock.addDaysISO(today, -2), "SOLO,CADEIA_POST,GLUTEO,ABDOMEN",
        "Consciência corporal em evolução. Manter ênfase em cadeia posterior.", "Rafaela Mendes", created);

    int mondayOffset = clock.weekdayMondayIndex(today);
    Object[][] weekSlots = {
      {0, 0, "08:00", "individual", "Sessão de lombar"},
      {1, 0, "09:00", "individual", null},
      {2, 1, "10:00", "individual", "Pós-parto"},
      {4, 1, "18:00", "grupo", null},
      {1, 1, "18:00", "grupo", "Turma de Pilates"},
      {3, 2, "07:30", "individual", "Joelho"},
      {4, 2, "17:00", "grupo", null},
      {1, 3, "08:00", "individual", null},
      {2, 4, "09:30", "individual", null},
      {4, 4, "16:00", "individual", null},
    };
    for (Object[] slot : weekSlots) {
      int patientIndex = (Integer) slot[0];
      int weekday = (Integer) slot[1];
      String date = clock.addDaysISO(today, weekday - mondayOffset);
      String status = date.compareTo(today) < 0 ? "realizado" : "agendado";
      saveAppointment(ids.get(patientIndex), date + "T" + slot[2], (String) slot[3], status, (String) slot[4], created);
    }
    saveAppointment(ids.get(0), today + "T19:00", "individual", "agendado", "Horário de demonstração", created);

    saveFee(ids.get(0), competence, 32000, clock.addDaysISO(today, -2), "pago", clock.addDaysISO(today, -3) + "T10:00", created);
    saveFee(ids.get(1), competence, 32000, clock.addDaysISO(today, 2), "pendente", null, created);
    saveFee(ids.get(2), competence, 28000, clock.addDaysISO(today, -5), "pendente", null, created);
    saveFee(ids.get(3), competence, 32000, today, "pendente", null, created);
    saveFee(ids.get(4), competence, 28000, clock.addDaysISO(today, 10), "pendente", null, created);
    return true;
  }

  private Long savePatient(
      String name,
      String phone,
      String email,
      String birthDate,
      String anamnesis,
      String status,
      String kind,
      String created) {
    Patient patient = new Patient();
    patient.setName(name);
    patient.setPhone(phone);
    patient.setEmail(email);
    patient.setBirthDate(birthDate);
    patient.setAnamnesis(anamnesis);
    patient.setStatus(status);
    patient.setKind(kind);
    patient.setCreatedAt(created);
    return patients.save(patient).getId();
  }

  private void savePilatesEvolution(
      Long patientId, String sessionDate, String entrada, String saida, String signature, String created) {
    PilatesEvolution evolution = new PilatesEvolution();
    evolution.setPatientId(patientId);
    evolution.setSessionDate(sessionDate);
    evolution.setEntrada(entrada);
    evolution.setSaida(saida);
    evolution.setTherapistSignature(signature);
    evolution.setCreatedAt(created);
    pilatesEvolutions.save(evolution);
  }

  private void saveNote(Long patientId, String recordedAt, String content, int pain, String created) {
    EvolutionNote note = new EvolutionNote();
    note.setPatientId(patientId);
    note.setRecordedAt(recordedAt);
    note.setProfessional("Rafaela Mendes");
    note.setContent(content);
    note.setPainLevel(pain);
    note.setCreatedAt(created);
    notes.save(note);
  }

  private void saveAppointment(
      Long patientId, String startsAt, String kind, String status, String notesText, String created) {
    Appointment appointment = new Appointment();
    appointment.setPatientId(patientId);
    appointment.setStartsAt(startsAt);
    appointment.setDurationMin(50);
    appointment.setKind(kind);
    appointment.setStatus(status);
    appointment.setNotes(notesText);
    appointment.setCreatedAt(created);
    appointment.setUpdatedAt(created);
    appointment.setBookedAt(created);
    appointments.save(appointment);
  }

  private void saveFee(
      Long patientId, String competence, int amount, String due, String status, String paidAt, String created) {
    MonthlyFee fee = new MonthlyFee();
    fee.setPatientId(patientId);
    fee.setCompetence(competence);
    fee.setAmountCents(amount);
    fee.setDueDate(due);
    fee.setStatus(status);
    fee.setPaidAt(paidAt);
    fee.setCreatedAt(created);
    fees.save(fee);
  }
}
