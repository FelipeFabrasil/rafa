package br.rafapilates.repo;

import br.rafapilates.domain.MessageLog;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageLogRepository extends JpaRepository<MessageLog, Long> {
  Optional<MessageLog> findByDedupeKey(String dedupeKey);

  List<MessageLog> findTop100ByOrderByIdDesc();
}
