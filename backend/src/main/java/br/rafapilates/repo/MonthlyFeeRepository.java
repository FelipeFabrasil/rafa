package br.rafapilates.repo;

import br.rafapilates.domain.MonthlyFee;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MonthlyFeeRepository extends JpaRepository<MonthlyFee, Long> {
  List<MonthlyFee> findAllByOrderByDueDateAsc();

  Optional<MonthlyFee> findByPatientIdAndCompetence(Long patientId, String competence);

  List<MonthlyFee> findByStatusAndDueDateLessThanEqual(String status, String dueDate);
}
