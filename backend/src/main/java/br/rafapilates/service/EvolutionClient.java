package br.rafapilates.service;

import br.rafapilates.config.RafaProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class EvolutionClient {
  static final String UNCONFIGURED_DETAIL =
      "Evolution API não configurada. Defina EVOLUTION_BASE_URL, EVOLUTION_API_KEY e EVOLUTION_INSTANCE nas variáveis de ambiente.";
  static final String RESERVED_DETAIL =
      "EVOLUTION_INSTANCE usa um nome reservado de outro sistema. Defina um nome próprio, por exemplo studio-movimente.";

  private static final Set<String> RESERVED_INSTANCES =
      Set.of("thayse-soek", "sabrina-decker", "estetica-deichmann");
  private static final Pattern EIGHT_CHAR_CODE = Pattern.compile("^[A-Za-z0-9]{8}$");
  private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration PAIRING_TIMEOUT = Duration.ofSeconds(15);

  private final RafaProperties properties;
  private final ObjectMapper mapper;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  /** Package-visible so tests can skip the retry wait. */
  int pairingAttempts = 2;

  long pairingRetryMs = 250L;

  public EvolutionClient(RafaProperties properties, ObjectMapper mapper) {
    this.properties = properties;
    this.mapper = mapper;
  }

  public Status status() {
    List<String> missing = new ArrayList<>();
    String baseUrl = properties.getEvolution().getBaseUrl();
    String apiKey = properties.getEvolution().getApiKey();
    String instance = properties.getEvolution().getInstance();
    if (baseUrl.isBlank()) missing.add("EVOLUTION_BASE_URL");
    if (apiKey.isBlank()) missing.add("EVOLUTION_API_KEY");
    if (instance.isBlank()) missing.add("EVOLUTION_INSTANCE");
    return new Status(
        missing.isEmpty(),
        missing,
        baseUrl.isBlank() ? null : baseUrl,
        instance.isBlank() ? null : instance,
        !apiKey.isBlank());
  }

  public SendResult sendText(String number, String text) {
    Status status = status();
    if (!status.configured()) {
      return SendResult.fail(
          "Evolution API não configurada. Defina "
              + String.join(", ", status.missing())
              + " nas variáveis de ambiente.");
    }

    String base = properties.getEvolution().getBaseUrl().replaceAll("/$", "");
    String instance = URLEncoder.encode(properties.getEvolution().getInstance(), StandardCharsets.UTF_8);
    String url = base + "/message/sendText/" + instance;
    try {
      String body = mapper.writeValueAsString(Map.of("number", number, "text", text));
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(url))
              .timeout(SEND_TIMEOUT)
              .header("Content-Type", "application/json")
              .header("apikey", properties.getEvolution().getApiKey())
              .POST(HttpRequest.BodyPublishers.ofString(body))
              .build();
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      String raw = response.body() == null ? "" : response.body();
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        String details = raw.isBlank() ? "sem detalhes" : raw.substring(0, Math.min(280, raw.length()));
        return SendResult.fail("A Evolution API respondeu " + response.statusCode() + ": " + details);
      }
      String providerId = null;
      try {
        JsonNode parsed = mapper.readTree(raw);
        if (parsed.path("key").path("id").isTextual()) {
          providerId = parsed.path("key").path("id").asText();
        }
      } catch (Exception ignored) {
        providerId = null;
      }
      return SendResult.ok(providerId);
    } catch (Exception error) {
      String message =
          error.getMessage() == null
              ? "Falha de rede ao contatar a Evolution API."
              : error.getMessage();
      return SendResult.fail(message);
    }
  }

  public ConnectionSnapshot connectionState() {
    return connectionState(true);
  }

  public ConnectionSnapshot connectionState(boolean includePhone) {
    Gate gate = gate();
    if (gate != null) {
      return gate.connection();
    }
    try {
      HttpReply reply = exchange("GET", "/instance/connectionState/" + encodedInstance(), null, PAIRING_TIMEOUT);
      if (reply.status() == 404) {
        return snapshot(true, true, "missing", "Instância ainda não criada", null);
      }
      if (!reply.ok()) {
        return snapshot(true, true, "error", "A Evolution API respondeu " + reply.status(), null);
      }
      String state = readState(reply.json());
      String phone = includePhone && isOpenState(state) ? resolveOwnerPhone() : null;
      return snapshot(true, true, state == null ? "unknown" : state, null, phone);
    } catch (Exception error) {
      return snapshot(true, false, "unreachable", safeMessage(error, "Evolution API inacessível."), null);
    }
  }

  public ConnectionSnapshot ensureInstance() {
    Gate gate = gate();
    if (gate != null) {
      return gate.connection();
    }
    ConnectionSnapshot current = connectionState(false);
    if (!"missing".equals(current.state())) {
      return connectionState(true);
    }
    try {
      createInstance(null, true);
      return connectionState(true);
    } catch (EvolutionClientException error) {
      return snapshot(true, true, "error", error.getMessage(), null);
    }
  }

  public QrSnapshot fetchQr(boolean force) {
    Gate gate = gate();
    if (gate != null) {
      return gate.qr();
    }
    ConnectionSnapshot state = connectionState(false);
    if (state.connected()) {
      if (!force) {
        return qrSnapshot("open", null, null, "WhatsApp já conectado");
      }
      logoutSession();
    }
    return connectForQr();
  }

  public QrSnapshot fetchPairingCode(String phone, boolean force) {
    String number = requireBrazilWhatsAppNumber(phone);
    Gate gate = gate();
    if (gate != null) {
      return gate.qr();
    }

    ConnectionSnapshot state = connectionState(false);
    if (state.connected()) {
      if (!force) {
        return qrSnapshot("open", null, null, "WhatsApp já conectado");
      }
      logoutSession();
    }

    deleteInstanceQuietly();
    QrSnapshot fromCreate = createInstance(number, false);
    if (fromCreate != null && fromCreate.pairingCode() != null) {
      return fromCreate;
    }

    Exception lastError = null;
    int attempts = Math.max(1, pairingAttempts);
    for (int attempt = 1; attempt <= attempts; attempt++) {
      try {
        HttpReply reply = connect(number);
        if (!reply.ok()) {
          lastError = new EvolutionClientException("A Evolution API respondeu " + reply.status());
        } else {
          String connectedState = readState(reply.json());
          if (isOpenState(connectedState)) {
            return qrSnapshot("open", null, null, "WhatsApp já conectado");
          }
          String pairingCode = extractPairingCode(reply.json());
          if (pairingCode != null) {
            return qrSnapshot(connectedState != null ? connectedState : "connecting", null, pairingCode, null);
          }
        }
      } catch (Exception error) {
        lastError = error;
      }
      if (attempt < attempts) {
        sleepQuietly(pairingRetryMs);
      }
    }

    throw new EvolutionClientException(
        "Código de pareamento não veio da Evolution. Toque em Gerar código de novo, ou use o QR em outro aparelho.",
        lastError);
  }

  public ConnectionSnapshot disconnect() {
    Gate gate = gate();
    if (gate != null) {
      return gate.connection();
    }
    try {
      HttpReply reply = exchange("DELETE", "/instance/logout/" + encodedInstance(), null, PAIRING_TIMEOUT);
      if (!reply.ok() && reply.status() != 404) {
        throw new EvolutionClientException("Falha ao desconectar o WhatsApp");
      }
    } catch (EvolutionClientException error) {
      throw error;
    } catch (Exception error) {
      throw new EvolutionClientException("Falha ao desconectar o WhatsApp", error);
    }
    deleteInstanceQuietly();
    return connectionState();
  }

  public static String requireBrazilWhatsAppNumber(String phone) {
    if (phone == null || phone.isBlank()) {
      throw new IllegalArgumentException("Informe o número do WhatsApp (DDD + número)");
    }
    String digits = phone.replaceAll("\\D", "");
    if (digits.startsWith("55") && digits.length() >= 12 && digits.length() <= 13) {
      return digits;
    }
    if (digits.length() == 10 || digits.length() == 11) {
      return "55" + digits;
    }
    throw new IllegalArgumentException("Número inválido. Use DDD + número (ex.: 11987654321)");
  }

  public static boolean isOpenState(String state) {
    if (state == null || state.isBlank()) {
      return false;
    }
    return "open".equalsIgnoreCase(state) || "connected".equalsIgnoreCase(state);
  }

  static boolean isReservedInstance(String instance) {
    if (instance == null || instance.isBlank()) {
      return false;
    }
    return RESERVED_INSTANCES.contains(instance.trim().toLowerCase(Locale.ROOT));
  }

  static String extractPairingCode(JsonNode body) {
    if (body == null || body.isNull() || body.isMissingNode()) {
      return null;
    }
    String direct = normalizePairingCode(textOrNull(body, "pairingCode"));
    if (direct != null) {
      return direct;
    }
    for (String nest : new String[] {"qrcode", "qr", "qrCode", "instance"}) {
      if (body.has(nest) && body.get(nest).isObject()) {
        String nested = normalizePairingCode(textOrNull(body.get(nest), "pairingCode"));
        if (nested != null) {
          return nested;
        }
      }
    }
    return normalizePairingCode(textOrNull(body, "code"));
  }

  static String normalizePairingCode(String raw) {
    if (raw == null || raw.isBlank() || "null".equalsIgnoreCase(raw.trim())) {
      return null;
    }
    String compact = raw.replace("-", "").replace(" ", "").trim();
    if (EIGHT_CHAR_CODE.matcher(compact).matches()) {
      return compact.toUpperCase(Locale.ROOT);
    }
    return null;
  }

  private QrSnapshot connectForQr() {
    ConnectionSnapshot state = connectionState(false);
    if (state.connected()) {
      return qrSnapshot("open", null, null, "WhatsApp já conectado");
    }
    if ("missing".equals(state.state())) {
      createInstance(null, true);
    }
    try {
      HttpReply reply = connect(null);
      if (!reply.ok()) {
        throw new EvolutionClientException("Não foi possível obter o QR do WhatsApp");
      }
      String connectedState = readState(reply.json());
      if (isOpenState(connectedState)) {
        return qrSnapshot("open", null, null, "WhatsApp já conectado");
      }
      String base64 = extractQrBase64(reply.json());
      String pairingCode = extractPairingCode(reply.json());
      String nextState = connectedState != null ? connectedState : "connecting";
      if (base64 == null && pairingCode == null) {
        return qrSnapshot(nextState, null, null, "QR ainda não disponível — toque em Atualizar em instantes");
      }
      return qrSnapshot(nextState, base64, pairingCode, null);
    } catch (EvolutionClientException error) {
      throw error;
    } catch (Exception error) {
      if (looksLikeTimeout(error)) {
        ConnectionSnapshot after = connectionState(false);
        if (after.connected()) {
          return qrSnapshot("open", null, null, "WhatsApp já conectado");
        }
        throw new EvolutionClientException(
            "Evolution demorou demais no QR. Toque em Atualizar QR.", error);
      }
      throw new EvolutionClientException("Não foi possível obter o QR do WhatsApp", error);
    }
  }

  private HttpReply connect(String numberOrNull) throws Exception {
    String path = "/instance/connect/" + encodedInstance();
    if (numberOrNull != null && !numberOrNull.isBlank()) {
      path += "?number=" + URLEncoder.encode(numberOrNull, StandardCharsets.UTF_8);
    }
    return exchange("GET", path, null, PAIRING_TIMEOUT);
  }

  private QrSnapshot createInstance(String number, boolean wantQr) {
    String name = ownInstance();
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("instanceName", name);
    payload.put("qrcode", wantQr);
    payload.put("integration", "WHATSAPP-BAILEYS");
    if (number != null && !number.isBlank()) {
      payload.put("number", number);
    }
    try {
      HttpReply reply = exchange("POST", "/instance/create", mapper.writeValueAsString(payload), PAIRING_TIMEOUT);
      if (reply.status() == 403 || reply.body().toLowerCase(Locale.ROOT).contains("already")) {
        return null;
      }
      if (!reply.ok()) {
        throw new EvolutionClientException("Não foi possível criar a instância WhatsApp");
      }
      String pairingCode = extractPairingCode(reply.json());
      if (pairingCode == null && reply.json() != null && reply.json().has("qrcode")) {
        pairingCode = extractPairingCode(reply.json().get("qrcode"));
      }
      if (pairingCode != null) {
        return qrSnapshot("connecting", null, pairingCode, null);
      }
      return null;
    } catch (EvolutionClientException error) {
      throw error;
    } catch (Exception error) {
      throw new EvolutionClientException("Não foi possível criar a instância WhatsApp", error);
    }
  }

  private void logoutSession() {
    try {
      exchange("DELETE", "/instance/logout/" + encodedInstance(), null, PAIRING_TIMEOUT);
    } catch (Exception ignored) {
      // A sessão pode já estar fechada; o QR ou o código seguem na mesma instância.
    }
  }

  private void deleteInstanceQuietly() {
    try {
      exchange("DELETE", "/instance/delete/" + encodedInstance(), null, PAIRING_TIMEOUT);
      sleepQuietly(Math.min(pairingRetryMs, 300L));
    } catch (Exception ignored) {
      // 404 ou falha transitória: a recriação seguinte decide o resultado.
    }
  }

  private String resolveOwnerPhone() {
    try {
      HttpReply reply =
          exchange(
              "GET",
              "/instance/fetchInstances?instanceName=" + encodedInstance(),
              null,
              PAIRING_TIMEOUT);
      if (!reply.ok()) {
        return null;
      }
      return extractOwnerPhone(reply.json(), ownInstance());
    } catch (Exception ignored) {
      return null;
    }
  }

  static String extractOwnerPhone(JsonNode body, String expectedInstance) {
    JsonNode row = matchingInstance(body, expectedInstance);
    if (row == null) {
      return null;
    }
    String fromOwner = findPhoneField(row, "ownerJid", "owner", "wuid");
    if (fromOwner != null) {
      return fromOwner;
    }
    return findPhoneField(row, "number", "phone");
  }

  private static JsonNode matchingInstance(JsonNode body, String expectedInstance) {
    if (body == null || body.isNull() || body.isMissingNode()) {
      return null;
    }
    if (body.isArray()) {
      for (JsonNode row : body) {
        if (instanceNameOf(row).equalsIgnoreCase(expectedInstance)) {
          return row;
        }
      }
      return null;
    }
    String name = instanceNameOf(body);
    if (name.isBlank() || name.equalsIgnoreCase(expectedInstance)) {
      return body;
    }
    return null;
  }

  private static String instanceNameOf(JsonNode row) {
    if (row == null || !row.isObject()) {
      return "";
    }
    String direct = textOrNull(row, "name");
    if (direct == null) {
      direct = textOrNull(row, "instanceName");
    }
    if (direct == null && row.has("instance")) {
      direct = textOrNull(row.get("instance"), "instanceName");
      if (direct == null) {
        direct = textOrNull(row.get("instance"), "name");
      }
    }
    return direct == null ? "" : direct;
  }

  private static String findPhoneField(JsonNode body, String... keys) {
    if (body == null || !body.isObject()) {
      return null;
    }
    for (String key : keys) {
      String digits = digitsFromJid(textOrNull(body, key));
      if (digits != null) {
        return digits;
      }
    }
    if (body.has("instance")) {
      return findPhoneField(body.get("instance"), keys);
    }
    return null;
  }

  static String digitsFromJid(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String local = raw.split("@", 2)[0];
    String beforeDevice = local.split(":", 2)[0];
    String digits = beforeDevice.replaceAll("\\D", "");
    return digits.length() >= 10 ? digits : null;
  }

  private static String extractQrBase64(JsonNode node) {
    if (node == null || node.isMissingNode() || node.isNull()) {
      return null;
    }
    String direct = textOrNull(node, "base64");
    if (direct != null && !direct.isBlank()) {
      return normalizeDataUrl(direct);
    }
    for (String key : new String[] {"qrcode", "qr", "qrCode"}) {
      if (node.has(key)) {
        String nested = extractQrBase64(node.get(key));
        if (nested != null) {
          return nested;
        }
      }
    }
    if (node.isObject()) {
      Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
      while (fields.hasNext()) {
        Map.Entry<String, JsonNode> entry = fields.next();
        if (entry.getValue() != null && entry.getValue().isTextual()) {
          String value = entry.getValue().asText();
          if (value.startsWith("data:image") || (value.length() > 200 && looksBase64(value))) {
            return normalizeDataUrl(value);
          }
        }
      }
    }
    return null;
  }

  private static String normalizeDataUrl(String value) {
    if (value.startsWith("data:")) {
      return value;
    }
    return "data:image/png;base64," + value;
  }

  private static boolean looksBase64(String value) {
    return value.matches("^[A-Za-z0-9+/=\\r\\n]+$");
  }

  private static String readState(JsonNode body) {
    if (body == null) {
      return null;
    }
    if (body.has("instance") && body.get("instance").has("state")) {
      return body.get("instance").get("state").asText(null);
    }
    if (body.has("state")) {
      return body.get("state").asText(null);
    }
    return null;
  }

  private static String textOrNull(JsonNode node, String field) {
    if (node == null || !node.has(field) || node.get(field).isNull()) {
      return null;
    }
    String value = node.get(field).asText(null);
    return value == null || value.isBlank() ? null : value;
  }

  private Gate gate() {
    Status status = status();
    if (!status.configured()) {
      return new Gate(
          new ConnectionSnapshot(false, false, false, "desconectado", "disabled", null, UNCONFIGURED_DETAIL, null),
          new QrSnapshot(false, false, "desconectado", "disabled", null, null, null, UNCONFIGURED_DETAIL));
    }
    if (isReservedInstance(status.instance())) {
      return new Gate(
          new ConnectionSnapshot(
              false, false, false, "desconectado", "blocked", status.instance(), RESERVED_DETAIL, null),
          new QrSnapshot(false, false, "desconectado", "blocked", status.instance(), null, null, RESERVED_DETAIL));
    }
    return null;
  }

  private ConnectionSnapshot snapshot(
      boolean configured, boolean reachable, String state, String detail, String phone) {
    boolean connected = configured && reachable && isOpenState(state);
    return new ConnectionSnapshot(
        configured,
        reachable,
        connected,
        connected ? "conectado" : "desconectado",
        state,
        ownInstance(),
        detail,
        phone);
  }

  private QrSnapshot qrSnapshot(String state, String qrBase64, String pairingCode, String detail) {
    boolean connected = isOpenState(state);
    return new QrSnapshot(
        true,
        connected,
        connected ? "conectado" : "desconectado",
        state,
        ownInstance(),
        qrBase64,
        pairingCode,
        detail);
  }

  private String ownInstance() {
    return properties.getEvolution().getInstance();
  }

  private String encodedInstance() {
    return URLEncoder.encode(ownInstance(), StandardCharsets.UTF_8);
  }

  private String baseUrl() {
    return properties.getEvolution().getBaseUrl().replaceAll("/$", "");
  }

  private HttpReply exchange(String method, String path, String jsonBody, Duration timeout) throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create(baseUrl() + path))
            .timeout(timeout)
            .header("apikey", properties.getEvolution().getApiKey());
    if (jsonBody != null) {
      builder.header("Content-Type", "application/json");
      builder.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
    } else if ("DELETE".equals(method)) {
      builder.DELETE();
    } else if ("POST".equals(method)) {
      builder.POST(HttpRequest.BodyPublishers.noBody());
    } else {
      builder.GET();
    }
    HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    String raw = response.body() == null ? "" : response.body();
    JsonNode json = null;
    if (!raw.isBlank()) {
      try {
        json = mapper.readTree(raw);
      } catch (Exception ignored) {
        json = null;
      }
    }
    return new HttpReply(response.statusCode(), raw, json);
  }

  private String safeMessage(Exception error, String fallback) {
    String message = error.getMessage();
    if (message == null || message.isBlank()) {
      return fallback;
    }
    String key = properties.getEvolution().getApiKey();
    if (!key.isBlank() && message.contains(key)) {
      message = message.replace(key, "[chave omitida]");
    }
    return message.length() > 180 ? message.substring(0, 180) + "…" : message;
  }

  private static boolean looksLikeTimeout(Throwable error) {
    for (Throwable current = error; current != null; current = current.getCause()) {
      String name = current.getClass().getName().toLowerCase(Locale.ROOT);
      String message = current.getMessage() == null ? "" : current.getMessage().toLowerCase(Locale.ROOT);
      if (name.contains("timeout") || message.contains("timed out") || message.contains("timeout")) {
        return true;
      }
    }
    return false;
  }

  private static void sleepQuietly(long ms) {
    if (ms <= 0) {
      return;
    }
    try {
      Thread.sleep(ms);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private record Gate(ConnectionSnapshot connection, QrSnapshot qr) {}

  private record HttpReply(int status, String body, JsonNode json) {
    boolean ok() {
      return status >= 200 && status < 300;
    }
  }

  public record Status(
      boolean configured, List<String> missing, String baseUrl, String instance, boolean apiKeySet) {}

  public record SendResult(boolean ok, String providerId, String error) {
    static SendResult ok(String providerId) {
      return new SendResult(true, providerId, null);
    }

    static SendResult fail(String error) {
      return new SendResult(false, null, error);
    }
  }

  public record ConnectionSnapshot(
      boolean configured,
      boolean reachable,
      boolean connected,
      String status,
      String state,
      String instance,
      String detail,
      String phone) {}

  public record QrSnapshot(
      boolean configured,
      boolean connected,
      String status,
      String state,
      String instance,
      String qrBase64,
      String pairingCode,
      String detail) {}

  public static class EvolutionClientException extends RuntimeException {
    public EvolutionClientException(String message) {
      super(message);
    }

    public EvolutionClientException(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
