import { FormEvent, useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api, Appointment, Patient } from "../api";
import {
  addDaysISO,
  formatDateBR,
  startOfWeekISO,
  todayISO,
  weekDates,
  weekdayLongBR,
} from "../format";

export default function AgendaPage() {
  const [params, setParams] = useSearchParams();
  const view = params.get("view") === "dia" ? "dia" : "semana";
  const date = /^\d{4}-\d{2}-\d{2}$/.test(params.get("data") ?? "") ? params.get("data")! : todayISO();
  const [patients, setPatients] = useState<Patient[]>([]);
  const [appointments, setAppointments] = useState<Appointment[]>([]);
  const [aviso, setAviso] = useState(params.get("aviso") ?? "");
  const [erro, setErro] = useState(params.get("erro") ?? "");

  const rangeStart = view === "dia" ? date : startOfWeekISO(date);
  const rangeEnd = view === "dia" ? addDaysISO(date, 1) : addDaysISO(rangeStart, 7);
  const days = useMemo(() => (view === "dia" ? [date] : weekDates(date)), [view, date]);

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
      setErro(error instanceof Error ? error.message : "Não foi possível atualizar.");
    }
  }

  const prev = view === "dia" ? addDaysISO(date, -1) : addDaysISO(date, -7);
  const next = view === "dia" ? addDaysISO(date, 1) : addDaysISO(date, 7);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Agenda</h1>
          <p className="muted">Agende, remarque ou cancele aulas e veja o dia ou a semana.</p>
        </div>
      </div>
      {aviso ? <p className={`notice ${aviso.includes("não foi enviada") ? "aviso" : "ok"}`}>{aviso}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <div className="row" style={{ marginBottom: 16 }}>
        <button className={`chip ${view === "dia" ? "active" : ""}`} onClick={() => go("dia", date)}>
          Dia
        </button>
        <button className={`chip ${view === "semana" ? "active" : ""}`} onClick={() => go("semana", date)}>
          Semana
        </button>
        <button className="chip" onClick={() => go(view, prev)}>
          Anterior
        </button>
        <button className="chip" onClick={() => go(view, todayISO())}>
          Hoje
        </button>
        <button className="chip" onClick={() => go(view, next)}>
          Próximo
        </button>
        <span className="muted">
          {view === "dia" ? `${weekdayLongBR(date)}, ${formatDateBR(date)}` : `Semana de ${formatDateBR(rangeStart)}`}
        </span>
      </div>

      <div className="agenda-layout">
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
                        <p style={{ margin: 0, fontWeight: 600 }}>
                          {item.startsAt.slice(11, 16)} · {item.patientName}
                        </p>
                        <p className="muted" style={{ margin: "4px 0" }}>
                          {item.kind} · {item.durationMin} min · {item.status}
                        </p>
                        {item.notes ? <p className="muted">{item.notes}</p> : null}
                        {item.status !== "cancelado" ? (
                          <div className="stack" style={{ marginTop: 12 }}>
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

        <section className="card">
          <h2>Novo horário</h2>
          <form className="stack" onSubmit={createAppointment}>
            <label className="field">
              <span>Paciente</span>
              <select name="patientId" required defaultValue="">
                <option value="" disabled>
                  Selecione
                </option>
                {patients.map((patient) => (
                  <option key={patient.id} value={patient.id}>
                    {patient.name}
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
            <Link to="/pacientes">Cadastrar paciente</Link>
          </p>
        </section>
      </div>
    </div>
  );
}
