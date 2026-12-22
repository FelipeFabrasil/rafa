package br.rafapilates;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.service.StudioClock;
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
class PilatesEvolutionTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add("rafa.seed-demo", () -> "false");
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-pilates-evo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;

  private Cookie session;

  @BeforeEach
  void setUp() throws Exception {
    session = login();
  }

  @Test
  void alunoKeepsHistoryBeyondThreeSessions() throws Exception {
    long aluno = createPerson("Elena", "aluno");
    for (int i = 0; i < 4; i++) {
      mvc.perform(
              post("/api/patients/" + aluno + "/pilates-evolutions")
                  .cookie(session)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"sessionDate":"%s","entrada":["REFORMER","ALONG"],"saida":"Sessão %d","therapistSignature":"Rafaela Mendes"}
                      """
                          .formatted(clock.addDaysISO(clock.todayISO(), -i), i + 1)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.entrada[0]").value("REFORMER"));
    }

    mvc.perform(get("/api/patients/" + aluno + "/pilates-evolutions").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(4));
  }

  @Test
  void pacienteCannotUsePilatesFormAndAlunoCannotUseClinicalNotes() throws Exception {
    long paciente = createPerson("Ana", "paciente");
    long aluno = createPerson("Bruno", "aluno");

    mvc.perform(
            post("/api/patients/" + paciente + "/pilates-evolutions")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"sessionDate":"%s","entrada":["SOLO"],"saida":"não deve gravar","therapistSignature":"Rafaela Mendes"}
                    """
                        .formatted(clock.todayISO())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("A ficha de evolução diária de Pilates é só para aluno."));

    mvc.perform(
            post("/api/patients/" + aluno + "/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Rafaela","content":"não deve gravar no aluno","painLevel":1}
                    """
                        .formatted(clock.todayISO())))
        .andExpect(status().isBadRequest());
  }

  private long createPerson(String name, String kind) throws Exception {
    MvcResult created =
        mvc.perform(
                post("/api/patients")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"name":"%s","phone":"1191111%s","kind":"%s"}
                        """
                            .formatted(name, String.valueOf(System.nanoTime()).substring(8), kind)))
            .andExpect(status().isOk())
            .andReturn();
    return mapper.readTree(created.getResponse().getContentAsString()).path("id").asLong();
  }

  private Cookie login() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuario\":\"equipe\",\"senha\":\"rafa123\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return result.getResponse().getCookie("rafa_session");
  }
}
