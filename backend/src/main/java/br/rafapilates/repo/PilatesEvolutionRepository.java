package br.rafapilates.repo;

import br.rafapilates.domain.PilatesEvolution;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PilatesEvolutionRepository extends JpaRepository<PilatesEvolution, Long> {
  List<PilatesEvolution> findByPatientIdOrderBySessionDateDescIdDesc(Long patientId);

  List<PilatesEvolution> findByPatientIdAndSessionDateOrderByIdDesc(Long patientId, String sessionDate);

  long countByPatientId(Long patientId);
}
