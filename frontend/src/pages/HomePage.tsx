import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, Dashboard } from "../api";
import { appointmentStatusLabel, formatDateBR, formatMoney, greetingBR, personKindText, weekdayLongBR } from "../format";

function firstName(nome: string) {
  const clean = nome.trim();
  return clean.split(/\s+/)[0] || clean;
}

function greetingName(nome: string) {
  const clean = nome.trim();
  if (typeof window !== "undefined" && window.matchMedia("(max-width: 640px)").matches && clean.length > 18) {
    return firstName(clean);
  }
  return clean;
}

function statusTone(status: string) {
  if (status === "realizado") return "ok";
  if (status === "cancelado" || status === "faltou") return "ruim";
  return "info";
}

function failedCopy(count: number, staleOnly: boolean, whatsappConnected: boolean) {
  if (staleOnly) {
    if (count === 1) {
      return "Uma mensagem antiga não foi enviada antes do WhatsApp ficar pronto. Ela continua no histórico e pode ser tentada de novo em Mensagens.";
    }
    return `${count} mensagens antigas não foram enviadas antes do WhatsApp ficar pronto. Elas continuam no histórico e podem ser tentadas de novo em Mensagens.`;
  }
  if (!whatsappConnected) {
    if (count === 1) {
      return "Uma mensagem ainda não foi enviada. Conecte o WhatsApp e tente de novo em Mensagens. O atendimento não foi bloqueado.";
    }
    return `${count} mensagens ainda não foram enviadas. Conecte o WhatsApp e tente de novo em Mensagens. O atendimento não foi bloqueado.`;
  }
  if (count === 1) {
    return "Uma mensagem não foi enviada. Você pode tentar de novo em Mensagens. O atendimento não foi bloqueado.";
  }
  return `${count} mensagens não foram enviadas. Você pode tentar de novo em Mensagens. O atendimento não foi bloqueado.`;
}

export default function HomePage({ nome }: { nome: string }) {
  const [data, setData] = useState<Dashboard | null>(null);
  const [erro, setErro] = useState("");
  const [nomeSaudacao, setNomeSaudacao] = useState(() => greetingName(nome));

  useEffect(() => {
    const media = window.matchMedia("(max-width: 640px)");
    const atualizar = () => setNomeSaudacao(greetingName(nome));
    atualizar();
    media.addEventListener("change", atualizar);
    return () => media.removeEventListener("change", atualizar);
  }, [nome]);

  useEffect(() => {
    api<Dashboard>("/api/dashboard")
      .then(setData)
      .catch((error: Error) =>
        setErro(
          /EVOLUTION_[A-Z0-9_]+|Evolution/i.test(error.message)
            ? "Não foi possível carregar o resumo."
            : error.message,
        ),
      );
  }, []);

  if (erro) return <p className="notice erro">{erro}</p>;
  if (!data) return <p className="muted">Carregando resumo…</p>;

  const pendingFees = [...data.overdueFees, ...data.soonFees].slice(0, 6);
  const currentFailed = data.currentFailedMessages ?? data.failedMessages;
  const staleFailed = data.staleFailedMessages ?? 0;
  const showCurrentFailures = currentFailed > 0;
  const showStaleFailures = !showCurrentFailures && staleFailed > 0;

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Studio Movimente</p>
          <h1>
            {greetingBR()}, {nomeSaudacao}
          </h1>
          <p className="lead muted">
            {weekdayLongBR(data.today)}, {formatDateBR(data.today)}. Agenda, mensalidades e avisos de
            WhatsApp reunidos para o atendimento de hoje.
          </p>
        </div>
      </div>

      {!data.evolution.configured ? (
        <section className="card" style={{ marginBottom: 16 }}>
          <p style={{ margin: 0, fontWeight: 700 }}>WhatsApp ainda não está pronto</p>
          <p className="muted">
            Agenda, prontuário e financeiro seguem funcionando. As mensagens automáticas ficam registradas
            como falha até o WhatsApp estar disponível para envio.
          </p>
        </section>
      ) : null}

      <div className="stats">
        <section className="card stat">
          <p className="muted">Cadastros ativos</p>
          <strong>{data.activePatients}</strong>
        </section>
        <section className="card stat">
          <p className="muted">Horários hoje</p>
          <strong>{data.todayAppointments.length}</strong>
        </section>
        <section className="card stat">
          <p className="muted">Em aberto</p>
          <strong>{formatMoney(data.openAmountCents)}</strong>
        </section>
        <section className={`card stat ${data.overdueFees.length > 0 ? "alert" : ""}`}>
          <p className="muted">Mensalidades atrasadas</p>
          <strong>{data.overdueFees.length}</strong>
        </section>
      </div>

      <div className="grid-2" style={{ marginTop: 16 }}>
        <section className="card">
          <div className="section-head">
            <h2>Agenda de hoje</h2>
            <Link to={`/agenda?view=dia&data=${data.today}`}>Ver agenda</Link>
          </div>
          {data.todayAppointments.length === 0 ? (
            <p className="muted">Nenhum horário para hoje.</p>
          ) : (
            <ul>
              {data.todayAppointments.map((item) => (
                <li key={item.id} className="agenda-item">
                  <span>
                    <span className="time-pill">{item.startsAt.slice(11, 16)}</span>
                    {item.patientName}
                    <span className="muted"> · {personKindText(item.patientKind)}</span>
                  </span>
                  <span className={`badge ${statusTone(item.status)}`}>
                    {appointmentStatusLabel[item.status] ?? item.status}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card">
          <div className="section-head">
            <h2>Mensalidades</h2>
            <Link to="/financeiro">Abrir financeiro</Link>
          </div>
          <p className="muted">
            {data.soonFees.length} vencem em breve · {data.overdueFees.length} atrasada(s)
          </p>
          {pendingFees.length === 0 ? (
            <p className="muted">Nenhuma mensalidade próxima do vencimento.</p>
          ) : (
            <ul>
              {pendingFees.map((fee) => (
                <li key={fee.id} className="fee-line">
                  <span>{fee.patientName}</span>
                  <span className="muted">
                    {formatDateBR(fee.dueDate)} · {formatMoney(fee.amountCents)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>

      {showCurrentFailures || showStaleFailures ? (
        <section className="card" style={{ marginTop: 16 }}>
          <div className="section-head">
            <h2>{showStaleFailures ? "Mensagens antigas" : "Mensagens não enviadas"}</h2>
            <Link to="/mensagens">{showStaleFailures ? "Abrir Mensagens" : "Ver histórico"}</Link>
          </div>
          <p className="muted">
            {failedCopy(
              showStaleFailures ? staleFailed : currentFailed,
              showStaleFailures,
              Boolean(data.whatsappConnected),
            )}
          </p>
        </section>
      ) : null}
    </div>
  );
}
