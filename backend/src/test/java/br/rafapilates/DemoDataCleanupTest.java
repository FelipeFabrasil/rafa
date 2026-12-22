package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;

import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.EvolutionNote;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.domain.PersonKinds;
import br.rafapilates.domain.PilatesEvolution;
import br.rafapilates.domain.StaffAccount;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.repo.PilatesEvolutionRepository;
import br.rafapilates.repo.StaffAccountRepository;
import br.rafapilates.service.DemoDataCleanup;
import br.rafapilates.service.DemoPatients;
import br.rafapilates.service.StudioClock;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class DemoDataCleanupTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-demo-cleanup;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired DemoDataCleanup cleanup;
  @Autowired PatientRepository patients;
  @Autowired EvolutionNoteRepository notes;
  @Autowired PilatesEvolutionRepository pilates;
  @Autowired AppointmentRepository appointments;
  @Autowired MonthlyFeeRepository fees;
  @Autowired MessageLogRepository messages;
  @Autowired StaffAccountRepository accounts;
  @Autowired StudioClock clock;

  @Test
  void removesOnlyKnownDemoRowsAndKeepsRealRecordsAndLogins() {
    Long demoPaciente = savePatient(DemoPatients.ALL.get(0), PersonKinds.PACIENTE, "ativo");
    Long demoAluno = savePatient(DemoPatients.ALL.get(1), PersonKinds.ALUNO, "ativo");
    savePatient(DemoPatients.ALL.get(2), PersonKinds.PACIENTE, "ativo");
    savePatient(DemoPatients.ALL.get(3), PersonKinds.PACIENTE, "ativo");
    savePatient(DemoPatients.ALL.get(4), PersonKinds.ALUNO, "ativo");
    savePatient(DemoPatients.ALL.get(5), PersonKinds.ALUNO, "inativo");

    Patient sameName = new Patient();
    sameName.setName("Ana Beatriz Costa");
    sameName.setPhone("11988887777");
    sameName.setEmail("ana.real@estudio.local");
    sameName.setStatus("ativo");
    sameName.setKind(PersonKinds.PACIENTE);
    sameName.setCreatedAt(clock.nowLocalDateTime());
    Long realId = patients.save(sameName).getId();

    Patient editedDemo = new Patient();
    editedDemo.setName("Camila Duarte");
    editedDemo.setPhone("11900000003");
    editedDemo.setEmail("camila.real@estudio.local");
    editedDemo.setStatus("ativo");
    editedDemo.setKind(PersonKinds.PACIENTE);
    editedDemo.setCreatedAt(clock.nowLocalDateTime());
    Long editedId = patients.save(editedDemo).getId();

    saveNote(demoPaciente);
    saveNote(realId);
    savePilates(demoAluno);
    saveAppointment(demoPaciente);
    saveAppointment(realId);
    saveFee(demoPaciente);
    saveFee(realId);
    saveMessage(demoPaciente, "11900000001");
    saveMessage(realId, "11988887777");

    StaffAccount owner = accounts.findByUsername("rafaela").orElseThrow();
    assertThat(owner.getUsername()).isEqualTo("rafaela");

    assertThat(cleanup.preview()).hasSize(6);

    Map<String, Integer> removed = cleanup.removeKnownDemoRows();
    assertThat(removed.get("patients")).isEqualTo(6);
    assertThat(patients.findById(realId)).isPresent();
    assertThat(patients.findById(editedId)).isPresent();
    assertThat(patients.count()).isEqualTo(2);
    assertThat(notes.countByPatientId(realId)).isEqualTo(1);
    assertThat(notes.countByPatientId(demoPaciente)).isZero();
    assertThat(appointments.findAll()).extracting(Appointment::getPatientId).containsExactly(realId);
    assertThat(fees.findAll()).extracting(MonthlyFee::getPatientId).containsExactly(realId);
    assertThat(messages.findAll()).extracting(MessageLog::getPatientId).containsExactly(realId);
    assertThat(accounts.findByUsername("rafaela")).isPresent();
    assertThat(cleanup.preview()).isEmpty();
  }

  private Long savePatient(DemoPatients.Marker marker, String kind, String status) {
    Patient patient = new Patient();
    patient.setName(marker.name());
    patient.setPhone(marker.phone());
    patient.setEmail(marker.email());
    patient.setStatus(status);
    patient.setKind(kind);
    patient.setCreatedAt(clock.nowLocalDateTime());
    return patients.save(patient).getId();
  }

  private void saveNote(Long patientId) {
    EvolutionNote note = new EvolutionNote();
    note.setPatientId(patientId);
    note.setRecordedAt(clock.todayISO());
    note.setProfessional("Equipe");
    note.setContent("Registro de teste");
    note.setCreatedAt(clock.nowLocalDateTime());
    notes.save(note);
  }

  private void savePilates(Long patientId) {
    PilatesEvolution evolution = new PilatesEvolution();
    evolution.setPatientId(patientId);
    evolution.setSessionDate(clock.todayISO());
    evolution.setTherapistSignature("Equipe");
    evolution.setCreatedAt(clock.nowLocalDateTime());
    pilates.save(evolution);
  }

  private void saveAppointment(Long patientId) {
    Appointment appointment = new Appointment();
    appointment.setPatientId(patientId);
    appointment.setStartsAt(clock.todayISO() + "T10:00");
    appointment.setDurationMin(50);
    appointment.setKind("individual");
    appointment.setStatus("agendado");
    appointment.setCreatedAt(clock.nowLocalDateTime());
    appointment.setUpdatedAt(clock.nowLocalDateTime());
    appointments.save(appointment);
  }

  private void saveFee(Long patientId) {
    MonthlyFee fee = new MonthlyFee();
    fee.setPatientId(patientId);
    fee.setCompetence(clock.currentCompetence());
    fee.setAmountCents(32000);
    fee.setDueDate(clock.todayISO());
    fee.setStatus("pendente");
    fee.setCreatedAt(clock.nowLocalDateTime());
    fees.save(fee);
  }

  private void saveMessage(Long patientId, String phone) {
    MessageLog log = new MessageLog();
    log.setKind("confirmacao");
    log.setPatientId(patientId);
    log.setPhone(phone);
    log.setBody("Mensagem de teste");
    log.setStatus("falhou");
    log.setDedupeKey("teste-" + patientId);
    log.setCreatedAt(clock.nowLocalDateTime());
    log.setUpdatedAt(clock.nowLocalDateTime());
    messages.save(log);
  }
}
