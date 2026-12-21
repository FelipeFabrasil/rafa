"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { getSessionUser, clearSessionCookie, checkCredentials, setSessionCookie } from "@/lib/auth";
import { getDb } from "@/lib/db";
import { currentCompetence, nowLocalDateTime, todayISO } from "@/lib/dates";
import { notifyAppointmentScheduled, runFeeReminders } from "@/lib/messages";
import { getAppointment, getPatient } from "@/lib/queries";
import type { AppointmentKind, AppointmentStatus } from "@/lib/types";

async function requireStaff() {
  const user = await getSessionUser();
  if (!user) redirect("/login");
  return user;
}

function text(form: FormData, key: string): string {
  return String(form.get(key) ?? "").trim();
}

function refreshStudio() {
  revalidatePath("/");
  revalidatePath("/agenda");
  revalidatePath("/pacientes");
  revalidatePath("/prontuario");
  revalidatePath("/financeiro");
  revalidatePath("/mensagens");
}

export async function loginAction(formData: FormData) {
  const user = text(formData, "usuario");
  const password = text(formData, "senha");
  if (!checkCredentials(user, password)) {
    redirect("/login?erro=1");
  }
  await setSessionCookie(user);
  redirect("/");
}

export async function logoutAction() {
  await clearSessionCookie();
  redirect("/login");
}

export async function createPatientAction(formData: FormData) {
  await requireStaff();
  const name = text(formData, "name");
  const phone = text(formData, "phone");
  if (!name || !phone) redirect("/pacientes?erro=Informe%20nome%20e%20telefone");

  const db = getDb();
  const result = db
    .prepare(
      `INSERT INTO patients (name, phone, email, birth_date, anamnesis, status, created_at)
       VALUES (?, ?, ?, ?, ?, 'ativo', ?)`,
    )
    .run(
      name,
      phone,
      text(formData, "email") || null,
      text(formData, "birth_date") || null,
      text(formData, "anamnesis") || null,
      nowLocalDateTime(),
    );

  const patientId = Number(result.lastInsertRowid);
  const amount = Number(text(formData, "mensalidade").replace(",", ".")) || 320;
  const dueDay = Math.min(28, Math.max(1, Number(text(formData, "vencimento")) || 10));
  const competence = currentCompetence();
  const due = `${competence}-${String(dueDay).padStart(2, "0")}`;
  db.prepare(
    `INSERT OR IGNORE INTO monthly_fees (patient_id, competence, amount_cents, due_date, status, paid_at, created_at)
     VALUES (?, ?, ?, ?, 'pendente', NULL, ?)`,
  ).run(patientId, competence, Math.round(amount * 100), due, nowLocalDateTime());

  refreshStudio();
  redirect(`/pacientes/${patientId}?ok=Paciente%20cadastrado`);
}

export async function updatePatientAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  const patient = getPatient(id);
  if (!patient) redirect("/pacientes?erro=Paciente%20n%C3%A3o%20encontrado");

  getDb()
    .prepare(
      `UPDATE patients
       SET name = ?, phone = ?, email = ?, birth_date = ?, anamnesis = ?, status = ?
       WHERE id = ?`,
    )
    .run(
      text(formData, "name") || patient.name,
      text(formData, "phone") || patient.phone,
      text(formData, "email") || null,
      text(formData, "birth_date") || null,
      text(formData, "anamnesis") || null,
      text(formData, "status") === "inativo" ? "inativo" : "ativo",
      id,
    );

  refreshStudio();
  revalidatePath(`/pacientes/${id}`);
  revalidatePath(`/prontuario/${id}`);
  redirect(`/prontuario/${id}?ok=Prontu%C3%A1rio%20atualizado`);
}

export async function addEvolutionAction(formData: FormData) {
  await requireStaff();
  const patientId = Number(text(formData, "patient_id"));
  const content = text(formData, "content");
  if (!getPatient(patientId)) redirect("/prontuario?erro=Paciente%20n%C3%A3o%20encontrado");
  if (!content) redirect(`/prontuario/${patientId}?erro=Descreva%20a%20evolu%C3%A7%C3%A3o`);

  const painRaw = text(formData, "pain_level");
  const pain = painRaw === "" ? null : Number(painRaw);
  getDb()
    .prepare(
      `INSERT INTO evolution_notes (patient_id, recorded_at, professional, content, pain_level, created_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
    )
    .run(
      patientId,
      text(formData, "recorded_at") || todayISO(),
      text(formData, "professional") || "Equipe",
      content,
      pain !== null && Number.isFinite(pain) ? pain : null,
      nowLocalDateTime(),
    );

  refreshStudio();
  revalidatePath(`/prontuario/${patientId}`);
  redirect(`/prontuario/${patientId}?ok=Evolu%C3%A7%C3%A3o%20registrada`);
}

function parseKind(value: string): AppointmentKind {
  if (value === "dupla" || value === "grupo") return value;
  return "individual";
}

export async function createAppointmentAction(formData: FormData) {
  await requireStaff();
  const patientId = Number(text(formData, "patient_id"));
  const date = text(formData, "date");
  const time = text(formData, "time");
  const view = text(formData, "view") || "semana";
  if (!getPatient(patientId) || !date || !time) {
    redirect(`/agenda?view=${view}&data=${date || todayISO()}&erro=Preencha%20paciente,%20data%20e%20hor%C3%A1rio`);
  }

  const now = nowLocalDateTime();
  const result = getDb()
    .prepare(
      `INSERT INTO appointments (patient_id, starts_at, duration_min, kind, status, notes, created_at, updated_at)
       VALUES (?, ?, ?, ?, 'agendado', ?, ?, ?)`,
    )
    .run(
      patientId,
      `${date}T${time}`,
      Number(text(formData, "duration_min")) || 50,
      parseKind(text(formData, "kind")),
      text(formData, "notes") || null,
      now,
      now,
    );

  const appointment = getAppointment(Number(result.lastInsertRowid));
  let messageNote = "Horário agendado.";
  if (appointment) {
    const sent = await notifyAppointmentScheduled(appointment, false);
    if (sent.status === "enviado") {
      messageNote = "Horário agendado e mensagem de confirmação enviada.";
    } else {
      messageNote = `Horário agendado, mas a mensagem não foi enviada: ${sent.error ?? "falha desconhecida"}`;
    }
  }

  refreshStudio();
  redirect(`/agenda?view=${view}&data=${date}&aviso=${encodeURIComponent(messageNote)}`);
}

export async function rescheduleAppointmentAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  const date = text(formData, "date");
  const time = text(formData, "time");
  const view = text(formData, "view") || "semana";
  const current = getAppointment(id);
  if (!current || current.status === "cancelado") {
    redirect(`/agenda?view=${view}&data=${date || todayISO()}&erro=Agendamento%20indispon%C3%ADvel`);
  }
  if (!date || !time) {
    redirect(`/agenda?view=${view}&data=${current.starts_at.slice(0, 10)}&erro=Informe%20a%20nova%20data%20e%20o%20hor%C3%A1rio`);
  }

  const now = nowLocalDateTime();
  getDb()
    .prepare(
      `UPDATE appointments SET starts_at = ?, status = 'agendado', updated_at = ? WHERE id = ?`,
    )
    .run(`${date}T${time}`, now, id);

  const updated = getAppointment(id);
  let messageNote = "Horário remarcado.";
  if (updated) {
    const sent = await notifyAppointmentScheduled(updated, true);
    if (sent.status === "enviado") {
      messageNote = "Horário remarcado e paciente avisado.";
    } else {
      messageNote = `Horário remarcado, mas a mensagem não foi enviada: ${sent.error ?? "falha desconhecida"}`;
    }
  }

  refreshStudio();
  redirect(`/agenda?view=${view}&data=${date}&aviso=${encodeURIComponent(messageNote)}`);
}

export async function setAppointmentStatusAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  const status = text(formData, "status") as AppointmentStatus;
  const view = text(formData, "view") || "semana";
  const date = text(formData, "date") || todayISO();
  const allowed: AppointmentStatus[] = ["agendado", "realizado", "cancelado", "faltou"];
  if (!allowed.includes(status)) {
    redirect(`/agenda?view=${view}&data=${date}&erro=Status%20inv%C3%A1lido`);
  }
  getDb()
    .prepare(`UPDATE appointments SET status = ?, updated_at = ? WHERE id = ?`)
    .run(status, nowLocalDateTime(), id);
  refreshStudio();
  const label = status === "cancelado" ? "Agendamento cancelado." : "Agendamento atualizado.";
  redirect(`/agenda?view=${view}&data=${date}&aviso=${encodeURIComponent(label)}`);
}

export async function markFeePaidAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  getDb()
    .prepare(`UPDATE monthly_fees SET status = 'pago', paid_at = ? WHERE id = ?`)
    .run(nowLocalDateTime(), id);
  refreshStudio();
  redirect("/financeiro?ok=Mensalidade%20marcada%20como%20paga");
}

export async function reopenFeeAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  getDb()
    .prepare(`UPDATE monthly_fees SET status = 'pendente', paid_at = NULL WHERE id = ?`)
    .run(id);
  refreshStudio();
  redirect("/financeiro?ok=Mensalidade%20reaberta");
}

export async function generateFeesAction(formData: FormData) {
  await requireStaff();
  const competence = text(formData, "competence") || currentCompetence();
  const dueDay = Math.min(28, Math.max(1, Number(text(formData, "due_day")) || 10));
  const amount = Number(text(formData, "amount").replace(",", ".")) || 320;
  const due = `${competence}-${String(dueDay).padStart(2, "0")}`;
  const db = getDb();
  const patients = db
    .prepare(`SELECT id FROM patients WHERE status = 'ativo'`)
    .all() as { id: number }[];
  const insert = db.prepare(
    `INSERT OR IGNORE INTO monthly_fees (patient_id, competence, amount_cents, due_date, status, paid_at, created_at)
     VALUES (?, ?, ?, ?, 'pendente', NULL, ?)`,
  );
  const now = nowLocalDateTime();
  let created = 0;
  for (const patient of patients) {
    const result = insert.run(patient.id, competence, Math.round(amount * 100), due, now);
    if (result.changes > 0) created += 1;
  }
  refreshStudio();
  redirect(`/financeiro?ok=${encodeURIComponent(`${created} mensalidade(s) gerada(s) para ${competence}.`)}`);
}

export async function runRemindersAction() {
  await requireStaff();
  const summary = await runFeeReminders();
  refreshStudio();
  const note = `Lembretes processados: ${summary.sent} enviado(s), ${summary.failed} falha(s), ${summary.skipped} já enviado(s).`;
  redirect(`/mensagens?aviso=${encodeURIComponent(note)}`);
}

export async function retryMessageAction(formData: FormData) {
  await requireStaff();
  const id = Number(text(formData, "id"));
  const db = getDb();
  const log = db.prepare("SELECT * FROM message_logs WHERE id = ?").get(id) as
    | {
        id: number;
        kind: string;
        appointment_id: number | null;
        fee_id: number | null;
      }
    | undefined;
  if (!log) redirect("/mensagens?erro=Mensagem%20n%C3%A3o%20encontrada");

  if (log.appointment_id) {
    const appointment = getAppointment(log.appointment_id);
    if (appointment) {
      await notifyAppointmentScheduled(appointment, log.kind === "reagendamento");
    }
  } else {
    await runFeeReminders();
  }
  refreshStudio();
  redirect("/mensagens?aviso=Reenvio%20processado.%20Confira%20o%20status%20no%20hist%C3%B3rico.");
}
