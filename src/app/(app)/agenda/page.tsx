import Link from "next/link";
import { AppointmentCard, NewAppointmentForm } from "@/components/agenda-forms";
import { Card, Notice, PageHeader } from "@/components/ui";
import {
  addDaysISO,
  formatDateBR,
  startOfWeekISO,
  todayISO,
  weekDates,
  weekdayLongBR,
} from "@/lib/dates";
import { listAppointmentsBetween, listPatients } from "@/lib/queries";

export default async function AgendaPage({
  searchParams,
}: {
  searchParams: Promise<{ view?: string; data?: string; aviso?: string; erro?: string }>;
}) {
  const params = await searchParams;
  const view = params.view === "dia" ? "dia" : "semana";
  const date = params.data && /^\d{4}-\d{2}-\d{2}$/.test(params.data) ? params.data : todayISO();
  const patients = listPatients(false);

  const rangeStart = view === "dia" ? date : startOfWeekISO(date);
  const rangeEnd = view === "dia" ? addDaysISO(date, 1) : addDaysISO(rangeStart, 7);
  const appointments = listAppointmentsBetween(`${rangeStart}T00:00`, `${rangeEnd}T00:00`);
  const days = view === "dia" ? [date] : weekDates(date);

  const prev = view === "dia" ? addDaysISO(date, -1) : addDaysISO(date, -7);
  const next = view === "dia" ? addDaysISO(date, 1) : addDaysISO(date, 7);

  return (
    <div>
      <PageHeader
        title="Agenda"
        description="Agende, remarque ou cancele aulas e veja o dia ou a semana."
      />
      {params.aviso ? (
        <Notice tone={params.aviso.includes("não foi enviada") ? "aviso" : "ok"}>{params.aviso}</Notice>
      ) : null}
      {params.erro ? <Notice tone="erro">{params.erro}</Notice> : null}

      <div className="mb-4 flex flex-wrap items-center gap-2">
        <Link
          href={`/agenda?view=dia&data=${date}`}
          className={`rounded-xl px-3 py-1.5 text-sm ${view === "dia" ? "bg-sage text-white" : "border border-line bg-white"}`}
        >
          Dia
        </Link>
        <Link
          href={`/agenda?view=semana&data=${date}`}
          className={`rounded-xl px-3 py-1.5 text-sm ${view === "semana" ? "bg-sage text-white" : "border border-line bg-white"}`}
        >
          Semana
        </Link>
        <Link href={`/agenda?view=${view}&data=${prev}`} className="rounded-xl border border-line bg-white px-3 py-1.5 text-sm">
          Anterior
        </Link>
        <Link href={`/agenda?view=${view}&data=${todayISO()}`} className="rounded-xl border border-line bg-white px-3 py-1.5 text-sm">
          Hoje
        </Link>
        <Link href={`/agenda?view=${view}&data=${next}`} className="rounded-xl border border-line bg-white px-3 py-1.5 text-sm">
          Próximo
        </Link>
        <span className="text-sm text-muted">
          {view === "dia"
            ? `${weekdayLongBR(date)}, ${formatDateBR(date)}`
            : `Semana de ${formatDateBR(rangeStart)}`}
        </span>
      </div>

      <div className="grid gap-4 xl:grid-cols-[1fr_320px]">
        <div className={view === "semana" ? "grid gap-3 md:grid-cols-2 xl:grid-cols-3" : "space-y-3"}>
          {days.map((day) => {
            const items = appointments.filter((item) => item.starts_at.startsWith(day));
            return (
              <Card key={day}>
                <h2 className="mb-3 font-semibold">
                  {weekdayLongBR(day)} · {formatDateBR(day)}
                </h2>
                {items.length === 0 ? (
                  <p className="text-sm text-muted">Sem horários.</p>
                ) : (
                  <div className="space-y-2">
                    {items.map((item) => (
                      <AppointmentCard key={item.id} appointment={item} view={view} date={date} />
                    ))}
                  </div>
                )}
              </Card>
            );
          })}
        </div>

        <Card className="h-fit">
          <h2 className="mb-3 text-lg font-semibold">Novo horário</h2>
          <NewAppointmentForm patients={patients} date={date} view={view} />
        </Card>
      </div>
    </div>
  );
}
