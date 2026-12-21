import {
  createAppointmentAction,
  rescheduleAppointmentAction,
  setAppointmentStatusAction,
} from "@/app/actions";
import { Field, GhostButton, PrimaryButton, inputClass } from "@/components/ui";
import type { AppointmentWithPatient, Patient } from "@/lib/types";

export function NewAppointmentForm({
  patients,
  date,
  view,
}: {
  patients: Patient[];
  date: string;
  view: string;
}) {
  return (
    <form action={createAppointmentAction} className="space-y-3">
      <input type="hidden" name="view" value={view} />
      <Field label="Paciente">
        <select className={inputClass} name="patient_id" required defaultValue="">
          <option value="" disabled>
            Selecione
          </option>
          {patients.map((patient) => (
            <option key={patient.id} value={patient.id}>
              {patient.name}
            </option>
          ))}
        </select>
      </Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Data">
          <input className={inputClass} type="date" name="date" defaultValue={date} required />
        </Field>
        <Field label="Horário">
          <input className={inputClass} type="time" name="time" defaultValue="08:00" required />
        </Field>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Duração (min)">
          <input className={inputClass} type="number" name="duration_min" defaultValue={50} min={20} />
        </Field>
        <Field label="Tipo">
          <select className={inputClass} name="kind" defaultValue="individual">
            <option value="individual">Individual</option>
            <option value="dupla">Dupla</option>
            <option value="grupo">Grupo</option>
          </select>
        </Field>
      </div>
      <Field label="Observação">
        <input className={inputClass} name="notes" />
      </Field>
      <PrimaryButton type="submit">Agendar</PrimaryButton>
    </form>
  );
}

export function AppointmentCard({
  appointment,
  view,
  date,
}: {
  appointment: AppointmentWithPatient;
  view: string;
  date: string;
}) {
  const cancelled = appointment.status === "cancelado";
  return (
    <article className="rounded-xl border border-line bg-white p-3">
      <div className="flex items-start justify-between gap-2">
        <div>
          <p className="font-medium">
            {appointment.starts_at.slice(11, 16)} · {appointment.patient_name}
          </p>
          <p className="text-xs text-muted">
            {appointment.kind} · {appointment.duration_min} min · {appointment.status}
          </p>
          {appointment.notes ? <p className="mt-1 text-xs text-muted">{appointment.notes}</p> : null}
        </div>
      </div>
      {!cancelled ? (
        <div className="mt-3 space-y-2">
          <form action={rescheduleAppointmentAction} className="flex flex-wrap items-end gap-2">
            <input type="hidden" name="id" value={appointment.id} />
            <input type="hidden" name="view" value={view} />
            <label className="text-xs">
              Nova data
              <input
                className={`${inputClass} mt-1`}
                type="date"
                name="date"
                defaultValue={appointment.starts_at.slice(0, 10)}
              />
            </label>
            <label className="text-xs">
              Horário
              <input
                className={`${inputClass} mt-1`}
                type="time"
                name="time"
                defaultValue={appointment.starts_at.slice(11, 16)}
              />
            </label>
            <GhostButton type="submit">Remarcar</GhostButton>
          </form>
          <div className="flex flex-wrap gap-2">
            {appointment.status === "agendado" ? (
              <form action={setAppointmentStatusAction}>
                <input type="hidden" name="id" value={appointment.id} />
                <input type="hidden" name="view" value={view} />
                <input type="hidden" name="date" value={date} />
                <input type="hidden" name="status" value="realizado" />
                <GhostButton type="submit">Realizado</GhostButton>
              </form>
            ) : null}
            <form action={setAppointmentStatusAction}>
              <input type="hidden" name="id" value={appointment.id} />
              <input type="hidden" name="view" value={view} />
              <input type="hidden" name="date" value={date} />
              <input type="hidden" name="status" value="cancelado" />
              <GhostButton type="submit">Cancelar</GhostButton>
            </form>
          </div>
        </div>
      ) : null}
    </article>
  );
}
