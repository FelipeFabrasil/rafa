package br.rafapilates.service;

import br.rafapilates.domain.Appointment;
import br.rafapilates.domain.Patient;
import br.rafapilates.domain.PersonKinds;
import br.rafapilates.web.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Uma agenda da Rafa: fisioterapia ocupa o horário sozinha; Pilates pode
 * reunir vários alunos no mesmo início. Horários da mesma pessoa ou da Rafa
 * não podem se cruzar.
 */
public final class AgendaBookingRules {
  private AgendaBookingRules() {}

  public static void assertCanBook(
      Patient person,
      String startsAt,
      int durationMin,
      Long ignoreAppointmentId,
      List<Appointment> occupying,
      Map<Long, Patient> people,
      StudioClock clock) {
    if (!PersonKinds.isKnown(person.getKind())) {
      throw new ApiException(400, "Classifique o cadastro como paciente ou aluno antes de agendar.");
    }
    LocalDateTime start = clock.parseLocalDateTime(startsAt);
    LocalDateTime end = start.plusMinutes(durationMin);

    for (Appointment other : occupying) {
      if (ignoreAppointmentId != null && ignoreAppointmentId.equals(other.getId())) {
        continue;
      }
      if (!overlaps(start, end, clock.parseLocalDateTime(other.getStartsAt()), other.getDurationMin())) {
        continue;
      }
      Patient otherPerson = people.get(other.getPatientId());
      String otherKind = otherPerson == null ? null : otherPerson.getKind();
      boolean samePerson = person.getId().equals(other.getPatientId());
      boolean sameStart = startsAt.equals(other.getStartsAt());
      boolean bothAlunos = PersonKinds.isAluno(person.getKind()) && PersonKinds.isAluno(otherKind);

      if (samePerson) {
        throw new ApiException(
            400,
            PersonKinds.label(person.getKind())
                + " já tem horário que cruza este intervalo.");
      }
      if (PersonKinds.isPaciente(person.getKind()) || PersonKinds.isPaciente(otherKind)) {
        throw new ApiException(
            400,
            "Horário de fisioterapia não pode ser compartilhado nem cruzar outro atendimento da Rafa.");
      }
      if (bothAlunos && sameStart) {
        continue;
      }
      throw new ApiException(
          400,
          "A Rafa já tem outro horário que cruza este intervalo. Aula de Pilates e fisioterapia não podem se sobrepor.");
    }
  }

  static boolean overlaps(LocalDateTime start, LocalDateTime end, LocalDateTime otherStart, int otherDuration) {
    LocalDateTime otherEnd = otherStart.plusMinutes(otherDuration);
    return start.isBefore(otherEnd) && otherStart.isBefore(end);
  }
}
