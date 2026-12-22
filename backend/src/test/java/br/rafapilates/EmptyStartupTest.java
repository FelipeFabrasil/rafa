package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;

import br.rafapilates.repo.AppointmentRepository;
import br.rafapilates.repo.EvolutionNoteRepository;
import br.rafapilates.repo.MessageLogRepository;
import br.rafapilates.repo.MonthlyFeeRepository;
import br.rafapilates.repo.PatientRepository;
import br.rafapilates.repo.PilatesEvolutionRepository;
import br.rafapilates.repo.StaffAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class EmptyStartupTest {
  @DynamicPropertySource
  static void isolatedDb(DynamicPropertyRegistry registry) {
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-empty-start;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired PatientRepository patients;
  @Autowired EvolutionNoteRepository notes;
  @Autowired PilatesEvolutionRepository pilates;
  @Autowired AppointmentRepository appointments;
  @Autowired MonthlyFeeRepository fees;
  @Autowired MessageLogRepository messages;
  @Autowired StaffAccountRepository accounts;

  @Test
  void freshSystemStartsWithoutDemoRowsAndKeepsOwnerLogin() {
    assertThat(patients.count()).isZero();
    assertThat(notes.count()).isZero();
    assertThat(pilates.count()).isZero();
    assertThat(appointments.count()).isZero();
    assertThat(fees.count()).isZero();
    assertThat(messages.count()).isZero();
    assertThat(accounts.findByUsername("rafaela")).isPresent();
  }
}
