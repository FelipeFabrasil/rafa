import { getDb } from "./db";
import { addDaysISO, todayISO } from "./dates";
import type {
  AppointmentWithPatient,
  EvolutionNote,
  FeeViewStatus,
  FeeWithPatient,
  MessageLogWithPatient,
  Patient,
} from "./types";

export function reminderWindowDays(): number {
  const raw = Number(process.env.EVOLUTION_REMINDER_DAYS ?? "3");
  if (!Number.isFinite(raw) || raw < 0) return 3;
  return Math.floor(raw);
}

export function feeViewStatus(
  fee: { status: string; due_date: string },
  today = todayISO(),
): FeeViewStatus {
  if (fee.status === "pago") return "pago";
  if (fee.due_date < today) return "atrasado";
  const soon = addDaysISO(today, reminderWindowDays());
  if (fee.due_date <= soon) return "vence_em_breve";
  return "pendente";
}

export function listPatients(includeInactive = true): Patient[] {
  const db = getDb();
  if (includeInactive) {
    return db
      .prepare("SELECT * FROM patients ORDER BY name COLLATE NOCASE")
      .all() as Patient[];
  }
  return db
    .prepare(
      "SELECT * FROM patients WHERE status = 'ativo' ORDER BY name COLLATE NOCASE",
    )
    .all() as Patient[];
}

export function getPatient(id: number): Patient | null {
  return (
    (getDb().prepare("SELECT * FROM patients WHERE id = ?").get(id) as
      | Patient
      | undefined) ?? null
  );
}

export function listNotes(patientId: number): EvolutionNote[] {
  return getDb()
    .prepare(
      "SELECT * FROM evolution_notes WHERE patient_id = ? ORDER BY recorded_at DESC, id DESC",
    )
    .all(patientId) as EvolutionNote[];
}

export function listAppointmentsBetween(
  startInclusive: string,
  endExclusive: string,
): AppointmentWithPatient[] {
  return getDb()
    .prepare(
      `SELECT a.*, p.name AS patient_name, p.phone AS patient_phone
       FROM appointments a
       JOIN patients p ON p.id = a.patient_id
       WHERE a.starts_at >= ? AND a.starts_at < ?
       ORDER BY a.starts_at`,
    )
    .all(startInclusive, endExclusive) as AppointmentWithPatient[];
}

export function getAppointment(id: number): AppointmentWithPatient | null {
  return (
    (getDb()
      .prepare(
        `SELECT a.*, p.name AS patient_name, p.phone AS patient_phone
         FROM appointments a
         JOIN patients p ON p.id = a.patient_id
         WHERE a.id = ?`,
      )
      .get(id) as AppointmentWithPatient | undefined) ?? null
  );
}

export function listFees(): FeeWithPatient[] {
  return getDb()
    .prepare(
      `SELECT f.*, p.name AS patient_name, p.phone AS patient_phone, p.status AS patient_status
       FROM monthly_fees f
       JOIN patients p ON p.id = f.patient_id
       ORDER BY f.due_date, p.name COLLATE NOCASE`,
    )
    .all() as FeeWithPatient[];
}

export function listMessages(limit = 80): MessageLogWithPatient[] {
  return getDb()
    .prepare(
      `SELECT m.*, p.name AS patient_name
       FROM message_logs m
       LEFT JOIN patients p ON p.id = m.patient_id
       ORDER BY m.id DESC
       LIMIT ?`,
    )
    .all(limit) as MessageLogWithPatient[];
}

export function countPatients(): number {
  const row = getDb().prepare("SELECT COUNT(*) AS n FROM patients").get() as {
    n: number;
  };
  return row.n;
}
