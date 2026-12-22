package br.rafapilates.repo;

import br.rafapilates.domain.Appointment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
  List<Appointment> findByStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(
      String startInclusive, String endExclusive);

  List<Appointment> findByStatusAndStartsAtGreaterThanAndStartsAtLessThanEqualOrderByStartsAtAsc(
      String status, String startExclusive, String endInclusive);

  List<Appointment> findByStatus(String status);
}
