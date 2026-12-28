package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.domain.Patient;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.service.PhoneNumbers;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
class CadastroTelefoneTest {
  private static final String ERRO_DDD = "Informe o WhatsApp com DDD, por exemplo 11 97000-0000.";
  private static final String SEM_DDD = "970000008";

  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-cadastro-telefone;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired PatientRepository patients;
  @Autowired MonthlyFeeRepository fees;

  private Cookie session;

  @BeforeEach
  void setUp() throws Exception {
    fees.deleteAll();
    patients.deleteAll();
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

  @ParameterizedTest
  @ValueSource(
      strings = {
        "11970000001", "(11) 97000-0002", "11 3000-0003", "+55 11 97000-0005", "551130000006", "55 97000-0013"
      })
  void createAcceptsPhoneWithDdd(String phone) throws Exception {
    create(phone, "aluno").andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(phone));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "970000008",
        "97000-0007",
        "3000-0009",
        "011 97000-0011",
        "11 97000-0015 / 11 97000-0016",
        "11 9700-018",
        "nao tem",
        "+55 97000-0013",
        "+55 3000-0014",
        "(+55) 97000-0013",
        "+ 55 97000-0013"
      })
  void createRejectsPhoneWithoutDddForAlunoAndPaciente(String phone) throws Exception {
    for (String kind : new String[] {"aluno", "paciente"}) {
      create(phone, kind).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value(ERRO_DDD));
    }
    assertThat(patients.count()).isZero();
    assertThat(fees.count()).isZero();
  }

  @Test
  void createKeepsAskingForNameAndPhoneWhenPhoneIsEmpty() throws Exception {
    create("  ", "aluno")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.erro").value("Informe nome e telefone"));
  }

  @Test
  void updateKeepsOldPhoneWithoutDddWhenItDoesNotChange() throws Exception {
    Patient old = savedPatient(SEM_DDD, null);

    update(old, "Nome Novo", " " + SEM_DDD + " ", "paciente", "inativo").andExpect(status().isOk());

    Patient saved = patients.findById(old.getId()).orElseThrow();
    assertThat(saved.getName()).isEqualTo("Nome Novo");
    assertThat(saved.getKind()).isEqualTo("paciente");
    assertThat(saved.getStatus()).isEqualTo("inativo");
    assertThat(saved.getPhone()).isEqualTo(SEM_DDD);
  }

  @ParameterizedTest
  @ValueSource(strings = {"970000009", "+55 97000-0013"})
  void updateRejectsChangedPhoneWithoutDddAndSavesNothing(String phone) throws Exception {
    for (String kind : new String[] {"aluno", "paciente"}) {
      Patient current = savedPatient("11970000001", kind);

      update(current, "Nome Novo", phone, kind, "inativo")
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.erro").value(ERRO_DDD));

      Patient saved = patients.findById(current.getId()).orElseThrow();
      assertThat(saved.getName()).isEqualTo("Pessoa Teste");
      assertThat(saved.getStatus()).isEqualTo("ativo");
      assertThat(saved.getPhone()).isEqualTo("11970000001");
    }
  }

  @Test
  void updateAcceptsOldPhoneCorrectedWithDdd() throws Exception {
    Patient old = savedPatient(SEM_DDD, "aluno");

    update(old, "Pessoa Teste", "11 97000-0008", "aluno", "ativo").andExpect(status().isOk());

    assertThat(patients.findById(old.getId()).orElseThrow().getPhone()).isEqualTo("11 97000-0008");
  }

  @Test
  void updateIgnoresEmptyPhoneAndKeepsTheSavedOne() throws Exception {
    Patient current = savedPatient("11970000001", "aluno");

    update(current, "Nome Novo", "", "aluno", "ativo").andExpect(status().isOk());

    Patient saved = patients.findById(current.getId()).orElseThrow();
    assertThat(saved.getName()).isEqualTo("Nome Novo");
    assertThat(saved.getPhone()).isEqualTo("11970000001");
  }

  @Test
  void sendingDoesNotGuessTheDdd() {
    assertThat(PhoneNumbers.normalizeWhatsAppNumber(SEM_DDD)).isNull();
  }

  private ResultActions create(String phone, String kind) throws Exception {
    return mvc.perform(
        post("/api/patients")
            .cookie(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("name", "Pessoa Teste", "phone", phone, "kind", kind))));
  }

  private ResultActions update(Patient patient, String name, String phone, String kind, String status)
      throws Exception {
    return mvc.perform(
        put("/api/patients/" + patient.getId())
            .cookie(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                mapper.writeValueAsString(
                    Map.of("name", name, "phone", phone, "kind", kind, "status", status))));
  }

  private Patient savedPatient(String phone, String kind) {
    Patient patient = new Patient();
    patient.setName("Pessoa Teste");
    patient.setPhone(phone);
    patient.setKind(kind);
    patient.setCreatedAt(clock.nowLocalDateTime());
    return patients.save(patient);
  }
}
