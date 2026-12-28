const MONTHS = [
  "janeiro",
  "fevereiro",
  "março",
  "abril",
  "maio",
  "junho",
  "julho",
  "agosto",
  "setembro",
  "outubro",
  "novembro",
  "dezembro",
];

const WEEKDAYS = [
  "segunda-feira",
  "terça-feira",
  "quarta-feira",
  "quinta-feira",
  "sexta-feira",
  "sábado",
  "domingo",
];

export function greetingBR(): string {
  const hour = Number(
    new Intl.DateTimeFormat("en-US", {
      timeZone: "America/Sao_Paulo",
      hour: "numeric",
      hourCycle: "h23",
    }).format(new Date()),
  );
  if (hour < 12) return "Bom dia";
  if (hour < 18) return "Boa tarde";
  return "Boa noite";
}

export function todayISO(): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
}

export function addDaysISO(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

export function weekdayMondayIndex(isoDate: string): number {
  const [y, m, d] = isoDate.split("-").map(Number);
  const day = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  return day === 0 ? 6 : day - 1;
}

export function startOfWeekISO(isoDate: string): string {
  return addDaysISO(isoDate, -weekdayMondayIndex(isoDate));
}

export function weekDates(isoDate: string): string[] {
  const start = startOfWeekISO(isoDate);
  return Array.from({ length: 7 }, (_, i) => addDaysISO(start, i));
}

export function startOfMonthISO(isoDate: string): string {
  return `${isoDate.slice(0, 7)}-01`;
}

export function addMonthsISO(isoDate: string, months: number): string {
  const [year, month, day] = isoDate.split("-").map(Number);
  const shifted = new Date(Date.UTC(year, month - 1 + months, 1));
  const lastDay = new Date(Date.UTC(shifted.getUTCFullYear(), shifted.getUTCMonth() + 1, 0)).getUTCDate();
  const safeDay = Math.min(day, lastDay);
  return `${shifted.getUTCFullYear()}-${String(shifted.getUTCMonth() + 1).padStart(2, "0")}-${String(safeDay).padStart(2, "0")}`;
}

export function monthGridDates(isoDate: string): string[] {
  const gridStart = startOfWeekISO(startOfMonthISO(isoDate));
  return Array.from({ length: 42 }, (_, i) => addDaysISO(gridStart, i));
}

export function weekdayShortBR(isoDate: string): string {
  return ["seg", "ter", "qua", "qui", "sex", "sáb", "dom"][weekdayMondayIndex(isoDate)];
}

export function formatDateBR(isoDate: string): string {
  const [y, m, d] = isoDate.split("-");
  if (!y || !m || !d) return isoDate;
  return `${d}/${m}/${y}`;
}

export function weekdayLongBR(isoDate: string): string {
  return WEEKDAYS[weekdayMondayIndex(isoDate)];
}

export function competenceLabel(competence: string): string {
  const [y, m] = competence.split("-");
  return `${MONTHS[Number(m) - 1] ?? m} de ${y}`;
}

export function currentCompetence(): string {
  return todayISO().slice(0, 7);
}

export function formatMoney(cents: number): string {
  return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

export function formatPhoneBR(phone: string): string {
  const digits = phone.replace(/\D/g, "");
  const local = digits.startsWith("55") && digits.length >= 12 ? digits.slice(2) : digits;
  if (local.length === 11) return `(${local.slice(0, 2)}) ${local.slice(2, 7)}-${local.slice(7)}`;
  if (local.length === 10) return `(${local.slice(0, 2)}) ${local.slice(2, 6)}-${local.slice(6)}`;
  return phone;
}

export const feeLabels: Record<FeeStatus, string> = {
  pago: "Pago",
  pendente: "Em aberto",
  vence_em_breve: "Vence em breve",
  atrasado: "Atrasado",
};

type FeeStatus = "pago" | "pendente" | "vence_em_breve" | "atrasado";

export const appointmentStatusLabel: Record<string, string> = {
  agendado: "Agendado",
  realizado: "Realizado",
  cancelado: "Cancelado",
  faltou: "Faltou",
};

export const appointmentKindLabel: Record<string, string> = {
  individual: "Individual",
  dupla: "Dupla",
  grupo: "Grupo",
};

export const patientStatusLabel: Record<string, string> = {
  ativo: "Ativo",
  inativo: "Inativo",
};

export const personKindLabel: Record<string, string> = {
  paciente: "Paciente",
  aluno: "Aluno",
};

export function personKindText(kind: string | null | undefined) {
  return personKindLabel[kind ?? ""] ?? "Sem tipo";
}

export const pilatesEntradaOptions: { code: string; label: string }[] = [
  { code: "CADILAC", label: "CADILAC" },
  { code: "REFORMER", label: "REFORMER" },
  { code: "CHAIR", label: "CHAIR" },
  { code: "BARREL", label: "BARREL" },
  { code: "SOLO", label: "SOLO" },
  { code: "OUTROS_APARELHO", label: "OUTROS" },
  { code: "ALONG", label: "ALONG." },
  { code: "FORT", label: "FORT." },
  { code: "MMSS", label: "MMSS" },
  { code: "MMII", label: "MMII" },
  { code: "MOBILIZACAO", label: "MOBILIZAÇÃO" },
  { code: "CADEIA_ANT", label: "CADEIA ANT." },
  { code: "CADEIA_POST", label: "CADEIA POST." },
  { code: "GLUTEO", label: "GLÚTEO" },
  { code: "ABDOMEN", label: "ABDOMEN" },
  { code: "OUTROS_EXERCICIO", label: "OUTROS" },
];

export function pilatesEntradaLabel(code: string) {
  return pilatesEntradaOptions.find((item) => item.code === code)?.label ?? code;
}

export const messageKindLabel: Record<string, string> = {
  agendamento: "Agendamento",
  reagendamento: "Reagendamento",
  lembrete_vencimento: "Lembrete de vencimento",
  lembrete_horario: "Lembrete de horário",
  cobranca_vencimento: "Cobrança de mensalidade",
};

export function isTechnicalWhatsAppText(text: string) {
  return /EVOLUTION_[A-Z0-9_]+|Evolution(?:\s+API)?|instância|instancia|\b(?:open|close|connecting)\b/i.test(text);
}

export function humanWhatsAppDetail(detail: string | null | undefined, fallback: string) {
  if (!detail || isTechnicalWhatsAppText(detail)) {
    return fallback;
  }
  return detail;
}

export function humanWhatsAppError(error: string | null | undefined) {
  const text = String(error || "").trim();
  if (!text) {
    return "Não foi possível enviar esta mensagem.";
  }
  const lower = text.toLowerCase();
  if (lower.includes("paciente sem telefone") || lower.includes("aluno sem telefone") || lower.includes("cadastro sem telefone")) {
    return text;
  }
  if (
    lower.includes("não configurad") ||
    lower.includes("nao configurad") ||
    /EVOLUTION_[A-Z0-9_]+/.test(text) ||
    lower.includes("variáveis de ambiente") ||
    lower.includes("variaveis de ambiente")
  ) {
    return "O WhatsApp ainda não estava disponível quando esta mensagem foi tentada.";
  }
  if (isTechnicalWhatsAppText(text) || lower.includes("inacess") || lower.includes("falha de rede")) {
    return "Não foi possível enviar pelo WhatsApp.";
  }
  return text;
}

/** Lê valores em reais como a equipe digita. O servidor usa a mesma regra em MoneyInput. */
export function parseMoneyCents(text: string): number | null {
  const value = text.replace(/R\$|\s/gi, "");
  const match = value.match(/^(\d{1,6}|\d{1,3}\.\d{3})(?:,(\d{1,2}))?$/) ?? value.match(/^(\d{1,6})\.(\d{1,2})$/);
  if (!match) return null;
  return Number(match[1].replace(".", "")) * 100 + Number((match[2] ?? "").padEnd(2, "0"));
}
