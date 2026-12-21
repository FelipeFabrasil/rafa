const TZ = "America/Sao_Paulo";

export function todayISO(now = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now);
}

export function addDaysISO(isoDate: string, days: number): string {
  const [y, m, d] = isoDate.split("-").map(Number);
  const utc = new Date(Date.UTC(y, m - 1, d + days));
  return utc.toISOString().slice(0, 10);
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

export function formatDateTimeBR(localDateTime: string): string {
  const [date, time] = localDateTime.split("T");
  const hm = (time ?? "").slice(0, 5);
  return `${formatDateBR(date)} às ${hm}`;
}

export function competenceLabel(competence: string): string {
  const [y, m] = competence.split("-");
  const months = [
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
  const idx = Number(m) - 1;
  return `${months[idx] ?? m} de ${y}`;
}

export function currentCompetence(now = new Date()): string {
  return todayISO(now).slice(0, 7);
}

export function formatMoney(cents: number): string {
  return (cents / 100).toLocaleString("pt-BR", {
    style: "currency",
    currency: "BRL",
  });
}

export function weekdayLongBR(isoDate: string): string {
  const names = [
    "segunda-feira",
    "terça-feira",
    "quarta-feira",
    "quinta-feira",
    "sexta-feira",
    "sábado",
    "domingo",
  ];
  return names[weekdayMondayIndex(isoDate)];
}

export function nowLocalDateTime(): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date());
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? "";
  return `${get("year")}-${get("month")}-${get("day")}T${get("hour")}:${get("minute")}`;
}
