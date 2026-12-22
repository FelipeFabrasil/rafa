package br.rafapilates.migrate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class H2ToPostgresMigratorTest {
  @TempDir Path tempDir;

  @Test
  void refusesSharedVpsPortsAndOtherDatabases() {
    assertThatThrownBy(
            () ->
                new H2ToPostgresMigrator.Config(
                        "/tmp/rafa",
                        "sa",
                        "",
                        "jdbc:postgresql://127.0.0.1:5433/movimente",
                        "movimente",
                        "x",
                        false)
                    .validate())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("5433");

    assertThatThrownBy(
            () ->
                new H2ToPostgresMigrator.Config(
                        "/tmp/rafa",
                        "sa",
                        "",
                        "jdbc:postgresql://127.0.0.1:5434/movimente",
                        "movimente",
                        "x",
                        false)
                    .validate())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("5434");

    assertThatThrownBy(
            () ->
                new H2ToPostgresMigrator.Config(
                        "/tmp/rafa",
                        "sa",
                        "",
                        "jdbc:postgresql://127.0.0.1:5435/thayse",
                        "movimente",
                        "x",
                        false)
                    .validate())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("thayse");

    assertThatThrownBy(
            () ->
                new H2ToPostgresMigrator.Config(
                        "/tmp/rafa",
                        "sa",
                        "",
                        "jdbc:postgresql://127.0.0.1:5435/evolution",
                        "movimente",
                        "x",
                        false)
                    .validate())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("evolution");
  }

  @Test
  void parsePgUrlReadsHostPortAndDatabase() {
    H2ToPostgresMigrator.ParsedPgUrl parsed =
        H2ToPostgresMigrator.parsePgUrl("jdbc:postgresql://127.0.0.1:5435/movimente");
    assertThat(parsed.host()).isEqualTo("127.0.0.1");
    assertThat(parsed.port()).isEqualTo(5435);
    assertThat(parsed.database()).isEqualTo("movimente");
  }

  @Test
  void copiesStudioTablesAndKeepsH2Intact() throws Exception {
    PgTarget target = PgTarget.fromEnv();
    assumeTrue(target.available(), "Postgres de teste indisponível");

    Path h2Base = tempDir.resolve("rafa");
    seedH2(h2Base);

    H2ToPostgresMigrator.Config config =
        new H2ToPostgresMigrator.Config(
            h2Base.toString(), "sa", "", target.url, target.user, target.password, true);
    H2ToPostgresMigrator.Report report = H2ToPostgresMigrator.migrate(config);

    assertThat(report.copied())
        .containsEntry("patients", 2)
        .containsEntry("evolution_notes", 1)
        .containsEntry("appointments", 1)
        .containsEntry("monthly_fees", 1)
        .containsEntry("message_logs", 1);

    try (Connection pg = DriverManager.getConnection(target.url, target.user, target.password);
        Statement statement = pg.createStatement()) {
      try (ResultSet patient =
          statement.executeQuery("SELECT name, phone FROM patients WHERE id = 7")) {
        assertThat(patient.next()).isTrue();
        assertThat(patient.getString("name")).isEqualTo("Paciente Migrado");
        assertThat(patient.getString("phone")).isEqualTo("11911112222");
      }
      try (ResultSet appointment =
          statement.executeQuery("SELECT booked_at, patient_id FROM appointments WHERE id = 3")) {
        assertThat(appointment.next()).isTrue();
        assertThat(appointment.getString("booked_at")).isEqualTo("2026-12-01T10:00");
        assertThat(appointment.getLong("patient_id")).isEqualTo(7);
      }
      try (ResultSet nextId =
          statement.executeQuery(
              "INSERT INTO patients (name, phone, status, created_at)"
                  + " VALUES ('Novo', '11900000000', 'ativo', '2026-12-22T12:00') RETURNING id")) {
        assertThat(nextId.next()).isTrue();
        assertThat(nextId.getLong(1)).isEqualTo(8);
      }
    }

    try (Connection h2 =
            DriverManager.getConnection(
                H2ToPostgresMigrator.h2JdbcUrl(h2Base), "sa", "");
        Statement statement = h2.createStatement();
        ResultSet count = statement.executeQuery("SELECT COUNT(*) FROM patients")) {
      count.next();
      assertThat(count.getInt(1)).isEqualTo(2);
    }

    H2ToPostgresMigrator.Config again =
        new H2ToPostgresMigrator.Config(
            h2Base.toString(), "sa", "", target.url, target.user, target.password, false);
    assertThatThrownBy(() -> H2ToPostgresMigrator.migrate(again))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("já tem dados");
  }

  private static void seedH2(Path h2Base) throws Exception {
    String url =
        "jdbc:h2:file:"
            + h2Base.toAbsolutePath()
            + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";
    try (Connection h2 = DriverManager.getConnection(url, "sa", "");
        Statement statement = h2.createStatement()) {
      statement.execute(
          """
          CREATE TABLE patients (
            id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
            name varchar(255) NOT NULL,
            phone varchar(255) NOT NULL,
            email varchar(255),
            birth_date varchar(255),
            anamnesis varchar(4000),
            status varchar(255) NOT NULL,
            created_at varchar(255) NOT NULL
          )
          """);
      statement.execute(
          """
          CREATE TABLE evolution_notes (
            id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
            patient_id bigint NOT NULL,
            recorded_at varchar(255) NOT NULL,
            professional varchar(255) NOT NULL,
            content varchar(4000) NOT NULL,
            pain_level integer,
            created_at varchar(255) NOT NULL
          )
          """);
      statement.execute(
          """
          CREATE TABLE appointments (
            id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
            patient_id bigint NOT NULL,
            starts_at varchar(255) NOT NULL,
            duration_min integer NOT NULL,
            kind varchar(255) NOT NULL,
            status varchar(255) NOT NULL,
            notes varchar(255),
            created_at varchar(255) NOT NULL,
            updated_at varchar(255) NOT NULL,
            booked_at varchar(255)
          )
          """);
      statement.execute(
          """
          CREATE TABLE monthly_fees (
            id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
            patient_id bigint NOT NULL,
            competence varchar(255) NOT NULL,
            amount_cents integer NOT NULL,
            due_date varchar(255) NOT NULL,
            status varchar(255) NOT NULL,
            paid_at varchar(255),
            created_at varchar(255) NOT NULL,
            CONSTRAINT monthly_fees_patient_competence UNIQUE (patient_id, competence)
          )
          """);
      statement.execute(
          """
          CREATE TABLE message_logs (
            id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
            kind varchar(255) NOT NULL,
            patient_id bigint,
            appointment_id bigint,
            fee_id bigint,
            phone varchar(255),
            body varchar(2000) NOT NULL,
            status varchar(255) NOT NULL,
            error varchar(1000),
            provider_id varchar(255),
            dedupe_key varchar(255) NOT NULL UNIQUE,
            created_at varchar(255) NOT NULL,
            updated_at varchar(255) NOT NULL
          )
          """);
      statement.execute(
          "INSERT INTO patients (id, name, phone, email, status, created_at) VALUES"
              + " (7, 'Paciente Migrado', '11911112222', 'migrado@exemplo.local', 'ativo',"
              + " '2026-01-01T08:00'),"
              + " (2, 'Outro Paciente', '11933334444', NULL, 'ativo', '2026-01-02T08:00')");
      statement.execute("ALTER TABLE patients ALTER COLUMN id RESTART WITH 8");
      statement.execute(
          "INSERT INTO evolution_notes (id, patient_id, recorded_at, professional, content,"
              + " pain_level, created_at) VALUES (4, 7, '2026-12-01', 'Rafaela', 'Evolução copiada',"
              + " 2, '2026-12-01T09:00')");
      statement.execute(
          "INSERT INTO appointments (id, patient_id, starts_at, duration_min, kind, status, notes,"
              + " created_at, updated_at, booked_at) VALUES (3, 7, '2026-12-23T08:00', 50,"
              + " 'individual', 'agendado', 'lombar', '2026-12-01T10:00', '2026-12-01T10:00',"
              + " '2026-12-01T10:00')");
      statement.execute(
          "INSERT INTO monthly_fees (id, patient_id, competence, amount_cents, due_date, status,"
              + " paid_at, created_at) VALUES (5, 7, '2026-12', 32000, '2026-12-10', 'pago',"
              + " '2026-12-09T11:00', '2026-12-01T08:00')");
      statement.execute(
          "INSERT INTO message_logs (id, kind, patient_id, appointment_id, fee_id, phone, body,"
              + " status, error, provider_id, dedupe_key, created_at, updated_at) VALUES (9,"
              + " 'lembrete', 7, 3, NULL, '11911112222', 'Lembrete copiado', 'enviado', NULL,"
              + " 'abc', 'appt-3', '2026-12-01T10:01', '2026-12-01T10:01')");
    }
  }

  private record PgTarget(String url, String user, String password) {
    static PgTarget fromEnv() {
      String url =
          first(
              System.getenv("MOVIMENTE_PG_TEST_URL"),
              "jdbc:postgresql://127.0.0.1:5432/movimente_migrate_test");
      String user = first(System.getenv("MOVIMENTE_PG_TEST_USER"), "movimente");
      String password = System.getenv("MOVIMENTE_PG_TEST_PASSWORD");
      return new PgTarget(url, user, password == null ? "" : password);
    }

    boolean available() {
      try (Connection ignored = DriverManager.getConnection(url, user, password)) {
        return true;
      } catch (Exception ignored) {
        return false;
      }
    }

    private static String first(String value, String fallback) {
      return value == null || value.isBlank() ? fallback : value;
    }
  }
}
