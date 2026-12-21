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

export const messageKindLabel: Record<string, string> = {
  agendamento: "Agendamento",
  reagendamento: "Reagendamento",
  lembrete_vencimento: "Lembrete de vencimento",
  cobranca_vencimento: "Cobrança de mensalidade",
};
