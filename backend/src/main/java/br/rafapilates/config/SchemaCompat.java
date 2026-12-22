package br.rafapilates.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Acrescenta a coluna de tipo nos cadastros já gravados. A coluna fica nula:
 * a equipe escolhe paciente ou aluno na edição. Não preenche aluno sozinha,
 * porque o uso atual mistura fisioterapia e Pilates.
 */
@Component
public class SchemaCompat implements ApplicationRunner {
  private final JdbcTemplate jdbc;

  public SchemaCompat(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void run(ApplicationArguments args) {
    jdbc.execute("ALTER TABLE patients ADD COLUMN IF NOT EXISTS kind varchar(255)");
  }
}
