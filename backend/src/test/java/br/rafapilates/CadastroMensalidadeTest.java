package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.domain.MonthlyFee;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.service.MessageService;
import br.rafapilates.service.StudioClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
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
class CadastroMensalidadeTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-cadastro-mensalidade;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired StudioClock clock;
  @Autowired MonthlyFeeRepository fees;
  @Autowired MessageLogRepository messages;
  @Autowired MessageService messageService;

  @Test
  void paidCurrentMonthIsCreatedAsPagoAndSkipsOverdueReminder() throws Exception {
    Cookie session = login();
    LocalDate today = LocalDate.parse(clock.todayISO());
    int dueDay = today.getDayOfMonth() > 10 ? 10 : today.getDayOfMonth();
    long patientId = createPerson(session, "Marina Paga", "11971000001", "aluno", dueDay, true);

    MonthlyFee fee = fees.findByPatientIdAndCompetence(patientId, clock.currentCompetence()).orElseThrow();
    assertThat(fee.getStatus()).isEqualTo("pago");
    assertThat(fee.getPaidAt()).isNotBlank();
    assertThat(fee.getDueDate()).isEqualTo(clock.currentCompetence() + "-" + pad(dueDay));

    messageService.runFeeReminders();
    assertThat(messages.findAll().stream().noneMatch(item -> fee.getId().equals(item.getFeeId()))).isTrue();
  }

  @Test
  void unpaidDueDayAlreadyPassedStartsChargeNextMonth() throws Exception {
    Cookie session = login();
    LocalDate today = LocalDate.parse(clock.todayISO());
    org.junit.jupiter.api.Assumptions.assumeTrue(today.getDayOfMonth() > 1);
    int dueDay = today.getDayOfMonth() > 10 ? 10 : today.getDayOfMonth() - 1;
    long patientId = createPerson(session, "Sofia Proximo", "11971000002", "paciente", dueDay, false);

    assertThat(fees.findByPatientIdAndCompetence(patientId, clock.currentCompetence())).isEmpty();
    String nextCompetence = today.plusMonths(1).withDayOfMonth(1).toString().substring(0, 7);
    MonthlyFee first = fees.findByPatientIdAndCompetence(patientId, nextCompetence).orElseThrow();
    assertThat(first.getStatus()).isEqualTo("pendente");
    assertThat(first.getDueDate()).isEqualTo(nextCompetence + "-" + pad(dueDay));
    assertThat(first.getDueDate().compareTo(clock.todayISO()) > 0).isTrue();

    mvc.perform(
            post("/api/fees/generate")
                .cookie(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"competence":"%s","items":[{"patientId":%d,"amountCents":32000,"dueDay":%d}]}
                    """
                        .formatted(clock.currentCompetence(), patientId, dueDay)))
        .andExpect(status().isOk());
    assertThat(fees.findByPatientIdAndCompetence(patientId, clock.currentCompetence())).isEmpty();

    messageService.runFeeReminders();
    assertThat(messages.findAll().stream().noneMatch(item -> first.getId().equals(item.getFeeId()))).isTrue();
  }

  @Test
  void unpaidDueDayStillAheadKeepsPendingFeeThisMonth() throws Exception {
    Cookie session = login();
    LocalDate today = LocalDate.parse(clock.todayISO());
    org.junit.jupiter.api.Assumptions.assumeTrue(today.getDayOfMonth() <= 28);
    int dueDay = today.getDayOfMonth();
    long patientId = createPerson(session, "Lia Pendente", "11971000003", "aluno", dueDay, false);

    MonthlyFee fee = fees.findByPatientIdAndCompetence(patientId, clock.currentCompetence()).orElseThrow();
    assertThat(fee.getStatus()).isEqualTo("pendente");
    assertThat(fee.getPaidAt()).isNull();
    assertThat(fee.getDueDate()).isEqualTo(clock.currentCompetence() + "-" + pad(dueDay));
    assertThat(fee.getDueDate().compareTo(clock.todayISO()) >= 0).isTrue();
  }

  private long createPerson(
      Cookie session, String name, String phone, String kind, int dueDay, boolean monthPaid)
      throws Exception {
    MvcResult created =
        mvc.perform(
                post("/api/patients")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"name":"%s","phone":"%s","kind":"%s","mensalidade":320,"vencimento":%d,"mensalidadePaga":%s}
                        """
                            .formatted(name, phone, kind, dueDay, monthPaid)))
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
    Cookie cookie = result.getResponse().getCookie("rafa_session");
    assertThat(cookie).isNotNull();
    return cookie;
  }

  private static String pad(int day) {
    return day < 10 ? "0" + day : String.valueOf(day);
  }
}
