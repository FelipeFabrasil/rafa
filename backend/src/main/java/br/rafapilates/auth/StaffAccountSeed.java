package br.rafapilates.auth;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class StaffAccountSeed implements ApplicationRunner {
  private final AuthService auth;

  public StaffAccountSeed(AuthService auth) {
    this.auth = auth;
  }

  @Override
  public void run(ApplicationArguments args) {
    auth.ensureOwnerAccount();
  }
}
