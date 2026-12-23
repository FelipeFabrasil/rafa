package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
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
class StudioFlowTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-studio-flow;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired AppointmentRepository appointments;
  @Autowired EvolutionNoteRepository notes;
  @Autowired MessageLogRepository messages;
  @Autowired MonthlyFeeRepository fees;

  @Test
  void studioFlowsKeepWorkingWhenEvolutionIsMissing() throws Exception {
    Cookie session = login();
    String today = clock.todayISO();
    String competence = clock.currentCompetence();

    long pago = createPerson(session, "Marina Paga", "11970000001", "paciente");
    long breve = createPerson(session, "Rita Breve", "11970000002", "paciente");
    long atrasada = createPerson(session, "Sofia Atraso", "11970000003", "paciente");
    long pendente = createPerson(session, "Lia Pendente", "11970000004", "aluno");
    adjustFee(pago, competence, clock.addDaysISO(today, -2), true);
    adjustFee(breve, competence, clock.addDaysISO(today, 2), false);
    adjustFee(atrasada, competence, clock.addDaysISO(today, -5), false);
    adjustFee(pendente, competence, clock.addDaysISO(today, 10), false);

    mvc.perform(get("/api/dashboard").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.evolution.configured").value(false))
        .andExpect(jsonPath("$.whatsappConnected").value(false));

    JsonNode feeList = read(mvc.perform(get("/api/fees").cookie(session)).andExpect(status().isOk()).andReturn());
    assertThat(feeList.findValuesAsText("viewStatus")).contains("pago", "vence_em_breve", "atrasado", "pendente");

    String farDay = clock.addDaysISO(today, 10);
    MvcResult created =
        mvc.perform(
                post("/api/appointments")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"patientId":%d,"date":"%s","time":"21:15","durationMin":50,"kind":"individual","notes":"verificacao"}
                        """
                            .formatted(pago, farDay)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appointment.status").value("agendado"))
            .andExpect(jsonPath("$.mensagem.status").value("falhou"))
            .andReturn();
    long appointmentId = mapper.readTree(created.getResponse().getContentAsString()).path("appointment").path("id").asLong();
    assertThat(appointments.findById(appointmentId)).isPresent();
    assertThat(appointments.findById(appointmentId).orElseThrow().getStatus()).isEqualTo("agendado");

    String later = clock.addDaysISO(today, 11);
    mvc.perform(
            post("/api/appointments/" + appointmentId + "/reschedule")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"" + later + "\",\"time\":\"16:30\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointment.startsAt").value(later + "T16:30"));

    mvc.perform(
            post("/api/appointments/" + appointmentId + "/status")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"cancelado\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.appointment.status").value("cancelado"));

    long notesBefore = notes.countByPatientId(pago);
    mvc.perform(
            post("/api/patients/" + pago + "/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Verificação","content":"Paciente evoluiu bem na sessão de verificação.","painLevel":1}
                    """
                        .formatted(today)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").value("Paciente evoluiu bem na sessão de verificação."));
    assertThat(notes.countByPatientId(pago)).isEqualTo(notesBefore + 1);

    mvc.perform(post("/api/messages/reminders").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.failed").value(org.hamcrest.Matchers.greaterThan(0)));

    assertThat(messages.findAll().stream().anyMatch(item -> "falhou".equals(item.getStatus()))).isTrue();

    mvc.perform(get("/api/dashboard").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.failedMessages").value(org.hamcrest.Matchers.greaterThan(0)))
        .andExpect(jsonPath("$.staleFailedMessages").value(org.hamcrest.Matchers.greaterThan(0)))
        .andExpect(jsonPath("$.currentFailedMessages").value(0));
  }

  @Test
  void rejectsProtectedRoutesWithoutLogin() throws Exception {
    mvc.perform(get("/api/fees")).andExpect(status().isUnauthorized());
  }

  private long createPerson(Cookie session, String name, String phone, String kind) throws Exception {
    MvcResult created =
        mvc.perform(
                post("/api/patients")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"name":"%s","phone":"%s","kind":"%s"}
                        """
                            .formatted(name, phone, kind)))
            .andExpect(status().isOk())
            .andReturn();
    return mapper.readTree(created.getResponse().getContentAsString()).path("id").asLong();
  }

  private void adjustFee(long patientId, String competence, String dueDate, boolean pago) {
    MonthlyFee fee =
        fees.findByPatientIdAndCompetence(patientId, competence)
            .orElseGet(
                () -> {
                  MonthlyFee created = new MonthlyFee();
                  created.setPatientId(patientId);
                  created.setCompetence(competence);
                  created.setAmountCents(32000);
                  created.setStatus("pendente");
                  created.setCreatedAt(clock.nowLocalDateTime());
                  return created;
                });
    fee.setDueDate(dueDate);
    if (pago) {
      fee.setStatus("pago");
      fee.setPaidAt(clock.nowLocalDateTime());
    }
    fees.save(fee);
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

  private JsonNode read(MvcResult result) throws Exception {
    return mapper.readTree(result.getResponse().getContentAsString());
  }
}
