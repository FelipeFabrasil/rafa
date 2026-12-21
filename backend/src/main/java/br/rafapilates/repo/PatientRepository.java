package br.rafapilates.repo;

import br.rafapilates.domain.Patient;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientRepository extends JpaRepository<Patient, Long> {
  List<Patient> findAllByOrderByNameAsc();

  List<Patient> findByStatusOrderByNameAsc(String status);
}
