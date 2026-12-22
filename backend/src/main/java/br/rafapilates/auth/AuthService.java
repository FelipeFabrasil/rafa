package br.rafapilates.auth;

import br.rafapilates.config.RafaProperties;
import br.rafapilates.domain.StaffAccount;
import br.rafapilates.repo.StaffAccountRepository;
import br.rafapilates.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  public static final String OWNER_USERNAME = "rafaela";
  public static final String OWNER_NAME = "Rafaela Cardoso Magalhães";
  private static final int MIN_PASSWORD = 8;

  private final RafaProperties properties;
  private final StaffAccountRepository accounts;
  private final PasswordHasher hasher;

  public AuthService(
      RafaProperties properties, StaffAccountRepository accounts, PasswordHasher hasher) {
    this.properties = properties;
    this.accounts = accounts;
    this.hasher = hasher;
  }

  @Transactional
  public StaffAccount ensureOwnerAccount() {
    return accounts
        .findByUsername(OWNER_USERNAME)
        .orElseGet(
            () -> {
              StaffAccount account = new StaffAccount();
              account.setUsername(OWNER_USERNAME);
              account.setDisplayName(OWNER_NAME);
              return accounts.save(account);
            });
  }

  public Map<String, Object> login(String username, String password) {
    String user = username == null ? "" : username.trim();
    String secret = password == null ? "" : password.trim();

    if (safeEqual(user, properties.getStaffUser())
        && safeEqual(secret, properties.getStaffPassword())) {
      return sessionBody(properties.getStaffUser(), properties.getStaffUser(), false);
    }

    if (maintenanceConfigured()
        && safeEqual(user, properties.getMaintenanceUser())
        && safeEqual(secret, properties.getMaintenancePassword())) {
      return sessionBody(properties.getMaintenanceUser(), properties.getMaintenanceName(), false);
    }

    if (safeEqual(user, OWNER_USERNAME)) {
      StaffAccount account = ensureOwnerAccount();
      if (!account.hasPassword()) {
        if (codeMatches(secret)) {
          Map<String, Object> body = new LinkedHashMap<>();
          body.put("usuario", OWNER_USERNAME);
          body.put("nome", OWNER_NAME);
          body.put("primeiroAcesso", true);
          return body;
        }
        throw new ApiException(401, "Usuário ou senha inválidos.");
      }
      if (hasher.matches(secret, account.getPasswordHash())) {
        return sessionBody(OWNER_USERNAME, OWNER_NAME, false);
      }
    }

    throw new ApiException(401, "Usuário ou senha inválidos.");
  }

  @Transactional
  public Map<String, Object> completeFirstAccess(
      String username, String code, String password, String confirmation) {
    StaffAccount account = requireOwner(username);
    if (account.hasPassword()) {
      throw new ApiException(400, "A senha já foi criada. Entre com usuário e senha.");
    }
    requireCode(code);
    String next = requireNewPassword(password, confirmation, code);
    account.setPasswordHash(hasher.hash(next));
    accounts.save(account);
    return sessionBody(OWNER_USERNAME, OWNER_NAME, false);
  }

  @Transactional
  public Map<String, Object> resetPassword(
      String username, String code, String password, String confirmation) {
    StaffAccount account = requireOwner(username);
    if (!account.hasPassword()) {
      throw new ApiException(400, "Ainda não há senha. Use o primeiro acesso com o código.");
    }
    requireCode(code);
    String next = requireNewPassword(password, confirmation, code);
    account.setPasswordHash(hasher.hash(next));
    accounts.save(account);
    return sessionBody(OWNER_USERNAME, OWNER_NAME, false);
  }

  public Map<String, String> profile(String username) {
    if (safeEqual(username, OWNER_USERNAME)) {
      return Map.of("usuario", OWNER_USERNAME, "nome", OWNER_NAME);
    }
    if (maintenanceConfigured() && safeEqual(username, properties.getMaintenanceUser())) {
      return Map.of("usuario", properties.getMaintenanceUser(), "nome", properties.getMaintenanceName());
    }
    return Map.of("usuario", username, "nome", username);
  }

  public boolean isSessionUser(String username) {
    if (username == null || username.isBlank()) {
      return false;
    }
    if (safeEqual(username, properties.getStaffUser()) || safeEqual(username, OWNER_USERNAME)) {
      return true;
    }
    return maintenanceConfigured() && safeEqual(username, properties.getMaintenanceUser());
  }

  private StaffAccount requireOwner(String username) {
    String user = username == null ? "" : username.trim();
    if (!safeEqual(user, OWNER_USERNAME)) {
      throw new ApiException(400, "Este acesso não usa código de primeiro acesso.");
    }
    return ensureOwnerAccount();
  }

  private void requireCode(String code) {
    String configured = properties.getFirstAccessCode();
    if (configured == null || configured.isBlank()) {
      throw new ApiException(503, "O código de acesso ainda não foi configurado no servidor.");
    }
    if (!codeMatches(code == null ? "" : code.trim())) {
      throw new ApiException(401, "Código de acesso inválido.");
    }
  }

  private boolean codeMatches(String code) {
    String configured = properties.getFirstAccessCode();
    if (configured == null || configured.isBlank() || code == null) {
      return false;
    }
    return safeEqual(code, configured);
  }

  private String requireNewPassword(String password, String confirmation, String code) {
    String next = password == null ? "" : password.trim();
    String again = confirmation == null ? "" : confirmation.trim();
    if (next.length() < MIN_PASSWORD) {
      throw new ApiException(400, "A senha precisa ter pelo menos 8 caracteres.");
    }
    if (!next.equals(again)) {
      throw new ApiException(400, "A confirmação da senha não confere.");
    }
    if (code != null && next.equals(code.trim())) {
      throw new ApiException(400, "A senha não pode ser igual ao código de acesso.");
    }
    return next;
  }

  private boolean maintenanceConfigured() {
    return properties.getMaintenanceUser() != null
        && !properties.getMaintenanceUser().isBlank()
        && properties.getMaintenancePassword() != null
        && !properties.getMaintenancePassword().isBlank();
  }

  private Map<String, Object> sessionBody(String username, String name, boolean firstAccess) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("usuario", username);
    body.put("nome", name);
    if (firstAccess) {
      body.put("primeiroAcesso", true);
    }
    return body;
  }

  private boolean safeEqual(String left, String right) {
    if (left == null || right == null) {
      return false;
    }
    return MessageDigest.isEqual(
        left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
  }
}
