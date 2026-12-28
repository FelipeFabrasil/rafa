package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.domain.Patient;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class GerarMensalidadesTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-gerar-mensalidades;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired PatientRepository patients;
  @Autowired MonthlyFeeRepository fees;

  private Cookie session;
  private String previous;
  private String current;
  private String next;
  private String afterNext;

  @BeforeEach
  void setUp() throws Exception {
    fees.deleteAll();
    patients.deleteAll();
    YearMonth month = YearMonth.parse(clock.currentCompetence());
    previous = month.minusMonths(1).toString();
    current = month.toString();
    next = month.plusMonths(1).toString();
    afterNext = month.plusMonths(2).toString();
    session =
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuario\":\"equipe\",\"senha\":\"rafa123\"}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getCookie("rafa_session");
  }

  @Test
  void listUsesTheLatestEarlierFeeOfEachActivePerson() throws Exception {
    long ana = person("Ana");
    fee(ana, previous, 26000, 5);
    fee(ana, current, 28000, 12);
    long bia = person("Bia");
    fee(bia, current, 45000, 28);
    long caio = person("Caio");
    fee(caio, next, 30000, 8);
    long davi = person("Davi");
    fee(davi, current, 0, 15);
    person("Eva");
    long fabio = person("Fábio", "inativo", clock.nowLocalDateTime());
    fee(fabio, current, 32000, 10);

    draft(next)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.reminderDays").value(3))
        .andExpect(jsonPath("$.alreadyCharged.length()").value(1))
        .andExpect(jsonPath("$.alreadyCharged[0]").value("Caio"))
        .andExpect(jsonPath("$.rows.length()").value(4))
        .andExpect(jsonPath("$.rows[0].patientName").value("Ana"))
        .andExpect(jsonPath("$.rows[0].amountCents").value(28000))
        .andExpect(jsonPath("$.rows[0].dueDay").value(12))
        .andExpect(jsonPath("$.rows[1].amountCents").value(45000))
        .andExpect(jsonPath("$.rows[1].dueDay").value(28))
        .andExpect(jsonPath("$.rows[2].patientName").value("Davi"))
        .andExpect(jsonPath("$.rows[2].amountCents").doesNotExist())
        .andExpect(jsonPath("$.rows[2].dueDay").value(15))
        .andExpect(jsonPath("$.rows[3].patientName").value("Eva"))
        .andExpect(jsonPath("$.rows[3].amountCents").doesNotExist());
    assertThat(fees.count()).isEqualTo(6);
  }

  @Test
  void listUsesTheRegistrationFeeWhenItIsLaterThanTheMonth() throws Exception {
    long ana = person("Ana");
    fee(ana, next, 28000, 7);

    draft(current)
        .andExpect(jsonPath("$.rows[0].amountCents").value(28000))
        .andExpect(jsonPath("$.rows[0].dueDay").value(7))
        .andExpect(jsonPath("$.rows[0].hasLaterFee").value(true));
  }

  @Test
  void generatesEachAmountAndCarriesChangesToTheFollowingMonth() throws Exception {
    long ana = person("Ana");
    fee(ana, current, 28000, 10);
    long bia = person("Bia");
    fee(bia, current, 45000, 28);
    long caio = person("Caio");
    fee(caio, next, 30000, 8);
    long unchecked = person("Davi");
    fee(unchecked, current, 32000, 20);

    generate(next, item(ana, 30000, 12), item(bia, 45000, 28), item(caio, 99900, 1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.created").value(2))
        .andExpect(
            jsonPath("$.aviso")
                .value(
                    "2 mensalidades geradas para "
                        + clock.competenceLabel(next)
                        + ". Fora da geração: Caio (já tinha mensalidade)."));

    assertFee(ana, next, 30000, 12);
    assertFee(bia, next, 45000, 28);
    assertFee(caio, next, 30000, 8);
    assertThat(fees.findByPatientIdAndCompetence(unchecked, next)).isEmpty();
    assertFee(ana, current, 28000, 10);

    draft(afterNext)
        .andExpect(jsonPath("$.rows[0].amountCents").value(30000))
        .andExpect(jsonPath("$.rows[0].dueDay").value(12))
        .andExpect(jsonPath("$.rows[3].patientName").value("Davi"))
        .andExpect(jsonPath("$.rows[3].amountCents").value(32000));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "\"dueDay\":10",
        "\"amountCents\":null,\"dueDay\":10",
        "\"amountCents\":0,\"dueDay\":10",
        "\"amountCents\":-100,\"dueDay\":10",
        "\"amountCents\":320.5,\"dueDay\":10",
        "\"amountCents\":\"32000\",\"dueDay\":10",
        "\"amountCents\":99999999999,\"dueDay\":10",
        "\"amountCents\":32000",
        "\"amountCents\":32000,\"dueDay\":0",
        "\"amountCents\":32000,\"dueDay\":29"
      })
  void oneBadRowCreatesNothing(String fields) throws Exception {
    long ana = person("Ana");
    long bia = person("Bia");

    send("/api/fees/generate", """
        {"competence":"%s","items":[{"patientId":%d,"amountCents":28000,"dueDay":10},{"patientId":%d,%s}]}
        """
            .formatted(next, ana, bia, fields))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value(containsString("Bia")));
    assertThat(fees.count()).isZero();
  }

  @Test
  void repeatedOrUnknownPersonCreatesNothing() throws Exception {
    long ana = person("Ana");

    generate(next, item(ana, 28000, 10), item(ana, 30000, 10)).andExpect(status().isBadRequest());
    generate(next, item(ana, 28000, 10), item(ana + 999, 30000, 10)).andExpect(status().isNotFound());
    generate(next).andExpect(status().isBadRequest());
    assertThat(fees.count()).isZero();
  }

  @Test
  void oldSingleAmountRequestIsRefused() throws Exception {
    person("Ana");

    send("/api/fees/generate", "{\"competence\":\"%s\",\"dueDay\":10,\"amount\":320}".formatted(next))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.erro")
                .value("Esta tela mudou. Atualize a página e abra a lista do mês antes de gerar."));
    assertThat(fees.count()).isZero();
  }

  @Test
  void keepsTheLateEntryRuleAndIgnoresInactivePeople() throws Exception {
    long old = person("Ana", "ativo", previous + "-01T09:00");
    long late = person("Bia");
    long inactive = person("Caio", "inativo", previous + "-01T09:00");

    generate(previous, item(old, 28000, 10), item(late, 28000, 10), item(inactive, 28000, 10))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.created").value(1))
        .andExpect(
            jsonPath("$.aviso")
                .value(
                    endsWith("Fora da geração: Bia (entrou depois do vencimento), Caio (cadastro inativo).")));
    assertFee(old, previous, 28000, 10);
    assertThat(fees.count()).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "2027-13", "2027-1", "janeiro"})
  void invalidMonthIsRefused(String competence) throws Exception {
    long ana = person("Ana");

    draft(competence).andExpect(status().isBadRequest());
    generate(competence, item(ana, 28000, 10)).andExpect(status().isBadRequest());
    assertThat(fees.count()).isZero();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "280|28000",
        "R$ 280|28000",
        "r$280,00|28000",
        "1.200|120000",
        "R$ 1.234,50|123450",
        "320,5|32050",
        "320.50|32050",
        "0|0"
      })
  void registrationReadsTheTypedAmount(String typed, int cents) throws Exception {
    register(Map.of("mensalidade", typed)).andExpect(status().isOk());

    assertThat(fees.findAll()).singleElement().extracting(MonthlyFee::getAmountCents).isEqualTo(cents);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "abc", "-50", "320 reais", "1,234.50", "12.34,50", "1.2345", "320,505", "9999999"})
  void registrationRefusesTextThatIsNotAnAmount(String typed) throws Exception {
    register(Map.of("mensalidade", typed))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Informe o valor da mensalidade, por exemplo 320,00."));

    assertThat(patients.count()).isZero();
    assertThat(fees.count()).isZero();
  }

  @Test
  void registrationWithNumberOrWithoutAmountStillWorks() throws Exception {
    register(Map.of("mensalidade", 320.5)).andExpect(status().isOk());
    register(Map.of()).andExpect(status().isOk());

    assertThat(fees.findAll()).extracting(MonthlyFee::getAmountCents).containsExactlyInAnyOrder(32050, 32000);
  }

  private ResultActions draft(String competence) throws Exception {
    return mvc.perform(get("/api/fees/generate/preview").cookie(session).param("competence", competence));
  }

  @SafeVarargs
  private ResultActions generate(String competence, Map<String, Object>... items) throws Exception {
    return send("/api/fees/generate", mapper.writeValueAsString(Map.of("competence", competence, "items", List.of(items))));
  }

  private ResultActions register(Map<String, Object> extra) throws Exception {
    Map<String, Object> body = new HashMap<>(extra);
    body.putAll(Map.of("name", "Ana", "phone", "11970000001", "kind", "aluno"));
    return send("/api/patients", mapper.writeValueAsString(body));
  }

  private ResultActions send(String path, String body) throws Exception {
    return mvc.perform(
        post(path)
            .cookie(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private static Map<String, Object> item(long patientId, int amountCents, int dueDay) {
    return Map.of("patientId", patientId, "amountCents", amountCents, "dueDay", dueDay);
  }

  private long person(String name) {
    return person(name, "ativo", clock.nowLocalDateTime());
  }

  private long person(String name, String status, String createdAt) {
    Patient patient = new Patient();
    patient.setName(name);
    patient.setPhone("11970000001");
    patient.setKind("aluno");
    patient.setStatus(status);
    patient.setCreatedAt(createdAt);
    return patients.save(patient).getId();
  }

  private void fee(long patientId, String competence, int amountCents, int dueDay) {
    MonthlyFee fee = new MonthlyFee();
    fee.setPatientId(patientId);
    fee.setCompetence(competence);
    fee.setAmountCents(amountCents);
    fee.setDueDate("%s-%02d".formatted(competence, dueDay));
    fee.setCreatedAt(clock.nowLocalDateTime());
    fees.save(fee);
  }

  private void assertFee(long patientId, String competence, int amountCents, int dueDay) {
    MonthlyFee fee = fees.findByPatientIdAndCompetence(patientId, competence).orElseThrow();
    assertThat(fee.getAmountCents()).isEqualTo(amountCents);
    assertThat(fee.getDueDate()).isEqualTo("%s-%02d".formatted(competence, dueDay));
    assertThat(fee.getStatus()).isEqualTo("pendente");
  }
}
