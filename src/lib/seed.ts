import { getDb } from "./db";
import { addDaysISO, currentCompetence, todayISO } from "./dates";
import { countPatients } from "./queries";

function stamp(): string {
  return new Date().toISOString();
}

export function seedDemoData(options?: { force?: boolean }) {
  const db = getDb();
  if (!options?.force && countPatients() > 0) return { seeded: false };

  const today = todayISO();
  const competence = currentCompetence();
  const dueSoon = addDaysISO(today, 2);
  const dueLater = addDaysISO(today, 10);
  const overdue = addDaysISO(today, -5);
  const created = stamp();

  const tx = db.transaction(() => {
    db.exec(`
      DELETE FROM message_logs;
      DELETE FROM monthly_fees;
      DELETE FROM appointments;
      DELETE FROM evolution_notes;
      DELETE FROM patients;
    `);

    const insertPatient = db.prepare(
      `INSERT INTO patients (name, phone, email, birth_date, anamnesis, status, created_at)
       VALUES (@name, @phone, @email, @birth_date, @anamnesis, @status, @created_at)`,
    );

    const patients = [
      {
        name: "Ana Beatriz Costa",
        phone: "11900000001",
        email: "ana.costa@exemplo.local",
        birth_date: "1991-04-12",
        anamnesis:
          "Queixa de dor lombar leve após longos períodos sentada. Sem cirurgias recentes. Objetivo: mobilidade e fortalecimento de core.",
        status: "ativo",
      },
      {
        name: "Bruno Henrique Lima",
        phone: "11900000002",
        email: "bruno.lima@exemplo.local",
        birth_date: "1986-09-03",
        anamnesis:
          "Retorno ao exercício após pausa. Relata rigidez em ombros. Objetivo: postura e condicionamento.",
        status: "ativo",
      },
      {
        name: "Camila Duarte",
        phone: "11900000003",
        email: "camila.duarte@exemplo.local",
        birth_date: "1998-01-22",
        anamnesis:
          "Pós-parto há 8 meses, liberada para atividade. Objetivo: fortalecimento de assoalho pélvico e estabilidade.",
        status: "ativo",
      },
      {
        name: "Diego Martins",
        phone: "11900000004",
        email: "diego.martins@exemplo.local",
        birth_date: "1979-11-30",
        anamnesis:
          "Histórico de condromalácia patelar controlada. Evitar impacto. Objetivo: fortalecimento de membros inferiores.",
        status: "ativo",
      },
      {
        name: "Elena Souza",
        phone: "11900000005",
        email: "elena.souza@exemplo.local",
        birth_date: "2001-07-18",
        anamnesis:
          "Praticante iniciante, sem restrições relatadas. Objetivo: flexibilidade e consciência corporal.",
        status: "ativo",
      },
      {
        name: "Fabio Nogueira",
        phone: "11900000006",
        email: "fabio.nogueira@exemplo.local",
        birth_date: "1990-02-09",
        anamnesis: "Paciente inativo. Último ciclo encerrado a pedido.",
        status: "inativo",
      },
    ];

    const ids: number[] = [];
    for (const patient of patients) {
      const result = insertPatient.run({ ...patient, created_at: created });
      ids.push(Number(result.lastInsertRowid));
    }

    const insertNote = db.prepare(
      `INSERT INTO evolution_notes (patient_id, recorded_at, professional, content, pain_level, created_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
    );
    insertNote.run(
      ids[0],
      addDaysISO(today, -14),
      "Rafaela Mendes",
      "Primeira sessão: avaliação de mobilidade de quadril e coluna. Dor lombar 4/10 ao final do dia. Iniciado trabalho de respiração e ativação de transverso.",
      4,
      created,
    );
    insertNote.run(
      ids[0],
      addDaysISO(today, -7),
      "Rafaela Mendes",
      "Melhora na consciência da pelve neutra. Dor lombar reduzida para 2/10. Progrediu para ponte e Hundred com boa execução.",
      2,
      created,
    );
    insertNote.run(
      ids[2],
      addDaysISO(today, -10),
      "Rafaela Mendes",
      "Sessão focada em ativação de assoalho pélvico e estabilidade de tronco. Sem desconforto. Combinado evitar flexão excessiva de tronco nesta fase.",
      0,
      created,
    );
    insertNote.run(
      ids[3],
      addDaysISO(today, -3),
      "Rafaela Mendes",
      "Joelho estável durante agachamento no reformer com carga leve. Sem crepitação dolorosa. Mantida restrição de impacto.",
      1,
      created,
    );

    const insertAppt = db.prepare(
      `INSERT INTO appointments (patient_id, starts_at, duration_min, kind, status, notes, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
    );
    const weekSlots: Array<[number, number, string, string, string | null]> = [
      [0, 0, "08:00", "individual", "Sessão de lombar"],
      [1, 0, "09:00", "individual", null],
      [2, 1, "10:00", "individual", "Pós-parto"],
      [4, 1, "18:00", "dupla", null],
      [3, 2, "07:30", "individual", "Joelho"],
      [0, 2, "17:00", "grupo", null],
      [1, 3, "08:00", "individual", null],
      [2, 4, "09:30", "individual", null],
      [4, 4, "16:00", "individual", null],
    ];
    // Place demo slots on the current week, using today's weekday as anchor via offsets from Monday.
    const mondayOffset = (() => {
      const [y, m, d] = today.split("-").map(Number);
      const day = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
      return day === 0 ? 6 : day - 1;
    })();
    for (const [patientIndex, weekday, time, kind, notes] of weekSlots) {
      const date = addDaysISO(today, weekday - mondayOffset);
      const status = date < today ? "realizado" : "agendado";
      insertAppt.run(
        ids[patientIndex],
        `${date}T${time}`,
        50,
        kind,
        status,
        notes,
        created,
        created,
      );
    }
    // Guarantee at least one appointment today for the day view.
    insertAppt.run(
      ids[0],
      `${today}T19:00`,
      50,
      "individual",
      "agendado",
      "Horário de demonstração",
      created,
      created,
    );

    const insertFee = db.prepare(
      `INSERT INTO monthly_fees (patient_id, competence, amount_cents, due_date, status, paid_at, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)`,
    );
    insertFee.run(ids[0], competence, 32000, addDaysISO(today, -2), "pago", `${addDaysISO(today, -3)}T10:00`, created);
    insertFee.run(ids[1], competence, 32000, dueSoon, "pendente", null, created);
    insertFee.run(ids[2], competence, 28000, overdue, "pendente", null, created);
    insertFee.run(ids[3], competence, 32000, today, "pendente", null, created);
    insertFee.run(ids[4], competence, 28000, dueLater, "pendente", null, created);
  });

  tx();
  return { seeded: true };
}

export function ensureDemoData() {
  seedDemoData();
}
