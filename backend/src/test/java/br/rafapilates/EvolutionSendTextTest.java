package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;

import br.rafapilates.service.EvolutionClient;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class EvolutionSendTextTest {
  private static final HttpServer SERVER;
  private static final int PORT;
  private static final List<String> PATHS = new ArrayList<>();
  private static final AtomicReference<String> LAST_BODY = new AtomicReference<>("");
  private static final AtomicReference<String> LAST_KEY = new AtomicReference<>("");

  static {
    try {
      SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      PORT = SERVER.getAddress().getPort();
      SERVER.createContext(
          "/",
          exchange -> {
            PATHS.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            LAST_KEY.set(exchange.getRequestHeaders().getFirst("apikey"));
            LAST_BODY.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String path = exchange.getRequestURI().getPath();
            byte[] response;
            int status = 200;
            if (path.startsWith("/message/sendText/")) {
              status = 201;
              response =
                  "{\"key\":{\"id\":\"MSG1\"},\"status\":\"PENDING\"}".getBytes(StandardCharsets.UTF_8);
            } else if (path.startsWith("/instance/connectionState/")) {
              response =
                  "{\"instance\":{\"instanceName\":\"studio-movimente\",\"state\":\"close\"}}"
                      .getBytes(StandardCharsets.UTF_8);
            } else if (path.startsWith("/instance/connect/")) {
              response =
                  "{\"base64\":\"data:image/png;base64,aaa\",\"pairingCode\":null}"
                      .getBytes(StandardCharsets.UTF_8);
            } else {
              status = 404;
              response = "{\"error\":\"não encontrado\"}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
          });
      SERVER.start();
    } catch (Exception error) {
      throw new ExceptionInInitializerError(error);
    }
  }

  @DynamicPropertySource
  static void evolution(DynamicPropertyRegistry registry) {
    registry.add("rafa.evolution.base-url", () -> "http://127.0.0.1:" + PORT);
    registry.add("rafa.evolution.api-key", () -> "test-key-not-for-ui");
    registry.add("rafa.evolution.instance", () -> "studio-movimente");
    registry.add("rafa.reminders-enabled", () -> "false");
    registry.add("rafa.seed-demo", () -> "false");
    registry.add("spring.datasource.url", () -> "jdbc:h2:mem:rafa-send;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
  }

  @Autowired EvolutionClient evolution;

  @AfterAll
  static void stop() {
    SERVER.stop(0);
  }

  @Test
  void sendTextStillPostsNumberAndTextToConfiguredInstance() {
    PATHS.clear();
    EvolutionClient.SendResult result = evolution.sendText("5511999999999", "Olá, teste");
    assertThat(result.ok()).isTrue();
    assertThat(result.providerId()).isEqualTo("MSG1");
    assertThat(PATHS).containsExactly("POST /message/sendText/studio-movimente");
    assertThat(LAST_KEY.get()).isEqualTo("test-key-not-for-ui");
    assertThat(LAST_BODY.get()).contains("\"number\":\"5511999999999\"");
    assertThat(LAST_BODY.get()).contains("\"text\":\"Olá, teste\"");
  }

  @Test
  void qrUsesOnlyConfiguredInstance() {
    PATHS.clear();
    EvolutionClient.QrSnapshot qr = evolution.fetchQr(false);
    assertThat(qr.qrBase64()).isEqualTo("data:image/png;base64,aaa");
    assertThat(PATHS).isNotEmpty();
    assertThat(PATHS).allMatch(path -> path.contains("studio-movimente") || path.contains("/instance/create"));
    assertThat(PATHS).noneMatch(path -> path.contains("thayse-soek") || path.contains("sabrina-decker") || path.contains("estetica-deichmann"));
  }
}
