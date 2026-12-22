package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class StudioFlowTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired AppointmentRepository appointments;
  @Autowired EvolutionNoteRepository notes;
  @Autowired MessageLogRepository messages;

  @Test
  void studioFlowsKeepWorkingWhenEvolutionIsMissing() throws Exception {
    Cookie session = login();

    mvc.perform(get("/api/dashboard").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.evolution.configured").value(false))
        .andExpect(jsonPath("$.whatsappConnected").value(false));

    JsonNode fees = read(mvc.perform(get("/api/fees").cookie(session)).andExpect(status().isOk()).andReturn());
    assertThat(fees.findValuesAsText("viewStatus")).contains("pago", "vence_em_breve", "atrasado", "pendente");

    String tomorrow = clock.addDaysISO(clock.todayISO(), 1);
    MvcResult created =
        mvc.perform(
                post("/api/appointments")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"patientId":1,"date":"%s","time":"15:00","durationMin":50,"kind":"individual","notes":"verificacao"}
                        """
                            .formatted(tomorrow)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appointment.status").value("agendado"))
            .andExpect(jsonPath("$.mensagem.status").value("falhou"))
            .andReturn();
    long appointmentId = mapper.readTree(created.getResponse().getContentAsString()).path("appointment").path("id").asLong();
    assertThat(appointments.findById(appointmentId)).isPresent();
    assertThat(appointments.findById(appointmentId).orElseThrow().getStatus()).isEqualTo("agendado");

    String later = clock.addDaysISO(clock.todayISO(), 2);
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

    long notesBefore = notes.countByPatientId(1L);
    mvc.perform(
            post("/api/patients/1/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Verificação","content":"Paciente evoluiu bem na sessão de verificação.","painLevel":1}
                    """
                        .formatted(clock.todayISO())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").value("Paciente evoluiu bem na sessão de verificação."));
    assertThat(notes.countByPatientId(1L)).isEqualTo(notesBefore + 1);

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
