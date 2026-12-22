package br.rafapilates.web;

import br.rafapilates.service.EvolutionClient;
import br.rafapilates.service.WhatsAppConnectionService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppController {
  private final WhatsAppConnectionService whatsapp;

  public WhatsAppController(WhatsAppConnectionService whatsapp) {
    this.whatsapp = whatsapp;
  }

  @GetMapping("/status")
  public Map<String, Object> status() {
    return connectionView(whatsapp.status());
  }

  @PostMapping("/instance")
  public Map<String, Object> ensureInstance() {
    return connectionView(whatsapp.ensureInstance());
  }

  @GetMapping("/qr")
  public Map<String, Object> qr(@RequestParam(name = "force", defaultValue = "false") boolean force) {
    return qrView(whatsapp.qr(force));
  }

  @PostMapping("/pairing-code")
  public Map<String, Object> pairingCode(@RequestBody(required = false) Map<String, Object> body) {
    String phone = body == null || body.get("phone") == null ? "" : String.valueOf(body.get("phone"));
    boolean force = body != null && Boolean.TRUE.equals(body.get("force"));
    return qrView(whatsapp.pairingCode(phone, force));
  }

  @PostMapping("/disconnect")
  public Map<String, Object> disconnect() {
    return connectionView(whatsapp.disconnect());
  }

  private static Map<String, Object> connectionView(EvolutionClient.ConnectionSnapshot snapshot) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("configured", snapshot.configured());
    view.put("reachable", snapshot.reachable());
    view.put("connected", snapshot.connected());
    view.put("status", snapshot.status());
    view.put("state", snapshot.state());
    view.put("instance", snapshot.instance());
    view.put("detail", snapshot.detail());
    view.put("phone", snapshot.phone());
    return view;
  }

  private static Map<String, Object> qrView(EvolutionClient.QrSnapshot snapshot) {
    Map<String, Object> view = new LinkedHashMap<>();
    view.put("configured", snapshot.configured());
    view.put("connected", snapshot.connected());
    view.put("status", snapshot.status());
    view.put("state", snapshot.state());
    view.put("instance", snapshot.instance());
    view.put("qrBase64", snapshot.qrBase64());
    view.put("pairingCode", snapshot.pairingCode());
    view.put("detail", snapshot.detail());
    return view;
  }
}
