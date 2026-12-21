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
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class EvolutionClient {
  private final RafaProperties properties;
  private final ObjectMapper mapper;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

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
              .timeout(Duration.ofSeconds(10))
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
}
