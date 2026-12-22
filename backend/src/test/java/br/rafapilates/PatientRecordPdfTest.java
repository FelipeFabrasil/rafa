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
class PatientRecordPdfTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-paciente-pdf;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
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
  void pacientePdfUsesSavedEvolutionAndAlunoCannotDownloadIt() throws Exception {
    long paciente = createPerson("Ana Beatriz Costa", "paciente");
    long aluno = createPerson("Bruno Henrique Lima", "aluno");

    mvc.perform(
            post("/api/patients/" + paciente + "/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Rafaela Mendes","content":"Melhora na consciência da pelve neutra.","painLevel":2}
                    """
                        .formatted(clock.todayISO())))
        .andExpect(status().isOk());

    MvcResult pdf =
        mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").cookie(session))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("prontuario-ana-beatriz-costa.pdf")))
            .andReturn();

    byte[] bytes = pdf.getResponse().getContentAsByteArray();
    assertThat(bytes).startsWith("%PDF".getBytes());
    try (PDDocument document = Loader.loadPDF(bytes)) {
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("PRONTUÁRIO");
      assertThat(text).contains("Ana Beatriz Costa");
      assertThat(text).contains("Melhora na consciência da pelve neutra.");
      assertThat(text).contains("Rafaela Mendes");
      assertThat(text).contains("Dor 2/10");
      assertThat(text).doesNotContain("Sessão inventada");
    }

    mvc.perform(get("/api/patients/" + aluno + "/prontuario.pdf").cookie(session))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("A evolução clínica é do paciente de fisioterapia. O aluno usa a ficha de evolução diária de Pilates."));

    mvc.perform(get("/api/patients/" + paciente + "/pilates-ficha.pdf").cookie(session))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("A ficha de evolução diária de Pilates é só para aluno."));
  }

  @Test
  void datedPdfKeepsOnlyThatDayAndFullPdfStaysComplete() throws Exception {
    long paciente = createPerson("Helena Prado", "paciente");
    String day = "2026-12-12";
    String other = "2026-12-11";

    mvc.perform(
            post("/api/patients/" + paciente + "/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Rafaela Mendes","content":"Evolução do dia 12. Melhora da mobilidade cervical.","painLevel":3}
                    """
                        .formatted(day)))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/patients/" + paciente + "/notes")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"recordedAt":"%s","professional":"Rafaela Mendes","content":"Evolução do dia 11, fora da busca.","painLevel":4}
                    """
                        .formatted(other)))
        .andExpect(status().isOk());

    MvcResult dated =
        mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").param("date", day).cookie(session))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/pdf"))
            .andExpect(
                header()
                    .string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("prontuario-helena-prado-2026-12-12.pdf")))
            .andReturn();
    try (PDDocument document = Loader.loadPDF(dated.getResponse().getContentAsByteArray())) {
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Helena Prado");
      assertThat(text).contains("EVOLUÇÃO DE 12/12/2026");
      assertThat(text).contains("Evolução do dia 12. Melhora da mobilidade cervical.");
      assertThat(text).contains("Dor 3/10");
      assertThat(text).doesNotContain("Evolução do dia 11");
      assertThat(text).doesNotContain("HISTÓRICO DE EVOLUÇÃO");
    }

    MvcResult full =
        mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").cookie(session))
            .andExpect(status().isOk())
            .andExpect(
                header()
                    .string("Content-Disposition", org.hamcrest.Matchers.containsString("prontuario-helena-prado.pdf")))
            .andReturn();
    try (PDDocument document = Loader.loadPDF(full.getResponse().getContentAsByteArray())) {
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("HISTÓRICO DE EVOLUÇÃO");
      assertThat(text).contains("Evolução do dia 12. Melhora da mobilidade cervical.");
      assertThat(text).contains("Evolução do dia 11, fora da busca.");
    }

    mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").param("date", "2026-12-10").cookie(session))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.erro").value("Nenhuma evolução registrada em 10/12/2026."));

    mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").param("date", "12/12/2026").cookie(session))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Data inválida"));
  }

  @Test
  void pacienteWithoutNotesStillGetsNamedSheet() throws Exception {
    long paciente = createPerson("Camila Duarte", "paciente");
    MvcResult pdf =
        mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").cookie(session))
            .andExpect(status().isOk())
            .andReturn();
    try (PDDocument document = Loader.loadPDF(pdf.getResponse().getContentAsByteArray())) {
      assertThat(document.getNumberOfPages()).isEqualTo(1);
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Camila Duarte");
      assertThat(text).contains("Nenhuma evolução registrada ainda.");
      assertThat(text).doesNotContain("Melhora");
    }
  }

  @Test
  void longHistoryPaginatesWithoutInventingNotes() throws Exception {
    long paciente = createPerson("Diego Martins", "paciente");
    for (int i = 0; i < 16; i++) {
      mvc.perform(
              post("/api/patients/" + paciente + "/notes")
                  .cookie(session)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"recordedAt":"%s","professional":"Rafaela Mendes","content":"Evolução salva %d. Paciente relata resposta estável ao longo da sessão, com mobilidade mantida e orientação para casa. Texto longo o bastante para ocupar várias linhas no prontuário e forçar a paginação quando o histórico cresce.","painLevel":1}
                      """
                          .formatted(clock.addDaysISO(clock.todayISO(), -i), i + 1)))
          .andExpect(status().isOk());
    }

    MvcResult pdf =
        mvc.perform(get("/api/patients/" + paciente + "/prontuario.pdf").cookie(session))
            .andExpect(status().isOk())
            .andReturn();
    try (PDDocument document = Loader.loadPDF(pdf.getResponse().getContentAsByteArray())) {
      assertThat(document.getNumberOfPages()).isGreaterThan(1);
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("Diego Martins");
      assertThat(text).contains("Evolução salva 1");
      assertThat(text).contains("Evolução salva 16");
      assertThat(text).doesNotContain("Evolução salva 17");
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
