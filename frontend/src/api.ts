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

export async function downloadFile(path: string, filename: string): Promise<void> {
  const response = await fetch(path, { credentials: "include" });
  if (!response.ok) {
    const text = await response.text();
    let message = "Não foi possível baixar o arquivo.";
    try {
      const data = text ? JSON.parse(text) : null;
      if (data?.erro) message = data.erro;
    } catch {
      // A resposta de erro do PDF pode não ser JSON.
    }
    throw new ApiError(response.status, message);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export type PersonKind = "paciente" | "aluno";

export type Patient = {
  id: number;
  name: string;
  phone: string;
  email: string | null;
  birthDate: string | null;
  anamnesis: string | null;
  status: "ativo" | "inativo";
  kind: PersonKind | null;
  notesCount?: number;
  pilatesEvolutionsCount?: number;
};

export type EvolutionNote = {
  id: number;
  patientId: number;
  recordedAt: string;
  professional: string;
  content: string;
  painLevel: number | null;
};

export type PilatesEvolution = {
  id: number;
  patientId: number;
  sessionDate: string;
  entrada: string[];
  saida: string | null;
  therapistSignature: string;
  createdAt: string;
};

export type Appointment = {
  id: number;
  patientId: number;
  patientName: string;
  patientKind?: PersonKind | null;
  startsAt: string;
  durationMin: number;
  kind: string;
  status: string;
  notes: string | null;
};

export type Fee = {
  id: number;
  patientName: string;
  patientKind?: PersonKind | null;
  competence: string;
  amountCents: number;
  dueDate: string;
  status: string;
  viewStatus: "pago" | "pendente" | "vence_em_breve" | "atrasado";
};

export type FeeDraftRow = {
  patientId: number;
  patientName: string;
  patientKind?: PersonKind | null;
  registeredAt: string;
  amountCents?: number;
  dueDay?: number;
  hasLaterFee: boolean;
};

export type FeeDraft = {
  competence: string;
  today: string;
  reminderDays: number;
  rows: FeeDraftRow[];
  alreadyCharged: string[];
};

export type MessageLog = {
  id: number;
  kind: string;
  patientName: string | null;
  patientKind?: PersonKind | null;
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
