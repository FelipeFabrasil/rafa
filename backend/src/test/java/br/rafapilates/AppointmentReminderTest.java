package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;

import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.MessageLog;
import br.rafapilates.domain.Patient;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.service.MessageService;
import br.rafapilates.service.StudioClock;
import br.rafapilates.service.StudioService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class AppointmentReminderTest {
  private static final HttpServer SERVER;
  private static final int PORT;
  private static final AtomicBoolean FAIL_SEND = new AtomicBoolean(false);
  private static final AtomicInteger SENDS = new AtomicInteger();

  static {
    try {
      SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      PORT = SERVER.getAddress().getPort();
      SERVER.createContext(
          "/",
          exchange -> {
            String path = exchange.getRequestURI().getPath();
            byte[] response;
            int status = 200;
            if (path.startsWith("/message/sendText/")) {
              exchange.getRequestBody().readAllBytes();
              SENDS.incrementAndGet();
              if (FAIL_SEND.get()) {
                status = 500;
                response = "{\"error\":\"falha simulada\"}".getBytes(StandardCharsets.UTF_8);
              } else {
                status = 201;
                response =
                    "{\"key\":{\"id\":\"MSG-REMINDER\"},\"status\":\"PENDING\"}"
                        .getBytes(StandardCharsets.UTF_8);
              }
            } else {
              status = 404;
              response = "{\"error\":\"não encontrado\"}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
          });
      SERVER.start();
    } catch (Exception error) {
      throw new ExceptionInInitializerError(error);
    }
  }

  @DynamicPropertySource
  static void evolution(DynamicPropertyRegistry registry) {
    registry.add("rafa.evolution.base-url", () -> "http://127.0.0.1:" + PORT);
    registry.add("rafa.evolution.api-key", () -> "test-key-not-for-ui");
    registry.add("rafa.evolution.instance", () -> "studio-movimente");
    registry.add("rafa.reminders-enabled", () -> "false");
    registry.add("rafa.seed-demo", () -> "false");
    registry.add(
        "spring.datasource.url", () -> "jdbc:h2:mem:rafa-reminder;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
  }

  @Autowired MessageService messages;
  @Autowired StudioService studio;
  @Autowired StudioClock clock;
  @Autowired PatientRepository patients;
  @Autowired AppointmentRepository appointments;
  @Autowired MessageLogRepository messageLogs;

  private Patient patient;

  @AfterAll
  static void stop() {
    SERVER.stop(0);
  }

  @BeforeEach
  void setUp() {
    FAIL_SEND.set(false);
    SENDS.set(0);
    messageLogs.deleteAll();
    appointments.deleteAll();
    patients.deleteAll();
    patient = new Patient();
    patient.setName("Ana Beatriz Costa");
    patient.setPhone("11900000001");
    patient.setStatus("ativo");
    patient.setKind("aluno");
    patient.setCreatedAt(clock.nowLocalDateTime());
    patient = patients.save(patient);
  }

  @Test
  void sendsReminderInsideTwentyFourHourWindow() {
    Appointment appointment = saveAppointment(hoursFromNow(23), hoursFromNow(-48), "agendado");

    MessageService.ReminderSummary summary = messages.runAppointmentReminders();

    assertThat(summary.sent()).isEqualTo(1);
    List<MessageLog> reminders = remindersFor(appointment.getId());
    assertThat(reminders).hasSize(1);
    MessageLog reminder = reminders.get(0);
    assertThat(reminder.getStatus()).isEqualTo("enviado");
    assertThat(reminder.getDedupeKey())
        .isEqualTo("lembrete_horario:" + appointment.getId() + ":" + appointment.getStartsAt());
    assertThat(reminder.getBody()).contains("Studio Movimente");
    assertThat(reminder.getBody()).contains(clock.formatDateTimeBR(appointment.getStartsAt()));
    assertThat(reminder.getBody()).contains("Lembrete:");
    assertThat(reminder.getBody()).contains("aula de Pilates");
  }

  @Test
  void skipsAppointmentOutsideTwentyFourHourWindow() {
    Appointment appointment = saveAppointment(hoursFromNow(30), hoursFromNow(-48), "agendado");

    MessageService.ReminderSummary summary = messages.runAppointmentReminders();

    assertThat(summary.considered()).isZero();
    assertThat(remindersFor(appointment.getId())).isEmpty();
  }

  @Test
  void skipsReminderWhenBookedInsideTwentyFourHours() {
    LocalDateTime start = LocalDateTime.now(StudioClock.TZ).plusHours(8).withSecond(0).withNano(0);
    Map<String, Object> created =
        studio.createAppointment(
            Map.of(
                "patientId",
                patient.getId(),
                "date",
                start.toLocalDate().toString(),
                "time",
                String.format("%02d:%02d", start.getHour(), start.getMinute()),
                "durationMin",
                50,
                "kind",
                "individual"));
    @SuppressWarnings("unchecked")
    Map<String, Object> appointmentView = (Map<String, Object>) created.get("appointment");
    long appointmentId = ((Number) appointmentView.get("id")).longValue();

    MessageService.ReminderSummary summary = messages.runAppointmentReminders();

    assertThat(summary.considered()).isZero();
    assertThat(remindersFor(appointmentId)).isEmpty();
    assertThat(
            messageLogs.findAll().stream()
                .anyMatch(
                    log ->
                        appointmentId == log.getAppointmentId()
                            && "agendamento".equals(log.getKind())))
        .isTrue();
  }

  @Test
  void doesNotSendAfterCancel() {
    Appointment appointment = saveAppointment(hoursFromNow(12), hoursFromNow(-48), "agendado");
    studio.setAppointmentStatus(appointment.getId(), "cancelado");

    MessageService.ReminderSummary summary = messages.runAppointmentReminders();

    assertThat(summary.considered()).isZero();
    assertThat(remindersFor(appointment.getId())).isEmpty();
  }

  @Test
  void doesNotSendDuplicateReminder() {
    Appointment appointment = saveAppointment(hoursFromNow(20), hoursFromNow(-50), "agendado");

    MessageService.ReminderSummary first = messages.runAppointmentReminders();
    int sendsAfterFirst = SENDS.get();
    MessageService.ReminderSummary second = messages.runAppointmentReminders();

    assertThat(first.sent()).isEqualTo(1);
    assertThat(second.sent()).isZero();
    assertThat(second.skipped()).isEqualTo(1);
    assertThat(remindersFor(appointment.getId())).hasSize(1);
    assertThat(SENDS.get()).isEqualTo(sendsAfterFirst);
  }

  @Test
  void retriesFailedReminderOnNextCycle() {
    Appointment appointment = saveAppointment(hoursFromNow(18), hoursFromNow(-40), "agendado");
    FAIL_SEND.set(true);

    MessageService.ReminderSummary failed = messages.runAppointmentReminders();
    assertThat(failed.failed()).isEqualTo(1);
    assertThat(remindersFor(appointment.getId())).hasSize(1);
    assertThat(remindersFor(appointment.getId()).get(0).getStatus()).isEqualTo("falhou");

    FAIL_SEND.set(false);
    MessageService.ReminderSummary retried = messages.runAppointmentReminders();

    assertThat(retried.sent()).isEqualTo(1);
    assertThat(remindersFor(appointment.getId())).hasSize(1);
    assertThat(remindersFor(appointment.getId()).get(0).getStatus()).isEqualTo("enviado");
  }

  @Test
  void rescheduleFollowsNewTimeWithoutRepeatingOldReminder() {
    Appointment appointment = saveAppointment(hoursFromNow(22), hoursFromNow(-50), "agendado");
    messages.runAppointmentReminders();
    String oldStart = appointment.getStartsAt();
    assertThat(remindersFor(appointment.getId())).hasSize(1);

    LocalDateTime moved = LocalDateTime.now(StudioClock.TZ).plusHours(40).withSecond(0).withNano(0);
    studio.rescheduleAppointment(
        appointment.getId(),
        Map.of(
            "date",
            moved.toLocalDate().toString(),
            "time",
            String.format("%02d:%02d", moved.getHour(), moved.getMinute())));

    messages.runAppointmentReminders();
    assertThat(remindersFor(appointment.getId())).hasSize(1);

    Appointment rescheduled = appointments.findById(appointment.getId()).orElseThrow();
    rescheduled.setStartsAt(hoursFromNow(21));
    rescheduled.setBookedAt(hoursFromNow(-48));
    appointments.save(rescheduled);

    messages.runAppointmentReminders();
    List<MessageLog> reminders = remindersFor(appointment.getId());
    assertThat(reminders).hasSize(2);
    assertThat(reminders.stream().map(MessageLog::getDedupeKey))
        .contains(
            "lembrete_horario:" + appointment.getId() + ":" + oldStart,
            "lembrete_horario:" + appointment.getId() + ":" + rescheduled.getStartsAt());

    messages.runAppointmentReminders();
    assertThat(remindersFor(appointment.getId())).hasSize(2);
  }

  private Appointment saveAppointment(String startsAt, String bookedAt, String status) {
    Appointment appointment = new Appointment();
    appointment.setPatientId(patient.getId());
    appointment.setStartsAt(startsAt);
    appointment.setDurationMin(50);
    appointment.setKind("individual");
    appointment.setStatus(status);
    appointment.setCreatedAt(bookedAt);
    appointment.setUpdatedAt(bookedAt);
    appointment.setBookedAt(bookedAt);
    return appointments.save(appointment);
  }

  private String hoursFromNow(int hours) {
    return clock.formatLocalDateTime(
        LocalDateTime.now(StudioClock.TZ).plusHours(hours).withSecond(0).withNano(0));
  }

  private List<MessageLog> remindersFor(long appointmentId) {
    return messageLogs.findAll().stream()
        .filter(
            log ->
                log.getAppointmentId() != null
                    && log.getAppointmentId() == appointmentId
                    && "lembrete_horario".equals(log.getKind()))
        .toList();
  }
}
