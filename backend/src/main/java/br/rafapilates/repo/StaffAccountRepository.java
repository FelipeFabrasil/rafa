package br.rafapilates.repo;

import br.rafapilates.domain.StaffAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffAccountRepository extends JpaRepository<StaffAccount, Long> {
  Optional<StaffAccount> findByUsername(String username);
}
