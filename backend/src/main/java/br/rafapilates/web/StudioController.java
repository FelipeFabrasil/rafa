package br.rafapilates.web;

import br.rafapilates.auth.AuthService;
import br.rafapilates.auth.SessionService;
import br.rafapilates.service.MessageService;
import br.rafapilates.service.StudioClock;
import br.rafapilates.service.StudioService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class StudioController {
  private final SessionService sessions;
  private final AuthService auth;
  private final StudioService studio;
  private final MessageService messages;
  private final StudioClock clock;

  public StudioController(
      SessionService sessions,
      AuthService auth,
      StudioService studio,
      MessageService messages,
      StudioClock clock) {
    this.sessions = sessions;
    this.auth = auth;
    this.studio = studio;
    this.messages = messages;
    this.clock = clock;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }

  @PostMapping("/auth/login")
  public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
    Map<String, Object> result =
        auth.login(body.getOrDefault("usuario", ""), body.getOrDefault("senha", ""));
    if (Boolean.TRUE.equals(result.get("primeiroAcesso"))) {
      return ResponseEntity.ok(result);
    }
    return withSession(result);
  }

  @PostMapping("/auth/primeiro-acesso")
  public ResponseEntity<Map<String, Object>> firstAccess(@RequestBody Map<String, String> body) {
    return withSession(
        auth.completeFirstAccess(
            body.getOrDefault("usuario", ""),
            body.getOrDefault("codigo", ""),
            body.getOrDefault("senha", ""),
            body.getOrDefault("confirmacao", "")));
  }

  @PostMapping("/auth/redefinir-senha")
  public ResponseEntity<Map<String, Object>> resetPassword(@RequestBody Map<String, String> body) {
    return withSession(
        auth.resetPassword(
            body.getOrDefault("usuario", ""),
            body.getOrDefault("codigo", ""),
            body.getOrDefault("senha", ""),
            body.getOrDefault("confirmacao", "")));
  }

  @PostMapping("/auth/logout")
  public ResponseEntity<Map<String, String>> logout() {
    ResponseCookie cookie =
        ResponseCookie.from(SessionService.COOKIE, "")
            .httpOnly(true)
            .sameSite("Lax")
            .path("/")
            .maxAge(Duration.ZERO)
            .build();
    return ResponseEntity.ok()
        .header(HttpHeaders.SET_COOKIE, cookie.toString())
        .body(Map.of("ok", "saiu"));
  }

  @GetMapping("/auth/me")
  public Map<String, String> me(HttpServletRequest request) {
    return auth.profile(String.valueOf(request.getAttribute("staffUser")));
  }

  private ResponseEntity<Map<String, Object>> withSession(Map<String, Object> result) {
    String user = String.valueOf(result.get("usuario"));
    ResponseCookie cookie =
        ResponseCookie.from(SessionService.COOKIE, sessions.createSessionValue(user))
            .httpOnly(true)
            .sameSite("Lax")
            .path("/")
            .maxAge(Duration.ofHours(12))
            .build();
    return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(result);
  }

  @GetMapping("/dashboard")
  public Map<String, Object> dashboard() {
    return studio.dashboard();
  }

  @GetMapping("/patients")
  public List<Map<String, Object>> patients(@RequestParam(defaultValue = "true") boolean includeInactive) {
    return studio.listPatients(includeInactive);
  }

  @PostMapping("/patients")
  public Map<String, Object> createPatient(@RequestBody Map<String, Object> body) {
    return studio.createPatient(body);
  }

  @GetMapping("/patients/{id}")
  public Map<String, Object> patient(@PathVariable long id) {
    return studio.getPatient(id);
  }

  @PutMapping("/patients/{id}")
  public Map<String, Object> updatePatient(@PathVariable long id, @RequestBody Map<String, Object> body) {
    return studio.updatePatient(id, body);
  }

  @GetMapping("/patients/{id}/notes")
  public List<Map<String, Object>> notes(@PathVariable long id) {
    return studio.listNotes(id);
  }

  @PostMapping("/patients/{id}/notes")
  public Map<String, Object> addNote(@PathVariable long id, @RequestBody Map<String, Object> body) {
    return studio.addNote(id, body);
  }

  @GetMapping("/patients/{id}/pilates-evolutions")
  public List<Map<String, Object>> pilatesEvolutions(@PathVariable long id) {
    return studio.listPilatesEvolutions(id);
  }

  @PostMapping("/patients/{id}/pilates-evolutions")
  public Map<String, Object> addPilatesEvolution(
      @PathVariable long id, @RequestBody Map<String, Object> body) {
    return studio.addPilatesEvolution(id, body);
  }

  @GetMapping("/patients/{id}/pilates-ficha.pdf")
  public ResponseEntity<byte[]> pilatesSheet(
      @PathVariable long id, @RequestParam(required = false) String date) {
    byte[] pdf = studio.pilatesSheetPdf(id, date);
    ContentDisposition disposition =
        ContentDisposition.attachment().filename(studio.pilatesSheetFilename(id, date)).build();
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf);
  }

  @GetMapping("/patients/{id}/prontuario.pdf")
  public ResponseEntity<byte[]> patientRecord(
      @PathVariable long id, @RequestParam(required = false) String date) {
    byte[] pdf = studio.patientRecordPdf(id, date);
    ContentDisposition disposition =
        ContentDisposition.attachment().filename(studio.patientRecordFilename(id, date)).build();
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .contentType(MediaType.APPLICATION_PDF)
        .body(pdf);
  }

  @GetMapping("/appointments")
  public List<Map<String, Object>> appointments(
      @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
    String start = from == null || from.isBlank() ? clock.todayISO() + "T00:00" : from;
    String end = to == null || to.isBlank() ? clock.addDaysISO(clock.todayISO(), 1) + "T00:00" : to;
    return studio.listAppointments(start, end);
  }

  @PostMapping("/appointments")
  public Map<String, Object> createAppointment(@RequestBody Map<String, Object> body) {
    return studio.createAppointment(body);
  }

  @PostMapping("/appointments/{id}/reschedule")
  public Map<String, Object> reschedule(@PathVariable long id, @RequestBody Map<String, Object> body) {
    return studio.rescheduleAppointment(id, body);
  }

  @PostMapping("/appointments/{id}/status")
  public Map<String, Object> status(@PathVariable long id, @RequestBody Map<String, String> body) {
    return studio.setAppointmentStatus(id, body.getOrDefault("status", ""));
  }

  @GetMapping("/fees")
  public List<Map<String, Object>> fees() {
    return studio.listFees();
  }

  @PostMapping("/fees/{id}/pay")
  public Map<String, Object> pay(@PathVariable long id) {
    return studio.markFeePaid(id);
  }

  @PostMapping("/fees/{id}/reopen")
  public Map<String, Object> reopen(@PathVariable long id) {
    return studio.reopenFee(id);
  }

  @GetMapping("/fees/generate/preview")
  public Map<String, Object> generatePreview(@RequestParam(defaultValue = "") String competence) {
    return studio.feeDraft(competence);
  }

  @PostMapping("/fees/generate")
  public Map<String, Object> generate(@RequestBody Map<String, Object> body) {
    return studio.generateFees(body);
  }

  @GetMapping("/messages")
  public List<Map<String, Object>> messageHistory() {
    return studio.listMessages();
  }

  @GetMapping("/evolution/status")
  public Map<String, Object> evolutionStatus() {
    return studio.evolutionStatus();
  }

  @PostMapping("/messages/reminders")
  public MessageService.ReminderSummary reminders() {
    return messages.runFeeReminders();
  }

  @PostMapping("/messages/{id}/retry")
  public Map<String, Object> retry(@PathVariable long id) {
    return studio.retryMessage(id);
  }
}
