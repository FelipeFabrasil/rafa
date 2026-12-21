import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, Dashboard } from "../api";
import { formatDateBR, formatMoney } from "../format";

export default function HomePage() {
  const [data, setData] = useState<Dashboard | null>(null);
  const [erro, setErro] = useState("");

  useEffect(() => {
    api<Dashboard>("/api/dashboard")
      .then(setData)
      .catch((error: Error) => setErro(error.message));
  }, []);

  if (erro) return <p className="notice erro">{erro}</p>;
  if (!data) return <p className="muted">Carregando resumo…</p>;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Início</h1>
          <p className="muted">Resumo do dia: agenda, mensalidades em aberto e avisos de WhatsApp.</p>
        </div>
      </div>

      {!data.evolution.configured ? (
        <section className="card" style={{ marginBottom: 16, borderColor: "rgba(176,137,72,.4)" }}>
          <p style={{ margin: 0, fontWeight: 600 }}>Evolution API ainda não configurada</p>
          <p className="muted">
            Agenda, prontuário e financeiro seguem funcionando. As mensagens automáticas ficam registradas
            como falha até você definir {data.evolution.missing.join(", ")}.
          </p>
        </section>
      ) : null}

      <div className="stats">
        <section className="card stat">
          <p className="muted">Pacientes ativos</p>
          <strong>{data.activePatients}</strong>
        </section>
        <section className="card stat">
          <p className="muted">Aulas hoje</p>
          <strong>{data.todayAppointments.length}</strong>
        </section>
        <section className="card stat">
          <p className="muted">Em aberto</p>
          <strong>{formatMoney(data.openAmountCents)}</strong>
        </section>
        <section className="card stat">
          <p className="muted">Mensalidades atrasadas</p>
          <strong>{data.overdueFees.length}</strong>
        </section>
      </div>

      <div className="grid-2" style={{ marginTop: 16 }}>
        <section className="card">
          <div className="row" style={{ justifyContent: "space-between" }}>
            <h2>Agenda de hoje</h2>
            <Link to={`/agenda?view=dia&data=${data.today}`}>Ver agenda</Link>
          </div>
          {data.todayAppointments.length === 0 ? (
            <p className="muted">Nenhum horário para hoje.</p>
          ) : (
            <ul>
              {data.todayAppointments.map((item) => (
                <li key={item.id} className="row" style={{ justifyContent: "space-between" }}>
                  <span>
                    <strong>{item.startsAt.slice(11, 16)}</strong> · {item.patientName}
                  </span>
                  <span className={`badge ${item.status === "realizado" ? "ok" : "info"}`}>{item.status}</span>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card">
          <div className="row" style={{ justifyContent: "space-between" }}>
            <h2>Mensalidades</h2>
            <Link to="/financeiro">Abrir financeiro</Link>
          </div>
          <p className="muted">
            {data.soonFees.length} vencem em breve · {data.overdueFees.length} atrasada(s)
          </p>
          <ul>
            {[...data.overdueFees, ...data.soonFees].slice(0, 6).map((fee) => (
              <li key={fee.id} className="row" style={{ justifyContent: "space-between" }}>
                <span>{fee.patientName}</span>
                <span className="muted">
                  {formatDateBR(fee.dueDate)} · {formatMoney(fee.amountCents)}
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>

      {data.failedMessages > 0 ? (
        <section className="card" style={{ marginTop: 16 }}>
          <div className="row" style={{ justifyContent: "space-between" }}>
            <h2>Mensagens com falha</h2>
            <Link to="/mensagens">Ver histórico</Link>
          </div>
          <p className="muted">
            {data.failedMessages} envio(s) recente(s) não concluído(s). O atendimento não foi bloqueado.
          </p>
        </section>
      ) : null}
    </div>
  );
}
