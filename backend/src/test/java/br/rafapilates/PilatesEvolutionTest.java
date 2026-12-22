package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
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

    mvc.perform(get("/api/patients/" + paciente + "/pilates-ficha.pdf").cookie(session))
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

  @Test
  void alunoPdfUsesSavedSessionsAndPaginatesEveryThree() throws Exception {
    long aluno = createPerson("Elena Souza", "aluno");
    mvc.perform(
            post("/api/patients/" + aluno + "/pilates-evolutions")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"sessionDate":"%s","entrada":["REFORMER","ALONG","MMSS"],"saida":"Boa estabilidade escapular.","therapistSignature":"Rafaela Mendes"}
                    """
                        .formatted(clock.todayISO())))
        .andExpect(status().isOk());
    for (int i = 1; i < 4; i++) {
      mvc.perform(
              post("/api/patients/" + aluno + "/pilates-evolutions")
                  .cookie(session)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"sessionDate":"%s","entrada":["SOLO"],"saida":"Sessão extra %d","therapistSignature":"Rafaela Mendes"}
                      """
                          .formatted(clock.addDaysISO(clock.todayISO(), -i), i)))
          .andExpect(status().isOk());
    }

    MvcResult pdf =
        mvc.perform(get("/api/patients/" + aluno + "/pilates-ficha.pdf").cookie(session))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("ficha-evolucao-pilates-elena-souza.pdf")))
            .andReturn();

    byte[] bytes = pdf.getResponse().getContentAsByteArray();
    assertThat(bytes).startsWith("%PDF".getBytes());
    try (PDDocument document = Loader.loadPDF(bytes)) {
      assertThat(document.getNumberOfPages()).isEqualTo(2);
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("FICHA DE EVOLUÇÃO DIÁRIA PILATES");
      assertThat(text).contains("Elena Souza");
      assertThat(text).contains("REFORMER");
      assertThat(text).contains("ALONG.");
      assertThat(text).contains("Boa estabilidade escapular.");
      assertThat(text).contains("Rafaela Mendes");
      assertThat(text).contains("Sessão extra 3");
    }
  }

  @Test
  void datedSheetKeepsOnlyThatDayAndFullPdfStaysComplete() throws Exception {
    long aluno = createPerson("Iara Nunes", "aluno");
    String day = "2026-12-12";
    String other = "2026-12-11";

    mvc.perform(
            post("/api/patients/" + aluno + "/pilates-evolutions")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"sessionDate":"%s","entrada":["REFORMER","ALONG"],"saida":"Sessão do dia 12 com estabilidade.","therapistSignature":"Rafaela Mendes"}
                    """
                        .formatted(day)))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/patients/" + aluno + "/pilates-evolutions")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"sessionDate":"%s","entrada":["SOLO"],"saida":"Sessão do dia 11 fora da busca.","therapistSignature":"Rafaela Mendes"}
                    """
                        .formatted(other)))
        .andExpect(status().isOk());

    MvcResult dated =
        mvc.perform(get("/api/patients/" + aluno + "/pilates-ficha.pdf").param("date", day).cookie(session))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andExpect(
                header()
                    .string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("ficha-evolucao-pilates-iara-nunes-2026-12-12.pdf")))
            .andReturn();
    try (PDDocument document = Loader.loadPDF(dated.getResponse().getContentAsByteArray())) {
      assertThat(document.getNumberOfPages()).isEqualTo(1);
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Iara Nunes");
      assertThat(text).contains("Sessão do dia 12 com estabilidade.");
      assertThat(text).contains("12/12/2026");
      assertThat(text).contains("REFORMER");
      assertThat(text).doesNotContain("Sessão do dia 11");
      assertThat(text).doesNotContain("11/12/2026");
    }

    MvcResult full =
        mvc.perform(get("/api/patients/" + aluno + "/pilates-ficha.pdf").cookie(session))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("ficha-evolucao-pilates-iara-nunes.pdf")))
            .andReturn();
    try (PDDocument document = Loader.loadPDF(full.getResponse().getContentAsByteArray())) {
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Sessão do dia 12 com estabilidade.");
      assertThat(text).contains("Sessão do dia 11 fora da busca.");
    }

    mvc.perform(get("/api/patients/" + aluno + "/pilates-ficha.pdf").param("date", "2026-12-10").cookie(session))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.erro").value("Nenhuma sessão registrada em 10/12/2026."));
  }

  @Test
  void alunoWithoutSessionsStillGetsABlankSheet() throws Exception {
    long aluno = createPerson("Bruno Henrique Lima", "aluno");
    MvcResult pdf =
        mvc.perform(get("/api/patients/" + aluno + "/pilates-ficha.pdf").cookie(session))
            .andExpect(status().isOk())
            .andReturn();
    try (PDDocument document = Loader.loadPDF(pdf.getResponse().getContentAsByteArray())) {
      assertThat(document.getNumberOfPages()).isEqualTo(1);
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Bruno Henrique Lima");
      assertThat(text).contains("ENTRADA:");
      assertThat(text).doesNotContain("Sessão");
    }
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
