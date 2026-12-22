export class ApiError extends Error {
  status: number;

  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(path, {
    credentials: "include",
    headers: {
      "Content-Type": "application/json",
      ...(options.headers ?? {}),
    },
    ...options,
  });

  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) {
    throw new ApiError(response.status, data?.erro ?? "Não foi possível concluir a ação.");
  }
  return data as T;
}

export type Patient = {
  id: number;
  name: string;
  phone: string;
  email: string | null;
  birthDate: string | null;
  anamnesis: string | null;
  status: "ativo" | "inativo";
  notesCount?: number;
};

export type EvolutionNote = {
  id: number;
  patientId: number;
  recordedAt: string;
  professional: string;
  content: string;
  painLevel: number | null;
};

export type Appointment = {
  id: number;
  patientId: number;
  patientName: string;
  startsAt: string;
  durationMin: number;
  kind: string;
  status: string;
  notes: string | null;
};

export type Fee = {
  id: number;
  patientName: string;
  competence: string;
  amountCents: number;
  dueDate: string;
  status: string;
  viewStatus: "pago" | "pendente" | "vence_em_breve" | "atrasado";
};

export type MessageLog = {
  id: number;
  kind: string;
  patientName: string | null;
  body: string;
  status: string;
  error: string | null;
};

export type EvolutionStatus = {
  configured: boolean;
  missing: string[];
  baseUrlDefined: boolean;
  apiKeyDefined: boolean;
  instance: string | null;
  instanceDefined: boolean;
};

export type WhatsAppStatus = {
  configured: boolean;
  reachable: boolean;
  connected: boolean;
  status: string;
  state: string | null;
  instance: string | null;
  detail: string | null;
  phone: string | null;
};

export type WhatsAppQr = {
  configured: boolean;
  connected: boolean;
  status: string;
  state: string | null;
  instance: string | null;
  qrBase64: string | null;
  pairingCode: string | null;
  detail: string | null;
};

export type Dashboard = {
  today: string;
  activePatients: number;
  todayAppointments: Appointment[];
  openAmountCents: number;
  overdueFees: Fee[];
  soonFees: Fee[];
  failedMessages: number;
  currentFailedMessages?: number;
  staleFailedMessages?: number;
  whatsappConnected?: boolean;
  evolution: EvolutionStatus;
};
