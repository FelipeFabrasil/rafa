package br.rafapilates.migrate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Cópia única do arquivo H2 de produção para o PostgreSQL dedicado do Studio
 * Movimente. Preserva IDs e não altera o arquivo H2.
 */
public final class H2ToPostgresMigrator {
  static final List<String> TABLES =
      List.of(
          "patients",
          "evolution_notes",
          "pilates_evolutions",
          "appointments",
          "monthly_fees",
          "message_logs",
          "staff_accounts");

  private static final Set<String> FORBIDDEN_DATABASES =
      Set.of(
          "thayse",
          "sabrina",
          "deichmann",
          "barbearia",
          "evolution",
          "movimente-evolution",
          "movimente_evolution");

  private static final Set<Integer> FORBIDDEN_PORTS = Set.of(5433, 5434);

  private static final Map<String, String> CREATE_TABLES = createTableSql();

  private H2ToPostgresMigrator() {}

  public static boolean isMigrateCommand(String[] args) {
    if (args == null) {
      return false;
    }
    for (String arg : args) {
      if ("--migrate-from-h2".equals(arg)) {
        return true;
      }
    }
    return false;
  }

  public static int run(String[] args) {
    try {
      Config config = Config.parse(args);
      Report report = migrate(config);
      System.out.println(report.summary());
      return 0;
    } catch (Exception error) {
      System.err.println("Migração recusada: " + error.getMessage());
      return 1;
    }
  }

  public static Report migrate(Config config) throws SQLException {
    config.validate();
    Path h2File = config.h2BasePath();
    if (!Files.exists(Path.of(h2File + ".mv.db")) && !Files.exists(h2File)) {
      throw new IllegalArgumentException("Arquivo H2 não encontrado: " + h2File);
    }

    String h2Url = config.h2JdbcUrl();
    try (Connection h2 = DriverManager.getConnection(h2Url, config.h2User, config.h2Password);
        Connection pg = DriverManager.getConnection(config.pgUrl, config.pgUser, config.pgPassword)) {
      h2.setReadOnly(true);
      pg.setAutoCommit(false);
      try {
        ensurePostgresSchema(pg);
        if (!config.force) {
          refuseIfPostgresHasRows(pg);
        } else {
          truncatePostgres(pg);
        }

        Map<String, Integer> copied = new LinkedHashMap<>();
        for (String table : TABLES) {
          copied.put(table, copyTable(h2, pg, table));
        }
        resetIdentities(pg);
        verifyCounts(h2, pg, copied);
        pg.commit();
        return new Report(copied);
      } catch (Exception error) {
        pg.rollback();
        if (error instanceof SQLException sql) {
          throw sql;
        }
        if (error instanceof RuntimeException runtime) {
          throw runtime;
        }
        throw new SQLException(error.getMessage(), error);
      }
    } catch (SQLException error) {
      if (isH2Locked(error)) {
        throw new SQLException(
            "O arquivo H2 está em uso. Pare o serviço studio-movimente antes de copiar.", error);
      }
      throw error;
    }
  }

  static String h2JdbcUrl(Path h2Base) {
    return "jdbc:h2:file:"
        + h2Base.toAbsolutePath()
        + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;IFEXISTS=TRUE;ACCESS_MODE_DATA=r";
  }

  static Path normalizeH2Path(String raw) {
    String path = raw.trim();
    if (path.endsWith(".mv.db")) {
      path = path.substring(0, path.length() - ".mv.db".length());
    } else if (path.endsWith(".db")) {
      path = path.substring(0, path.length() - ".db".length());
    }
    return Path.of(path);
  }

  static ParsedPgUrl parsePgUrl(String jdbcUrl) {
    if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:postgresql:")) {
      throw new IllegalArgumentException("A URL de destino precisa ser jdbc:postgresql://...");
    }
    String rest = jdbcUrl.substring("jdbc:postgresql:".length());
    if (rest.startsWith("//")) {
      rest = rest.substring(2);
    }
    String hostPortDb = rest;
    int query = hostPortDb.indexOf('?');
    if (query >= 0) {
      hostPortDb = hostPortDb.substring(0, query);
    }
    String host = "localhost";
    int port = 5432;
    String database;
    int slash = hostPortDb.indexOf('/');
    if (slash < 0) {
      database = hostPortDb;
    } else {
      String hostPort = hostPortDb.substring(0, slash);
      database = hostPortDb.substring(slash + 1);
      if (!hostPort.isBlank()) {
        int colon = hostPort.lastIndexOf(':');
        if (colon >= 0 && hostPort.indexOf(']') < colon) {
          host = hostPort.substring(0, colon);
          port = Integer.parseInt(hostPort.substring(colon + 1));
        } else {
          host = hostPort;
        }
      }
    }
    if (database.isBlank()) {
      throw new IllegalArgumentException("A URL do Postgres precisa informar o nome do banco.");
    }
    return new ParsedPgUrl(host, port, database);
  }

  private static void ensurePostgresSchema(Connection pg) throws SQLException {
    try (Statement statement = pg.createStatement()) {
      for (String table : TABLES) {
        statement.execute(CREATE_TABLES.get(table));
      }
      statement.execute(
          "CREATE UNIQUE INDEX IF NOT EXISTS monthly_fees_patient_competence_uidx"
              + " ON monthly_fees (patient_id, competence)");
      statement.execute(
          "CREATE UNIQUE INDEX IF NOT EXISTS message_logs_dedupe_key_uidx ON message_logs (dedupe_key)");
      statement.execute("ALTER TABLE patients ADD COLUMN IF NOT EXISTS kind varchar(255)");
    }
  }

  private static void refuseIfPostgresHasRows(Connection pg) throws SQLException {
    for (String table : TABLES) {
      if (!tableExists(pg, table)) {
        continue;
      }
      try (Statement statement = pg.createStatement();
          ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
        rows.next();
        if (rows.getLong(1) > 0) {
          throw new IllegalStateException(
              "O Postgres já tem dados em "
                  + table
                  + ". A cópia é única. Use --force só se quiser apagar o destino e recopiar.");
        }
      }
    }
  }

  private static void truncatePostgres(Connection pg) throws SQLException {
    try (Statement statement = pg.createStatement()) {
      statement.execute(
          "TRUNCATE TABLE staff_accounts, message_logs, monthly_fees, appointments, pilates_evolutions, evolution_notes, patients"
              + " RESTART IDENTITY");
    }
  }

  private static int copyTable(Connection h2, Connection pg, String table) throws SQLException {
    if (!tableExists(h2, table)) {
      return 0;
    }
    List<String> sourceColumns = columns(h2, table);
    List<String> targetColumns = columns(pg, table);
    List<String> shared = new ArrayList<>();
    for (String column : sourceColumns) {
      if (targetColumns.contains(column)) {
        shared.add(column);
      } else {
        throw new IllegalStateException(
            "Coluna " + table + "." + column + " existe no H2 e falta no Postgres.");
      }
    }
    if (shared.isEmpty()) {
      return 0;
    }

    String columnList = String.join(", ", shared);
    String placeholders = String.join(", ", shared.stream().map(column -> "?").toList());
    String select = "SELECT " + columnList + " FROM " + table + " ORDER BY id";
    String insert = "INSERT INTO " + table + " (" + columnList + ") VALUES (" + placeholders + ")";

    int copied = 0;
    try (Statement read = h2.createStatement();
        ResultSet rows = read.executeQuery(select);
        PreparedStatement write = pg.prepareStatement(insert)) {
      ResultSetMetaData meta = rows.getMetaData();
      while (rows.next()) {
        for (int i = 1; i <= shared.size(); i++) {
          Object value = rows.getObject(i);
          if (value == null) {
            write.setNull(i, meta.getColumnType(i) == Types.NULL ? Types.VARCHAR : meta.getColumnType(i));
          } else {
            write.setObject(i, value);
          }
        }
        write.addBatch();
        copied++;
      }
      if (copied > 0) {
        write.executeBatch();
      }
    }
    return copied;
  }

  private static void resetIdentities(Connection pg) throws SQLException {
    for (String table : TABLES) {
      String sequence;
      try (PreparedStatement lookup = pg.prepareStatement("SELECT pg_get_serial_sequence(?, 'id')")) {
        lookup.setString(1, table);
        try (ResultSet rows = lookup.executeQuery()) {
          rows.next();
          sequence = rows.getString(1);
        }
      }
      if (sequence == null || sequence.isBlank()) {
        continue;
      }
      try (Statement statement = pg.createStatement();
          ResultSet max = statement.executeQuery("SELECT MAX(id) FROM " + table)) {
        max.next();
        long maxId = max.getLong(1);
        boolean hasRows = !max.wasNull();
        String sql =
            hasRows
                ? "SELECT setval('" + sequence.replace("'", "''") + "', " + maxId + ", true)"
                : "SELECT setval('" + sequence.replace("'", "''") + "', 1, false)";
        statement.execute(sql);
      }
    }
  }

  private static void verifyCounts(Connection h2, Connection pg, Map<String, Integer> copied)
      throws SQLException {
    for (String table : TABLES) {
      long source = tableExists(h2, table) ? count(h2, table) : 0;
      long target = count(pg, table);
      if (source != target || source != copied.getOrDefault(table, 0)) {
        throw new IllegalStateException(
            "Contagem diferente em "
                + table
                + ": H2="
                + source
                + " Postgres="
                + target
                + " copiados="
                + copied.get(table));
      }
    }
  }

  private static long count(Connection connection, String table) throws SQLException {
    try (Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
      rows.next();
      return rows.getLong(1);
    }
  }

  private static boolean tableExists(Connection connection, String table) throws SQLException {
    DatabaseMetaData meta = connection.getMetaData();
    try (ResultSet tables = meta.getTables(null, null, table, new String[] {"TABLE"})) {
      if (tables.next()) {
        return true;
      }
    }
    try (ResultSet tables =
        meta.getTables(null, null, table.toUpperCase(Locale.ROOT), new String[] {"TABLE"})) {
      return tables.next();
    }
  }

  private static List<String> columns(Connection connection, String table) throws SQLException {
    List<String> names = new ArrayList<>();
    try (PreparedStatement statement =
        connection.prepareStatement(
            "SELECT column_name FROM information_schema.columns"
                + " WHERE LOWER(table_name) = ? AND LOWER(table_schema) IN ('public', 'PUBLIC')"
                + " ORDER BY ordinal_position")) {
      statement.setString(1, table.toLowerCase(Locale.ROOT));
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          names.add(rows.getString(1).toLowerCase(Locale.ROOT));
        }
      }
    }
    if (names.isEmpty()) {
      try (PreparedStatement statement =
          connection.prepareStatement(
              "SELECT column_name FROM information_schema.columns"
                  + " WHERE LOWER(table_name) = ? ORDER BY ordinal_position")) {
        statement.setString(1, table.toLowerCase(Locale.ROOT));
        try (ResultSet rows = statement.executeQuery()) {
          while (rows.next()) {
            names.add(rows.getString(1).toLowerCase(Locale.ROOT));
          }
        }
      }
    }
    return names;
  }

  private static boolean isH2Locked(SQLException error) {
    String message = String.valueOf(error.getMessage()).toLowerCase(Locale.ROOT);
    return message.contains("already in use")
        || message.contains("locked")
        || "90020".equals(error.getSQLState());
  }

  private static Map<String, String> createTableSql() {
    Map<String, String> sql = new LinkedHashMap<>();
    sql.put(
        "patients",
        """
        CREATE TABLE IF NOT EXISTS patients (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          anamnesis varchar(4000),
          birth_date varchar(255),
          created_at varchar(255) NOT NULL,
          email varchar(255),
          name varchar(255) NOT NULL,
          phone varchar(255) NOT NULL,
          status varchar(255) NOT NULL,
          kind varchar(255)
        )
        """);
    sql.put(
        "evolution_notes",
        """
        CREATE TABLE IF NOT EXISTS evolution_notes (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          content varchar(4000) NOT NULL,
          created_at varchar(255) NOT NULL,
          pain_level integer,
          patient_id bigint NOT NULL,
          professional varchar(255) NOT NULL,
          recorded_at varchar(255) NOT NULL
        )
        """);
    sql.put(
        "pilates_evolutions",
        """
        CREATE TABLE IF NOT EXISTS pilates_evolutions (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          created_at varchar(255) NOT NULL,
          entrada varchar(500) NOT NULL,
          patient_id bigint NOT NULL,
          saida varchar(4000),
          session_date varchar(255) NOT NULL,
          therapist_signature varchar(255) NOT NULL
        )
        """);
    sql.put(
        "appointments",
        """
        CREATE TABLE IF NOT EXISTS appointments (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          booked_at varchar(255),
          created_at varchar(255) NOT NULL,
          duration_min integer NOT NULL,
          kind varchar(255) NOT NULL,
          notes varchar(255),
          patient_id bigint NOT NULL,
          starts_at varchar(255) NOT NULL,
          status varchar(255) NOT NULL,
          updated_at varchar(255) NOT NULL
        )
        """);
    sql.put(
        "monthly_fees",
        """
        CREATE TABLE IF NOT EXISTS monthly_fees (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          amount_cents integer NOT NULL,
          competence varchar(255) NOT NULL,
          created_at varchar(255) NOT NULL,
          due_date varchar(255) NOT NULL,
          paid_at varchar(255),
          patient_id bigint NOT NULL,
          status varchar(255) NOT NULL
        )
        """);
    sql.put(
        "message_logs",
        """
        CREATE TABLE IF NOT EXISTS message_logs (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          appointment_id bigint,
          body varchar(2000) NOT NULL,
          created_at varchar(255) NOT NULL,
          dedupe_key varchar(255) NOT NULL,
          error varchar(1000),
          fee_id bigint,
          kind varchar(255) NOT NULL,
          patient_id bigint,
          phone varchar(255),
          provider_id varchar(255),
          status varchar(255) NOT NULL,
          updated_at varchar(255) NOT NULL
        )
        """);
    sql.put(
        "staff_accounts",
        """
        CREATE TABLE IF NOT EXISTS staff_accounts (
          id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
          display_name varchar(255) NOT NULL,
          password_hash varchar(100),
          username varchar(255) NOT NULL UNIQUE
        )
        """);
    return sql;
  }

  public record ParsedPgUrl(String host, int port, String database) {}

  public record Report(Map<String, Integer> copied) {
    String summary() {
      StringBuilder text = new StringBuilder("Cópia H2 → Postgres concluída:");
      copied.forEach((table, count) -> text.append(' ').append(table).append('=').append(count));
      return text.toString();
    }
  }

  public static final class Config {
    final String h2File;
    final String h2User;
    final String h2Password;
    final String pgUrl;
    final String pgUser;
    final String pgPassword;
    final boolean force;

    Config(
        String h2File,
        String h2User,
        String h2Password,
        String pgUrl,
        String pgUser,
        String pgPassword,
        boolean force) {
      this.h2File = h2File;
      this.h2User = h2User;
      this.h2Password = h2Password;
      this.pgUrl = pgUrl;
      this.pgUser = pgUser;
      this.pgPassword = pgPassword;
      this.force = force;
    }

    static Config parse(String[] args) {
      String h2File = firstNonBlank(System.getenv("H2_FILE"), "/var/lib/studio-movimente/rafa");
      String h2User = firstNonBlank(System.getenv("H2_USERNAME"), "sa");
      String h2Password = System.getenv("H2_PASSWORD") == null ? "" : System.getenv("H2_PASSWORD");
      String pgUrl = System.getenv("SPRING_DATASOURCE_URL");
      String pgUser = firstNonBlank(System.getenv("SPRING_DATASOURCE_USERNAME"), "movimente");
      String pgPassword =
          System.getenv("SPRING_DATASOURCE_PASSWORD") == null
              ? ""
              : System.getenv("SPRING_DATASOURCE_PASSWORD");
      boolean force = false;

      if (args != null) {
        for (int i = 0; i < args.length; i++) {
          String arg = args[i];
          switch (arg) {
            case "--migrate-from-h2" -> {}
            case "--force" -> force = true;
            case "--h2-file" -> h2File = requireValue(args, ++i, arg);
            case "--h2-user" -> h2User = requireValue(args, ++i, arg);
            case "--h2-password" -> h2Password = requireValue(args, ++i, arg);
            case "--pg-url" -> pgUrl = requireValue(args, ++i, arg);
            case "--pg-user" -> pgUser = requireValue(args, ++i, arg);
            case "--pg-password" -> pgPassword = requireValue(args, ++i, arg);
            default -> {
              if (arg.startsWith("--")) {
                throw new IllegalArgumentException("Argumento desconhecido: " + arg);
              }
            }
          }
        }
      }
      return new Config(h2File, h2User, h2Password, pgUrl, pgUser, pgPassword, force);
    }

    Path h2BasePath() {
      return normalizeH2Path(h2File);
    }

    String h2JdbcUrl() {
      return H2ToPostgresMigrator.h2JdbcUrl(h2BasePath());
    }

    void validate() {
      if (h2File == null || h2File.isBlank()) {
        throw new IllegalArgumentException("Informe o arquivo H2 com --h2-file.");
      }
      if (pgUrl == null || pgUrl.isBlank()) {
        throw new IllegalArgumentException(
            "Informe SPRING_DATASOURCE_URL ou --pg-url com jdbc:postgresql://...");
      }
      ParsedPgUrl parsed = parsePgUrl(pgUrl);
      if (FORBIDDEN_PORTS.contains(parsed.port())) {
        throw new IllegalArgumentException(
            "A porta "
                + parsed.port()
                + " já é usada por outro Postgres nesta VPS. Use o Postgres dedicado do Movimente.");
      }
      String database = parsed.database().toLowerCase(Locale.ROOT);
      if (FORBIDDEN_DATABASES.contains(database)
          || database.contains("thayse")
          || database.contains("sabrina")
          || database.contains("deichmann")
          || database.contains("barbearia")
          || database.contains("evolution")) {
        throw new IllegalArgumentException(
            "O banco '"
                + parsed.database()
                + "' não é o Postgres dedicado do Studio Movimente. A migração foi recusada.");
      }
    }

    private static String requireValue(String[] args, int index, String flag) {
      if (index >= args.length) {
        throw new IllegalArgumentException("Falta valor para " + flag);
      }
      return args[index];
    }

    private static String firstNonBlank(String value, String fallback) {
      return value == null || value.isBlank() ? fallback : value;
    }
  }
}
