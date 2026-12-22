import { FormEvent, useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api, Appointment, Patient } from "../api";
import {
  addDaysISO,
  addMonthsISO,
  appointmentKindLabel,
  appointmentStatusLabel,
  competenceLabel,
  formatDateBR,
  humanWhatsAppDetail,
  monthGridDates,
  personKindText,
  startOfWeekISO,
  todayISO,
  weekDates,
  weekdayLongBR,
  weekdayShortBR,
} from "../format";

function statusTone(status: string) {
  if (status === "realizado") return "ok";
  if (status === "cancelado" || status === "faltou") return "ruim";
  return "info";
}

export default function AgendaPage() {
  const [params, setParams] = useSearchParams();
  const requestedView = params.get("view");
  const view = requestedView === "dia" || requestedView === "mes" ? requestedView : "semana";
  const date = /^\d{4}-\d{2}-\d{2}$/.test(params.get("data") ?? "") ? params.get("data")! : todayISO();
  const [patients, setPatients] = useState<Patient[]>([]);
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [aviso, setAviso] = useState(params.get("aviso") ?? "");
  const [erro, setErro] = useState(params.get("erro") ?? "");

  const monthDays = useMemo(() => monthGridDates(date), [date]);
  const rangeStart =
    view === "dia" ? date : view === "mes" ? monthDays[0] : startOfWeekISO(date);
  const rangeEnd =
    view === "dia" ? addDaysISO(date, 1) : view === "mes" ? addDaysISO(monthDays[41], 1) : addDaysISO(rangeStart, 7);
  const days = useMemo(() => (view === "dia" ? [date] : weekDates(date)), [view, date]);
  const monthKey = date.slice(0, 7);

  async function load() {
    const [patientList, agenda] = await Promise.all([
      api<Patient[]>("/api/patients?includeInactive=false"),
      api<Appointment[]>(`/api/appointments?from=${rangeStart}T00:00&to=${rangeEnd}T00:00`),
    ]);
    setPatients(patientList);
    setAppointments(agenda);
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, [rangeStart, rangeEnd]);

  function go(nextView: string, nextDate: string) {
    setParams({ view: nextView, data: nextDate });
  }

  async function createAppointment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const result = await api<{ aviso: string }>("/api/appointments", {
        method: "POST",
        body: JSON.stringify({
          patientId: Number(form.get("patientId")),
          date: String(form.get("date")),
          time: String(form.get("time")),
          durationMin: Number(form.get("durationMin")),
          kind: String(form.get("kind")),
          notes: String(form.get("notes") ?? ""),
        }),
      });
      setAviso(result.aviso);
      setErro("");
      await load();
    } catch (error) {
      setAviso("");
      setErro(error instanceof Error ? error.message : "Não foi possível agendar.");
    }
  }

  async function reschedule(event: FormEvent<HTMLFormElement>, id: number) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const result = await api<{ aviso: string }>(`/api/appointments/${id}/reschedule`, {
        method: "POST",
        body: JSON.stringify({ date: String(form.get("date")), time: String(form.get("time")) }),
      });
      setAviso(result.aviso);
      setErro("");
      await load();
    } catch (error) {
      setAviso("");
      setErro(error instanceof Error ? error.message : "Não foi possível remarcar.");
    }
  }

  async function setStatus(id: number, status: string) {
    try {
      const result = await api<{ aviso: string }>(`/api/appointments/${id}/status`, {
        method: "POST",
        body: JSON.stringify({ status }),
      });
      setAviso(result.aviso);
      setErro("");
      await load();
    } catch (error) {
      setAviso("");
      setErro(error instanceof Error ? error.message : "Não foi possível atualizar.");
    }
  }

  const prev = view === "dia" ? addDaysISO(date, -1) : view === "mes" ? addMonthsISO(date, -1) : addDaysISO(date, -7);
  const next = view === "dia" ? addDaysISO(date, 1) : view === "mes" ? addMonthsISO(date, 1) : addDaysISO(date, 7);
  const periodLabel =
    view === "dia"
      ? `${weekdayLongBR(date)}, ${formatDateBR(date)}`
      : view === "mes"
        ? competenceLabel(monthKey)
        : `Semana de ${formatDateBR(rangeStart)}`;

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Horários</p>
          <h1>Agenda</h1>
          <p className="lead muted">
            Uma agenda para fisioterapia e Pilates. Paciente ocupa o horário sozinho; alunos podem compartilhar a mesma aula.
          </p>
        </div>
      </div>
      {aviso ? (
        <p className={`notice ${aviso.includes("não foi enviada") ? "aviso" : "ok"}`}>
          {humanWhatsAppDetail(
            aviso,
            aviso.includes("remarcado")
              ? "Horário remarcado, mas a mensagem não foi enviada."
              : "Horário agendado, mas a mensagem não foi enviada.",
          )}
        </p>
      ) : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <div className="toolbar">
        <button className={`chip ${view === "dia" ? "active" : ""}`} type="button" onClick={() => go("dia", date)}>
          Dia
        </button>
        <button className={`chip ${view === "semana" ? "active" : ""}`} type="button" onClick={() => go("semana", date)}>
          Semana
        </button>
        <button className={`chip ${view === "mes" ? "active" : ""}`} type="button" onClick={() => go("mes", date)}>
          Mês
        </button>
        <button className="chip" type="button" onClick={() => go(view, prev)}>
          Anterior
        </button>
        <button className="chip" type="button" onClick={() => go(view, todayISO())}>
          Hoje
        </button>
        <button className="chip" type="button" onClick={() => go(view, next)}>
          Próximo
        </button>
        <span className="muted">{periodLabel}</span>
      </div>

      <div className={`agenda-layout${view === "mes" ? " month-view" : ""}`}>
        {view === "mes" ? (
          <section className="card month-card">
            <div className="month-weekdays">
              {monthDays.slice(0, 7).map((day) => (
                <span key={day}>{weekdayShortBR(day)}</span>
              ))}
            </div>
            <div className="month-grid">
              {monthDays.map((day) => {
                const items = appointments.filter((item) => item.startsAt.startsWith(day));
                const outside = day.slice(0, 7) !== monthKey;
                return (
                  <button
                    key={day}
                    type="button"
                    className={`month-day${outside ? " outside" : ""}${day === todayISO() ? " today" : ""}${day === date ? " selected" : ""}`}
                    onClick={() => go("dia", day)}
                  >
                    <span className="month-day-number">{Number(day.slice(8, 10))}</span>
                    <span className="month-day-items">
                      {items.slice(0, 3).map((item) => (
                        <span key={item.id} className={`month-appt${item.status === "cancelado" ? " cancelled" : ""}`}>
                          {item.startsAt.slice(11, 16)} {item.patientName}
                        </span>
                      ))}
                      {items.length > 3 ? <span className="month-more">+{items.length - 3}</span> : null}
                    </span>
                  </button>
                );
              })}
            </div>
          </section>
        ) : (
        <div className={view === "semana" ? "week-grid" : "stack"}>
          {days.map((day) => {
            const items = appointments.filter((item) => item.startsAt.startsWith(day));
            return (
              <section className="card" key={day}>
                <h2>
                  {weekdayLongBR(day)} · {formatDateBR(day)}
                </h2>
                {items.length === 0 ? (
                  <p className="muted">Sem horários.</p>
                ) : (
                  <div className="stack">
                    {items.map((item) => (
                      <article className="appt" key={item.id}>
                        <div className="section-head">
                          <p className="appt-title">
                            <span className="time-pill">{item.startsAt.slice(11, 16)}</span>
                            {item.patientName}
                          </p>
                          <span className={`badge ${item.patientKind === "paciente" ? "alerta" : "info"}`}>
                            {personKindText(item.patientKind)}
                          </span>
                          <span className={`badge ${statusTone(item.status)}`}>
                            {appointmentStatusLabel[item.status] ?? item.status}
                          </span>
                        </div>
                        <p className="muted" style={{ margin: "8px 0 0" }}>
                          {appointmentKindLabel[item.kind] ?? item.kind} · {item.durationMin} min
                        </p>
                        {item.notes ? <p className="muted">{item.notes}</p> : null}
                        {item.status !== "cancelado" ? (
                          <div className="stack" style={{ marginTop: 12 }}>
                            <div className="row">
                              {item.status === "agendado" ? (
                                <button className="btn-ghost" type="button" onClick={() => setStatus(item.id, "realizado")}>
                                  Realizado
                                </button>
                              ) : null}
                              <button className="btn-ghost" type="button" onClick={() => setStatus(item.id, "cancelado")}>
                                Cancelar
                              </button>
                            </div>
                            <details className="reschedule">
                              <summary>Remarcar horário</summary>
                              <form className="row" onSubmit={(event) => reschedule(event, item.id)}>
                                <label className="field">
                                  <span>Nova data</span>
                                  <input type="date" name="date" defaultValue={item.startsAt.slice(0, 10)} />
                                </label>
                                <label className="field">
                                  <span>Horário</span>
                                  <input type="time" name="time" defaultValue={item.startsAt.slice(11, 16)} />
                                </label>
                                <button className="btn-ghost" type="submit">
                                  Remarcar
                                </button>
                              </form>
                            </details>
                          </div>
                        ) : null}
                      </article>
                    ))}
                  </div>
                )}
              </section>
            );
          })}
        </div>
        )}

        <section className="card">
          <h2>Novo horário</h2>
          <form className="stack" onSubmit={createAppointment}>
            <label className="field">
              <span>Paciente ou aluno</span>
              <select name="patientId" required defaultValue="">
                <option value="" disabled>
                  Selecione
                </option>
                {patients.map((patient) => (
                  <option key={patient.id} value={patient.id}>
                    {patient.name} · {personKindText(patient.kind)}
                  </option>
                ))}
              </select>
            </label>
            <div className="grid-2">
              <label className="field">
                <span>Data</span>
                <input type="date" name="date" defaultValue={date} required />
              </label>
              <label className="field">
                <span>Horário</span>
                <input type="time" name="time" defaultValue="08:00" required />
              </label>
            </div>
            <div className="grid-2">
              <label className="field">
                <span>Duração (min)</span>
                <input type="number" name="durationMin" defaultValue={50} min={20} />
              </label>
              <label className="field">
                <span>Tipo</span>
                <select name="kind" defaultValue="individual">
                  <option value="individual">Individual</option>
                  <option value="dupla">Dupla</option>
                  <option value="grupo">Grupo</option>
                </select>
              </label>
            </div>
            <label className="field">
              <span>Observação</span>
              <input name="notes" />
            </label>
            <button className="btn" type="submit">
              Agendar
            </button>
          </form>
          <p className="muted" style={{ marginTop: 12 }}>
            <Link to="/pacientes">Cadastrar paciente ou aluno</Link>
          </p>
        </section>
      </div>
    </div>
  );
}
