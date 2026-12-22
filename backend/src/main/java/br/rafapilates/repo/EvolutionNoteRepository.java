package br.rafapilates.repo;

import br.rafapilates.domain.EvolutionNote;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvolutionNoteRepository extends JpaRepository<EvolutionNote, Long> {
  List<EvolutionNote> findByPatientIdOrderByRecordedAtDescIdDesc(Long patientId);

  List<EvolutionNote> findByPatientIdAndRecordedAtOrderByIdDesc(Long patientId, String recordedAt);

  long countByPatientId(Long patientId);
}
