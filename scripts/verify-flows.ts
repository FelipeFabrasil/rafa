import { spawn } from "node:child_process";
import fs from "node:fs";
import path from "node:path";

async function main() {
  const dbPath = path.resolve("data/verify.db");
  for (const suffix of ["", "-wal", "-shm"]) {
    const file = dbPath + suffix;
    if (fs.existsSync(file)) fs.unlinkSync(file);
  }

  process.env.DATABASE_PATH = dbPath;
  process.env.EVOLUTION_REMINDER_DAYS = "3";
  delete process.env.EVOLUTION_BASE_URL;
  delete process.env.EVOLUTION_API_KEY;
  delete process.env.EVOLUTION_INSTANCE;

  const { seedDemoData } = await import("../src/lib/seed");
  const { getDb } = await import("../src/lib/db");
  const { getAppointment, listFees, listNotes, feeViewStatus } = await import("../src/lib/queries");
  const { notifyAppointmentScheduled, runFeeReminders } = await import("../src/lib/messages");
  const { todayISO, addDaysISO } = await import("../src/lib/dates");

  function assert(condition: unknown, message: string) {
    if (!condition) throw new Error(message);
  }

  seedDemoData({ force: true });
  const db = getDb();
  const today = todayISO();

  const patient = db.prepare("SELECT id, name, phone FROM patients WHERE status = 'ativo' LIMIT 1").get() as {
    id: number;
    name: string;
    phone: string;
  };

  const now = `${today}T12:00`;
  const inserted = db
    .prepare(
      `INSERT INTO appointments (patient_id, starts_at, duration_min, kind, status, notes, created_at, updated_at)
       VALUES (?, ?, 50, 'individual', 'agendado', 'verificacao', ?, ?)`,
    )
    .run(patient.id, `${addDaysISO(today, 1)}T15:00`, now, now);
  const appointmentId = Number(inserted.lastInsertRowid);
  const appointment = getAppointment(appointmentId);
  assert(appointment, "agendamento não foi gravado");

  const failedSend = await notifyAppointmentScheduled(appointment!, false);
  assert(failedSend.status === "falhou", "sem credenciais o envio deveria falhar");
  assert(getAppointment(appointmentId)?.status === "agendado", "falha de mensagem não pode desfazer o agendamento");

  db.prepare("UPDATE appointments SET starts_at = ?, updated_at = ? WHERE id = ?").run(
    `${addDaysISO(today, 2)}T16:30`,
    `${today}T12:05`,
    appointmentId,
  );
  assert(getAppointment(appointmentId)?.starts_at.endsWith("T16:30"), "remarcação não persistiu");

  db.prepare("UPDATE appointments SET status = 'cancelado' WHERE id = ?").run(appointmentId);
  assert(getAppointment(appointmentId)?.status === "cancelado", "cancelamento não persistiu");

  const notesBefore = listNotes(patient.id).length;
  db.prepare(
    `INSERT INTO evolution_notes (patient_id, recorded_at, professional, content, pain_level, created_at)
     VALUES (?, ?, 'Verificação', 'Paciente evoluiu bem na sessão de verificação.', 1, ?)`,
  ).run(patient.id, today, now);
  assert(listNotes(patient.id).length === notesBefore + 1, "evolução não foi registrada");

  const fees = listFees();
  assert(fees.some((fee) => feeViewStatus(fee, today) === "atrasado"), "faltou mensalidade atrasada no seed");
  assert(fees.some((fee) => feeViewStatus(fee, today) === "vence_em_breve"), "faltou mensalidade a vencer");
  assert(fees.some((fee) => feeViewStatus(fee, today) === "pago"), "faltou mensalidade paga");

  const reminderFail = await runFeeReminders();
  assert(reminderFail.failed > 0, "lembretes sem credencial deveriam falhar de forma registrada");
  const failedLogs = db.prepare("SELECT COUNT(*) AS n FROM message_logs WHERE status = 'falhou'").get() as { n: number };
  assert(failedLogs.n > 0, "falhas de mensagem não foram registradas");

  const mock = spawn("node", ["scripts/mock-evolution.mjs"], {
    env: { ...process.env, MOCK_EVOLUTION_PORT: "4010", MOCK_EVOLUTION_KEY: "mock-key" },
    stdio: "ignore",
  });

  await new Promise((resolve) => setTimeout(resolve, 400));
  process.env.EVOLUTION_BASE_URL = "http://127.0.0.1:4010";
  process.env.EVOLUTION_API_KEY = "mock-key";
  process.env.EVOLUTION_INSTANCE = "rafa";

  const reminderOk = await runFeeReminders();
  mock.kill();

  assert(reminderOk.sent > 0, "com o mock da Evolution os lembretes deveriam ser enviados");
  const sentLogs = db.prepare("SELECT COUNT(*) AS n FROM message_logs WHERE status = 'enviado'").get() as { n: number };
  assert(sentLogs.n > 0, "envios bem-sucedidos não foram registrados");

  console.log(
    JSON.stringify(
      {
        ok: true,
        appointmentId,
        reminderFail,
        reminderOk,
        failedLogs: failedLogs.n,
        sentLogs: sentLogs.n,
      },
      null,
      2,
    ),
  );
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
