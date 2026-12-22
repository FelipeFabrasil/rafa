package br.rafapilates.service;

import java.util.List;

/**
 * Identidade dos cadastros que o sistema inseria sozinho na demonstração.
 * A limpeza só apaga a linha quando nome, telefone e e-mail batem juntos.
 */
public final class DemoPatients {
  public record Marker(String name, String phone, String email) {}

  public static final List<Marker> ALL =
      List.of(
          new Marker("Ana Beatriz Costa", "11900000001", "ana.costa@exemplo.local"),
          new Marker("Bruno Henrique Lima", "11900000002", "bruno.lima@exemplo.local"),
          new Marker("Camila Duarte", "11900000003", "camila.duarte@exemplo.local"),
          new Marker("Diego Martins", "11900000004", "diego.martins@exemplo.local"),
          new Marker("Elena Souza", "11900000005", "elena.souza@exemplo.local"),
          new Marker("Fabio Nogueira", "11900000006", "fabio.nogueira@exemplo.local"));

  private DemoPatients() {}

  public static boolean matches(String name, String phone, String email) {
    if (name == null || phone == null || email == null) {
      return false;
    }
    for (Marker marker : ALL) {
      if (marker.name().equals(name) && marker.phone().equals(phone) && marker.email().equals(email)) {
        return true;
      }
    }
    return false;
  }
}
