import { getDb } from "./db";
import {
  competenceLabel,
  formatDateBR,
  formatDateTimeBR,
  formatMoney,
  nowLocalDateTime,
  todayISO,
} from "./dates";
import { sendEvolutionText } from "./evolution";
import { normalizeWhatsAppNumber } from "./phone";
import { reminderWindowDays } from "./queries";
import type { AppointmentWithPatient, FeeWithPatient, MessageKind, Patient } from "./types";

function studioName(): string {
  return process.env.STUDIO_NAME?.trim() || "Rafa Pilates";
}

function kindLabel(kind: string): string {
  if (kind === "dupla") return "aula em dupla";
  if (kind === "grupo") return "aula em grupo";
  return "aula individual";
}

export function appointmentMessage(
  patientName: string,
  appointment: Pick<AppointmentWithPatient, "starts_at" | "kind">,
  rescheduled: boolean,
): string {
  const when = formatDateTimeBR(appointment.starts_at);
  const action = rescheduled ? "foi reagendado" : "foi agendado";
  return `Olá, ${patientName}! Seu horário no ${studioName()} ${action} para ${when} (${kindLabel(appointment.kind)}). Se precisar remarcar, é só responder esta mensagem.`;
}

export function feeReminderMessage(fee: FeeWithPatient, today = todayISO()): string {
  const valor = formatMoney(fee.amount_cents);
  const competencia = competenceLabel(fee.competence);
  if (fee.due_date === today) {
    return `Olá, ${fee.patient_name}! A mensalidade de ${competencia} do ${studioName()}, no valor de ${valor}, vence hoje (${formatDateBR(fee.due_date)}). Qualquer dúvida, estamos à disposição.`;
  }
  return `Olá, ${fee.patient_name}! A mensalidade de ${competencia} do ${studioName()}, no valor de ${valor}, vence em ${formatDateBR(fee.due_date)}. Qualquer dúvida, estamos à disposição.`;
}

export function feeOverdueMessage(fee: FeeWithPatient): string {
  const valor = formatMoney(fee.amount_cents);
  const competencia = competenceLabel(fee.competence);
  return `Olá, ${fee.patient_name}! A mensalidade de ${competencia} do ${studioName()}, no valor de ${valor}, venceu em ${formatDateBR(fee.due_date)} e ainda consta em aberto. Podemos ajudar com o pagamento?`;
}

type DispatchInput = {
  kind: MessageKind;
  patient: Pick<Patient, "id" | "name" | "phone">;
  body: string;
  dedupeKey: string;
  appointmentId?: number | null;
  feeId?: number | null;
  retryFailed?: boolean;
};

export type DispatchResult = {
  skipped: boolean;
  status: "enviado" | "falhou" | "ignorado";
  error: string | null;
};

export async function dispatchMessage(input: DispatchInput): Promise<DispatchResult> {
  const db = getDb();
  const existing = db
    .prepare("SELECT id, status FROM message_logs WHERE dedupe_key = ?")
    .get(input.dedupeKey) as { id: number; status: string } | undefined;

  if (existing?.status === "enviado") {
    return { skipped: true, status: "ignorado", error: null };
  }
  if (existing && existing.status === "falhou" && !input.retryFailed) {
    return { skipped: true, status: "falhou", error: "Envio anterior falhou." };
  }

  const now = nowLocalDateTime();
  const phone = normalizeWhatsAppNumber(input.patient.phone);
  let status: "enviado" | "falhou" = "falhou";
  let error: string | null = null;
  let providerId: string | null = null;

  if (!phone) {
    error = "Paciente sem telefone válido para WhatsApp.";
  } else {
    const result = await sendEvolutionText(phone, input.body);
    if (result.ok) {
      status = "enviado";
      providerId = result.providerId;
    } else {
      error = result.error;
    }
  }

  if (existing) {
    db.prepare(
      `UPDATE message_logs
       SET kind = ?, patient_id = ?, appointment_id = ?, fee_id = ?, phone = ?, body = ?,
           status = ?, error = ?, provider_id = ?, updated_at = ?
       WHERE id = ?`,
    ).run(
      input.kind,
      input.patient.id,
      input.appointmentId ?? null,
      input.feeId ?? null,
      phone,
      input.body,
      status,
      error,
      providerId,
      now,
      existing.id,
    );
  } else {
    db.prepare(
      `INSERT INTO message_logs
        (kind, patient_id, appointment_id, fee_id, phone, body, status, error, provider_id, dedupe_key, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    ).run(
      input.kind,
      input.patient.id,
      input.appointmentId ?? null,
      input.feeId ?? null,
      phone,
      input.body,
      status,
      error,
      providerId,
      input.dedupeKey,
      now,
      now,
    );
  }

  return { skipped: false, status, error };
}

export async function notifyAppointmentScheduled(
  appointment: AppointmentWithPatient,
  rescheduled = false,
): Promise<DispatchResult> {
  const patient = {
    id: appointment.patient_id,
    name: appointment.patient_name,
    phone: appointment.patient_phone,
  };
  const kind: MessageKind = rescheduled ? "reagendamento" : "agendamento";
  const stamp = rescheduled ? appointment.updated_at : appointment.created_at;
  return dispatchMessage({
    kind,
    patient,
    body: appointmentMessage(appointment.patient_name, appointment, rescheduled),
    dedupeKey: `${kind}:${appointment.id}:${stamp}`,
    appointmentId: appointment.id,
    retryFailed: true,
  });
}

export async function runFeeReminders(): Promise<{
  considered: number;
  sent: number;
  failed: number;
  skipped: number;
}> {
  const db = getDb();
  const today = todayISO();
  const horizon = (() => {
    const days = reminderWindowDays();
    const [y, m, d] = today.split("-").map(Number);
    return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
  })();

  const fees = db
    .prepare(
      `SELECT f.*, p.name AS patient_name, p.phone AS patient_phone, p.status AS patient_status
       FROM monthly_fees f
       JOIN patients p ON p.id = f.patient_id
       WHERE f.status = 'pendente' AND p.status = 'ativo' AND f.due_date <= ?`,
    )
    .all(horizon) as FeeWithPatient[];

  let sent = 0;
  let failed = 0;
  let skipped = 0;

  for (const fee of fees) {
    const overdue = fee.due_date < today;
    const kind: MessageKind = overdue ? "cobranca_vencimento" : "lembrete_vencimento";
    const body = overdue ? feeOverdueMessage(fee) : feeReminderMessage(fee, today);
    const result = await dispatchMessage({
      kind,
      patient: {
        id: fee.patient_id,
        name: fee.patient_name,
        phone: fee.patient_phone,
      },
      body,
      dedupeKey: `${kind}:${fee.id}`,
      feeId: fee.id,
      retryFailed: true,
    });
    if (result.skipped && result.status === "ignorado") skipped += 1;
    else if (result.status === "enviado") sent += 1;
    else failed += 1;
  }

  return { considered: fees.length, sent, failed, skipped };
}
