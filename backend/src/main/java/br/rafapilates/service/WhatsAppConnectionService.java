package br.rafapilates.service;

import br.rafapilates.web.ApiException;
import org.springframework.stereotype.Service;

@Service
public class WhatsAppConnectionService {
  static final long PAIRING_CACHE_TTL_MS = 50_000L;

  private final EvolutionClient evolution;
  private final Object pairingLock = new Object();
  private CachedPairing cachedPairing;

  public WhatsAppConnectionService(EvolutionClient evolution) {
    this.evolution = evolution;
  }

  public EvolutionClient.ConnectionSnapshot status() {
    EvolutionClient.ConnectionSnapshot snapshot = evolution.connectionState();
    if (snapshot.connected()) {
      clearPairingCache();
    }
    return snapshot;
  }

  public EvolutionClient.ConnectionSnapshot ensureInstance() {
    return evolution.ensureInstance();
  }

  public EvolutionClient.QrSnapshot qr(boolean force) {
    try {
      return evolution.fetchQr(force);
    } catch (EvolutionClient.EvolutionClientException error) {
      throw new ApiException(502, safe(error.getMessage(), "Não foi possível obter o QR do WhatsApp."));
    }
  }

  public EvolutionClient.QrSnapshot pairingCode(String phone, boolean force) {
    if (!evolution.status().configured() || EvolutionClient.isReservedInstance(evolution.status().instance())) {
      return evolution.fetchPairingCode(phone == null || phone.isBlank() ? "11999999999" : phone, force);
    }
    try {
      String number = EvolutionClient.requireBrazilWhatsAppNumber(phone);
      synchronized (pairingLock) {
        long now = System.currentTimeMillis();
        if (!force && cachedPairing != null && cachedPairing.validFor(number, now)) {
          return cachedPairing.snapshot();
        }
        EvolutionClient.QrSnapshot snapshot = evolution.fetchPairingCode(number, force);
        if (snapshot.connected()) {
          cachedPairing = null;
          return snapshot;
        }
        if (snapshot.pairingCode() == null || snapshot.pairingCode().isBlank()) {
          throw new ApiException(
              422,
              snapshot.detail() != null
                  ? snapshot.detail()
                  : "Código de pareamento não disponível. Tente Gerar código de novo.");
        }
        cachedPairing = new CachedPairing(number, snapshot, now);
        return snapshot;
      }
    } catch (IllegalArgumentException error) {
      throw new ApiException(400, error.getMessage());
    } catch (EvolutionClient.EvolutionClientException error) {
      throw new ApiException(422, safe(error.getMessage(), "Código de pareamento não disponível."));
    }
  }

  public EvolutionClient.ConnectionSnapshot disconnect() {
    clearPairingCache();
    try {
      return evolution.disconnect();
    } catch (EvolutionClient.EvolutionClientException error) {
      throw new ApiException(502, safe(error.getMessage(), "Falha ao desconectar o WhatsApp."));
    }
  }

  private void clearPairingCache() {
    synchronized (pairingLock) {
      cachedPairing = null;
    }
  }

  private static String safe(String message, String fallback) {
    if (message == null || message.isBlank()) {
      return fallback;
    }
    return message;
  }

  private record CachedPairing(String phone, EvolutionClient.QrSnapshot snapshot, long issuedAtMs) {
    boolean validFor(String phoneDigits, long nowMs) {
      return phone.equals(phoneDigits)
          && snapshot != null
          && snapshot.pairingCode() != null
          && !snapshot.pairingCode().isBlank()
          && nowMs - issuedAtMs < PAIRING_CACHE_TTL_MS;
    }
  }
}
