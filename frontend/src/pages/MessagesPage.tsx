import { useEffect, useState } from "react";
import { api, EvolutionStatus, MessageLog } from "../api";
import { messageKindLabel } from "../format";

export default function MessagesPage() {
  const [status, setStatus] = useState<EvolutionStatus | null>(null);
  const [messages, setMessages] = useState<MessageLog[]>([]);
  const [aviso, setAviso] = useState("");
  const [erro, setErro] = useState("");

  async function load() {
    const [evolution, history] = await Promise.all([
      api<EvolutionStatus>("/api/evolution/status"),
      api<MessageLog[]>("/api/messages"),
    ]);
    setStatus(evolution);
    setMessages(history);
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, []);

  async function runReminders() {
    try {
      const summary = await api<{ sent: number; failed: number; skipped: number }>("/api/messages/reminders", {
        method: "POST",
      });
      setAviso(
        `Lembretes processados: ${summary.sent} enviado(s), ${summary.failed} falha(s), ${summary.skipped} já enviado(s).`,
      );
      setErro("");
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível processar.");
    }
  }

  async function retry(id: number) {
    try {
      const result = await api<{ aviso: string }>(`/api/messages/${id}/retry`, { method: "POST" });
      setAviso(result.aviso);
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível reenviar.");
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">WhatsApp</p>
          <h1>Mensagens</h1>
          <p className="lead muted">Confirmações de horário e lembretes de mensalidade enviados pela Evolution API.</p>
        </div>
      </div>
      {aviso ? <p className="notice aviso">{aviso}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <div className="messages-layout">
        <section className="card">
          <h2>Evolution API</h2>
          {status?.configured ? (
            <>
              <span className="badge ok">Envio disponível</span>
              <p className="muted">
                Configurada para a instância <strong>{status.instance}</strong>.
              </p>
            </>
          ) : (
            <div>
              <span className="badge ruim">Envio indisponível</span>
              <p className="muted">
                Faltam as variáveis {(status?.missing ?? []).join(", ")}. O restante do sistema continua
                funcionando e cada tentativa fica registrada abaixo.
              </p>
            </div>
          )}
          <div className="status-list">
            <div>EVOLUTION_BASE_URL: {status?.baseUrlDefined ? "definida" : "ausente"}</div>
            <div>EVOLUTION_API_KEY: {status?.apiKeyDefined ? "definida" : "ausente"}</div>
            <div>EVOLUTION_INSTANCE: {status?.instanceDefined ? "definida" : "ausente"}</div>
          </div>
          <button className="btn" type="button" style={{ marginTop: 16 }} onClick={runReminders}>
            Processar lembretes de mensalidade
          </button>
          <p className="muted">O sistema também processa esses lembretes sozinho ao iniciar e a cada 15 minutos.</p>
        </section>

        <section className="card">
          <div className="section-head">
            <h2>Histórico</h2>
            <span className="muted">{messages.length} mensagem(ns)</span>
          </div>
          {messages.length === 0 ? (
            <p className="muted">Nenhuma mensagem registrada ainda.</p>
          ) : (
            <ul className="stack">
              {messages.map((message) => (
                <li key={message.id} className="message-item">
                  <div className="row">
                    <span className={`badge ${message.status === "enviado" ? "ok" : "ruim"}`}>
                      {message.status === "enviado" ? "Enviado" : "Falhou"}
                    </span>
                    <strong>{messageKindLabel[message.kind] ?? message.kind}</strong>
                    <span className="muted">{message.patientName ?? "Paciente"}</span>
                  </div>
                  <p>{message.body}</p>
                  {message.error ? <p className="message-error">{message.error}</p> : null}
                  {message.status === "falhou" ? (
                    <button className="btn-ghost" type="button" onClick={() => retry(message.id)}>
                      Tentar de novo
                    </button>
                  ) : null}
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </div>
  );
}
