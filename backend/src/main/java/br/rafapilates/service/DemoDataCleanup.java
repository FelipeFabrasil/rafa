package br.rafapilates.service;

import br.rafapilates.domain.Patient;
import br.rafapilates.repo.PatientRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remove só os cadastros de demonstração conhecidos e o que estiver ligado a eles.
 * Não apaga a tabela de pacientes inteira e não mexe em {@code staff_accounts}.
 */
@Service
public class DemoDataCleanup {
  private final PatientRepository patients;
  private final JdbcTemplate jdbc;

  public DemoDataCleanup(PatientRepository patients, JdbcTemplate jdbc) {
    this.patients = patients;
    this.jdbc = jdbc;
  }

  public List<Patient> preview() {
    List<Patient> found = new ArrayList<>();
    for (Patient patient : patients.findAllByOrderByNameAsc()) {
      if (DemoPatients.matches(patient.getName(), patient.getPhone(), patient.getEmail())) {
        found.add(patient);
      }
    }
    return found;
  }

  @Transactional
  public Map<String, Integer> removeKnownDemoRows() {
    List<Long> ids = preview().stream().map(Patient::getId).toList();
    Map<String, Integer> removed = new LinkedHashMap<>();
    removed.put("messageLogs", 0);
    removed.put("monthlyFees", 0);
    removed.put("appointments", 0);
    removed.put("pilatesEvolutions", 0);
    removed.put("evolutionNotes", 0);
    removed.put("patients", 0);
    if (ids.isEmpty()) {
      return removed;
    }

    String in = placeholders(ids.size());
    Object[] args = ids.toArray();
    removed.put(
        "messageLogs",
        jdbc.update(
            "DELETE FROM message_logs WHERE patient_id IN ("
                + in
                + ") OR appointment_id IN (SELECT id FROM appointments WHERE patient_id IN ("
                + in
                + ")) OR fee_id IN (SELECT id FROM monthly_fees WHERE patient_id IN ("
                + in
                + "))",
            concat(args, args, args)));
    removed.put("monthlyFees", jdbc.update("DELETE FROM monthly_fees WHERE patient_id IN (" + in + ")", args));
    removed.put("appointments", jdbc.update("DELETE FROM appointments WHERE patient_id IN (" + in + ")", args));
    removed.put(
        "pilatesEvolutions",
        jdbc.update("DELETE FROM pilates_evolutions WHERE patient_id IN (" + in + ")", args));
    removed.put(
        "evolutionNotes", jdbc.update("DELETE FROM evolution_notes WHERE patient_id IN (" + in + ")", args));
    removed.put("patients", jdbc.update("DELETE FROM patients WHERE id IN (" + in + ")", args));
    return removed;
  }

  private static String placeholders(int count) {
    return String.join(", ", java.util.Collections.nCopies(count, "?"));
  }

  private static Object[] concat(Object[] first, Object[] second, Object[] third) {
    Object[] all = new Object[first.length + second.length + third.length];
    System.arraycopy(first, 0, all, 0, first.length);
    System.arraycopy(second, 0, all, first.length, second.length);
    System.arraycopy(third, 0, all, first.length + second.length, third.length);
    return all;
  }
}
