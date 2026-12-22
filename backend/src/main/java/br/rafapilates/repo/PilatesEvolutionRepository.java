package br.rafapilates.repo;

import br.rafapilates.domain.PilatesEvolution;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PilatesEvolutionRepository extends JpaRepository<PilatesEvolution, Long> {
  List<PilatesEvolution> findByPatientIdOrderBySessionDateDescIdDesc(Long patientId);

  long countByPatientId(Long patientId);
}
