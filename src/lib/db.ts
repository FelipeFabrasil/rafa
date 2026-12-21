import Database from "better-sqlite3";
import fs from "node:fs";
import path from "node:path";

const globalForDb = globalThis as unknown as { rafaDb?: Database.Database };

function databasePath(): string {
  const configured = process.env.DATABASE_PATH?.trim();
  if (configured) return path.resolve(configured);
  return path.resolve(process.cwd(), "data", "rafa.db");
}

function migrate(db: Database.Database) {
  db.exec(`
    PRAGMA foreign_keys = ON;
    PRAGMA journal_mode = WAL;

    CREATE TABLE IF NOT EXISTS patients (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL,
      phone TEXT NOT NULL,
      email TEXT,
      birth_date TEXT,
      anamnesis TEXT,
      status TEXT NOT NULL DEFAULT 'ativo',
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS evolution_notes (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      patient_id INTEGER NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
      recorded_at TEXT NOT NULL,
      professional TEXT NOT NULL,
      content TEXT NOT NULL,
      pain_level INTEGER,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS appointments (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      patient_id INTEGER NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
      starts_at TEXT NOT NULL,
      duration_min INTEGER NOT NULL DEFAULT 50,
      kind TEXT NOT NULL DEFAULT 'individual',
      status TEXT NOT NULL DEFAULT 'agendado',
      notes TEXT,
      created_at TEXT NOT NULL,
      updated_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS monthly_fees (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      patient_id INTEGER NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
      competence TEXT NOT NULL,
      amount_cents INTEGER NOT NULL,
      due_date TEXT NOT NULL,
      status TEXT NOT NULL DEFAULT 'pendente',
      paid_at TEXT,
      created_at TEXT NOT NULL,
      UNIQUE(patient_id, competence)
    );

    CREATE TABLE IF NOT EXISTS message_logs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      kind TEXT NOT NULL,
      patient_id INTEGER REFERENCES patients(id) ON DELETE SET NULL,
      appointment_id INTEGER,
      fee_id INTEGER,
      phone TEXT,
      body TEXT NOT NULL,
      status TEXT NOT NULL,
      error TEXT,
      provider_id TEXT,
      dedupe_key TEXT NOT NULL UNIQUE,
      created_at TEXT NOT NULL,
      updated_at TEXT NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_appointments_starts ON appointments(starts_at);
    CREATE INDEX IF NOT EXISTS idx_fees_due ON monthly_fees(due_date);
    CREATE INDEX IF NOT EXISTS idx_notes_patient ON evolution_notes(patient_id, recorded_at);
  `);
}

export function getDb(): Database.Database {
  if (globalForDb.rafaDb) return globalForDb.rafaDb;
  const file = databasePath();
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const db = new Database(file);
  migrate(db);
  globalForDb.rafaDb = db;
  return db;
}

export function resetDbConnection() {
  if (globalForDb.rafaDb) {
    globalForDb.rafaDb.close();
    globalForDb.rafaDb = undefined;
  }
}
