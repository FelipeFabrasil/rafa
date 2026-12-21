package br.rafapilates.auth;

import br.rafapilates.config.RafaProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class SessionService {
  public static final String COOKIE = "rafa_session";
  private final RafaProperties properties;

  public SessionService(RafaProperties properties) {
    this.properties = properties;
  }

  public boolean checkCredentials(String user, String password) {
    return safeEqual(user, properties.getStaffUser())
        && safeEqual(password, properties.getStaffPassword());
  }

  public String createSessionValue(String user) {
    String payload = user + "." + System.currentTimeMillis();
    return payload + "." + sign(payload);
  }

  public String sessionUser(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String[] parts = value.split("\\.");
    if (parts.length != 3) {
      return null;
    }
    String payload = parts[0] + "." + parts[1];
    if (!safeEqual(parts[2], sign(payload))) {
      return null;
    }
    if (!safeEqual(parts[0], properties.getStaffUser())) {
      return null;
    }
    return parts[0];
  }

  private String sign(String value) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(
          new SecretKeySpec(
              properties.getSessionSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] digest = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (byte b : digest) {
        hex.append(String.format("%02x", b));
      }
      return hex.toString();
    } catch (Exception error) {
      throw new IllegalStateException("Não foi possível assinar a sessão", error);
    }
  }

  private boolean safeEqual(String left, String right) {
    if (left == null || right == null) {
      return false;
    }
    return MessageDigest.isEqual(
        left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
  }
}
