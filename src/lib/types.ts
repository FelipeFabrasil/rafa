export type PatientStatus = "ativo" | "inativo";

export type Patient = {
  id: number;
  name: string;
  phone: string;
  email: string | null;
  birth_date: string | null;
  anamnesis: string | null;
  status: PatientStatus;
  created_at: string;
};

export type EvolutionNote = {
  id: number;
  patient_id: number;
  recorded_at: string;
  professional: string;
  content: string;
  pain_level: number | null;
  created_at: string;
};

export type AppointmentKind = "individual" | "dupla" | "grupo";
export type AppointmentStatus = "agendado" | "realizado" | "cancelado" | "faltou";

export type Appointment = {
  id: number;
  patient_id: number;
  starts_at: string;
  duration_min: number;
  kind: AppointmentKind;
  status: AppointmentStatus;
  notes: string | null;
  created_at: string;
  updated_at: string;
};

export type AppointmentWithPatient = Appointment & {
  patient_name: string;
  patient_phone: string;
};

export type FeeStatus = "pendente" | "pago";

export type MonthlyFee = {
  id: number;
  patient_id: number;
  competence: string;
  amount_cents: number;
  due_date: string;
  status: FeeStatus;
  paid_at: string | null;
  created_at: string;
};

export type FeeWithPatient = MonthlyFee & {
  patient_name: string;
  patient_phone: string;
  patient_status: PatientStatus;
};

export type MessageKind =
  | "agendamento"
  | "reagendamento"
  | "lembrete_vencimento"
  | "cobranca_vencimento";

export type MessageStatus = "enviado" | "falhou";

export type MessageLog = {
  id: number;
  kind: MessageKind;
  patient_id: number | null;
  appointment_id: number | null;
  fee_id: number | null;
  phone: string | null;
  body: string;
  status: MessageStatus;
  error: string | null;
  provider_id: string | null;
  dedupe_key: string;
  created_at: string;
  updated_at: string;
};

export type MessageLogWithPatient = MessageLog & {
  patient_name: string | null;
};

export type FeeViewStatus = "pago" | "pendente" | "vence_em_breve" | "atrasado";
