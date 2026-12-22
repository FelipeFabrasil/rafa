package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.domain.Patient;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class BookingRulesTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add("rafa.seed-demo", () -> "false");
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-booking;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired PatientRepository patients;
  @Autowired AppointmentRepository appointments;

  private Cookie session;
  private String day;

  @BeforeEach
  void setUp() throws Exception {
    session = login();
    appointments.deleteAll();
    day = clock.addDaysISO(clock.todayISO(), 20);
  }

  @Test
  void createRequiresPersonKind() throws Exception {
    mvc.perform(
            post("/api/patients")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Sem tipo\",\"phone\":\"11900001111\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Escolha se o cadastro é paciente (fisioterapia) ou aluno (pilates)."));
  }

  @Test
  void pilatesAlunosCanShareTheSameTime() throws Exception {
    long bruno = createPerson("Bruno", "aluno");
    long elena = createPerson("Elena", "aluno");

    book(bruno, day, "18:00").andExpect(status().isOk());
    book(elena, day, "18:00").andExpect(status().isOk());

    JsonNode agenda =
        mapper.readTree(
            mvc.perform(get("/api/appointments?from=" + day + "T00:00&to=" + clock.addDaysISO(day, 1) + "T00:00").cookie(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    long shared =
        java.util.stream.StreamSupport.stream(agenda.spliterator(), false)
            .filter(item -> (day + "T18:00").equals(item.path("startsAt").asText()))
            .count();
    assertThat(shared).isEqualTo(2);
  }

  @Test
  void physioSlotCannotBeShared() throws Exception {
    long ana = createPerson("Ana", "paciente");
    long camila = createPerson("Camila", "paciente");

    book(ana, day, "08:00").andExpect(status().isOk());
    book(camila, day, "08:00")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("fisioterapia")));
  }

  @Test
  void physioAndPilatesMustNotOverlap() throws Exception {
    long ana = createPerson("Ana", "paciente");
    long bruno = createPerson("Bruno", "aluno");

    book(ana, day, "10:00").andExpect(status().isOk());
    book(bruno, day, "10:00")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("fisioterapia")));
    book(bruno, day, "10:30")
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("fisioterapia")));
  }

  @Test
  void samePersonCannotOverlapOwnTimes() throws Exception {
    long bruno = createPerson("Bruno", "aluno");
    book(bruno, day, "09:00").andExpect(status().isOk());
    book(bruno, day, "09:00")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("já tem horário")));
    book(bruno, day, "09:20")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("já tem horário")));
  }

  @Test
  void adjacentSlotsDoNotCollide() throws Exception {
    long ana = createPerson("Ana", "paciente");
    long bruno = createPerson("Bruno", "aluno");
    book(ana, day, "08:00").andExpect(status().isOk());
    book(bruno, day, "08:50").andExpect(status().isOk());
  }

  @Test
  void overlappingPilatesClassesCollideForRafa() throws Exception {
    long bruno = createPerson("Bruno", "aluno");
    long elena = createPerson("Elena", "aluno");
    book(bruno, day, "07:00").andExpect(status().isOk());
    book(elena, day, "07:30")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(org.hamcrest.Matchers.containsString("Rafa")));
  }

  @Test
  void cancelledSlotCanBeReusedAndRescheduleChecksConflicts() throws Exception {
    long ana = createPerson("Ana", "paciente");
    long camila = createPerson("Camila", "paciente");
    long first = idOf(book(ana, day, "11:00").andExpect(status().isOk()).andReturn());

    mvc.perform(
            post("/api/appointments/" + first + "/status")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"cancelado\"}"))
        .andExpect(status().isOk());

    long second = idOf(book(camila, day, "11:00").andExpect(status().isOk()).andReturn());
    book(ana, day, "14:00").andExpect(status().isOk());

    mvc.perform(
            post("/api/appointments/" + second + "/reschedule")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"" + day + "\",\"time\":\"14:00\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void unclassifiedExistingPersonCannotBookUntilKindIsChosen() throws Exception {
    Patient legacy = new Patient();
    legacy.setName("Cadastro antigo");
    legacy.setPhone("11900002222");
    legacy.setStatus("ativo");
    legacy.setCreatedAt(clock.nowLocalDateTime());
    legacy = patients.save(legacy);

    book(legacy.getId(), day, "16:00")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Classifique o cadastro como paciente ou aluno antes de agendar."));

    mvc.perform(
            put("/api/patients/" + legacy.getId())
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Cadastro antigo","phone":"11900002222","status":"ativo"}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Escolha se o cadastro é paciente (fisioterapia) ou aluno (pilates)."));

    mvc.perform(
            put("/api/patients/" + legacy.getId())
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Cadastro antigo","phone":"11900002222","kind":"aluno","status":"ativo"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.kind").value("aluno"));

    book(legacy.getId(), day, "16:00").andExpect(status().isOk());
  }

  @Test
  void appointmentMessageUsesAlunoOrPacienteWording() throws Exception {
    long aluno = createPerson("Bruno", "aluno");
    long paciente = createPerson("Ana", "paciente");
    book(aluno, day, "12:00").andExpect(status().isOk());
    book(paciente, day, "15:00").andExpect(status().isOk());

    JsonNode messages =
        mapper.readTree(
            mvc.perform(get("/api/messages").cookie(session)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString());
    String bodies = messages.toString();
    assertThat(bodies).contains("aula de Pilates");
    assertThat(bodies).contains("sessão de fisioterapia");
  }

  private org.springframework.test.web.servlet.ResultActions book(long personId, String date, String time)
      throws Exception {
    return mvc.perform(
        post("/api/appointments")
            .cookie(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                """
                {"patientId":%d,"date":"%s","time":"%s","durationMin":50,"kind":"individual"}
                """
                    .formatted(personId, date, time)));
  }

  private long createPerson(String name, String kind) throws Exception {
    MvcResult created =
        mvc.perform(
                post("/api/patients")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"name":"%s","phone":"1190000%s","kind":"%s"}
                        """
                            .formatted(name, String.valueOf(System.nanoTime()).substring(8), kind)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.kind").value(kind))
            .andReturn();
    return mapper.readTree(created.getResponse().getContentAsString()).path("id").asLong();
  }

  private long idOf(MvcResult result) throws Exception {
    return mapper.readTree(result.getResponse().getContentAsString()).path("appointment").path("id").asLong();
  }

  private Cookie login() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuario\":\"equipe\",\"senha\":\"rafa123\"}"))
            .andExpect(status().isOk())
            .andReturn();
    Cookie cookie = result.getResponse().getCookie("rafa_session");
    assertThat(cookie).isNotNull();
    return cookie;
  }
}
