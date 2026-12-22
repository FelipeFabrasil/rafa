package br.rafapilates;

import br.rafapilates.migrate.H2ToPostgresMigrator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class RafaPilatesApplication {
  public static void main(String[] args) {
    if (H2ToPostgresMigrator.isMigrateCommand(args)) {
      System.exit(H2ToPostgresMigrator.run(args));
    }
    SpringApplication.run(RafaPilatesApplication.class, args);
  }
}
