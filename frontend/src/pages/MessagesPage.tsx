import { FormEvent, useCallback, useEffect, useRef, useState } from "react";
import { api, EvolutionStatus, MessageLog, WhatsAppQr, WhatsAppStatus } from "../api";
import { messageKindLabel } from "../format";

const STATUS_POLL_MS = 4000;
const CODE_TTL_MS = 60_000;

function formatPairingCode(code: string | null) {
  const raw = String(code || "")
    .replace(/\s+/g, "")
    .toUpperCase();
  if (raw.length === 8) {
    return `${raw.slice(0, 4)}-${raw.slice(4)}`;
  }
  return raw;
}

function formatCountdown(msLeft: number) {
  const totalSec = Math.max(0, Math.ceil(msLeft / 1000));
  const minutes = Math.floor(totalSec / 60);
  const seconds = totalSec % 60;
  return `${minutes}:${String(seconds).padStart(2, "0")}`;
}

function hidesEnvVarNames(text: string) {
  return /EVOLUTION_[A-Z0-9_]+/.test(text);
}

function humanWhatsAppDetail(detail: string | null | undefined, fallback: string) {
  if (!detail || hidesEnvVarNames(detail)) {
    return fallback;
  }
  return detail;
}

function formatConnectedPhone(phone: string | null) {
  const digits = String(phone || "").replace(/\D/g, "");
  if (!digits) return null;
  let rest = digits;
  let country = "";
  if (rest.startsWith("55") && rest.length >= 12) {
    country = "+55 ";
    rest = rest.slice(2);
  }
  if (rest.length === 11) {
    return `${country}(${rest.slice(0, 2)}) ${rest.slice(2, 7)}-${rest.slice(7)}`;
  }
  if (rest.length === 10) {
    return `${country}(${rest.slice(0, 2)}) ${rest.slice(2, 6)}-${rest.slice(6)}`;
  }
  return country ? `${country}${rest}` : rest;
}

export default function MessagesPage() {
  const [status, setStatus] = useState<EvolutionStatus | null>(null);
  const [whatsapp, setWhatsapp] = useState<WhatsAppStatus | null>(null);
  const [qr, setQr] = useState<WhatsAppQr | null>(null);
  const [pairing, setPairing] = useState<WhatsAppQr | null>(null);
  const [phone, setPhone] = useState("");
  const [codeIssuedAt, setCodeIssuedAt] = useState<number | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [messages, setMessages] = useState<MessageLog[]>([]);
  const [aviso, setAviso] = useState("");
  const [erro, setErro] = useState("");
  const [busy, setBusy] = useState(false);
  const pollRef = useRef<number | null>(null);
  const qrRequestedRef = useRef(false);

  const loadHistory = useCallback(async () => {
    const [evolution, history, connection] = await Promise.all([
      api<EvolutionStatus>("/api/evolution/status"),
      api<MessageLog[]>("/api/messages"),
      api<WhatsAppStatus>("/api/whatsapp/status"),
    ]);
    setStatus(evolution);
    setMessages(history);
    setWhatsapp(connection);
    if (connection.connected) {
      setQr(null);
      setPairing(null);
      setCodeIssuedAt(null);
      qrRequestedRef.current = false;
    }
    return connection;
  }, []);

  useEffect(() => {
    loadHistory().catch((error: Error) =>
      setErro(humanWhatsAppDetail(error.message, "Não foi possível carregar as mensagens.")),
    );
  }, [loadHistory]);

  useEffect(() => {
    if (!whatsapp?.configured || whatsapp.connected || qrRequestedRef.current) {
      return undefined;
    }
    qrRequestedRef.current = true;
    let cancelled = false;
    api<WhatsAppQr>("/api/whatsapp/qr")
      .then((payload) => {
        if (cancelled) return;
        setQr(payload);
        if (payload.connected) {
          setWhatsapp((current) =>
            current
              ? { ...current, connected: true, status: "conectado", state: payload.state, detail: payload.detail }
              : current,
          );
        }
      })
      .catch((error: Error) => {
        if (!cancelled) setErro(error.message);
      });
    return () => {
      cancelled = true;
    };
  }, [whatsapp?.configured, whatsapp?.connected]);

  useEffect(() => {
    if (pollRef.current) {
      window.clearInterval(pollRef.current);
      pollRef.current = null;
    }
    if (!whatsapp?.configured || whatsapp.connected) {
      return undefined;
    }
    pollRef.current = window.setInterval(() => {
      api<WhatsAppStatus>("/api/whatsapp/status")
        .then((next) => {
          setWhatsapp(next);
          if (next.connected) {
            setQr(null);
            setPairing(null);
            setCodeIssuedAt(null);
            setAviso("WhatsApp conectado.");
          }
        })
        .catch(() => {
          // A Evolution pode oscilar durante o pareamento; o próximo ciclo tenta de novo.
        });
    }, STATUS_POLL_MS);
    return () => {
      if (pollRef.current) window.clearInterval(pollRef.current);
    };
  }, [whatsapp?.configured, whatsapp?.connected]);

  useEffect(() => {
    if (!pairing?.pairingCode || !codeIssuedAt) return undefined;
    setNowMs(Date.now());
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [pairing?.pairingCode, codeIssuedAt]);

  const codeMsLeft = pairing?.pairingCode && codeIssuedAt ? CODE_TTL_MS - (nowMs - codeIssuedAt) : 0;
  const codeExpired = Boolean(pairing?.pairingCode && codeIssuedAt && codeMsLeft <= 0);
  const connectedPhone = formatConnectedPhone(whatsapp?.phone ?? null);

  async function runReminders() {
    try {
      const summary = await api<{ sent: number; failed: number; skipped: number }>("/api/messages/reminders", {
        method: "POST",
      });
      setAviso(
        `Lembretes processados: ${summary.sent} enviado(s), ${summary.failed} falha(s), ${summary.skipped} já enviado(s).`,
      );
      setErro("");
      await loadHistory();
    } catch (error) {
      setErro(
        error instanceof Error
          ? humanWhatsAppDetail(error.message, "Não foi possível processar.")
          : "Não foi possível processar.",
      );
    }
  }

  async function retry(id: number) {
    try {
      const result = await api<{ aviso: string }>(`/api/messages/${id}/retry`, { method: "POST" });
      setAviso(result.aviso);
      await loadHistory();
    } catch (error) {
      setErro(
        error instanceof Error
          ? humanWhatsAppDetail(error.message, "Não foi possível reenviar.")
          : "Não foi possível reenviar.",
      );
    }
  }

  async function refreshQr() {
    setBusy(true);
    setErro("");
    try {
      const payload = await api<WhatsAppQr>("/api/whatsapp/qr");
      setQr(payload);
      setAviso(payload.connected ? "WhatsApp já conectado." : "QR atualizado. Escaneie a partir de outro aparelho.");
      await loadHistory();
    } catch (error) {
      setErro(
        error instanceof Error
          ? humanWhatsAppDetail(error.message, "Não foi possível atualizar o QR.")
          : "Não foi possível atualizar o QR.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function generateCode(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setErro("");
    try {
      const payload = await api<WhatsAppQr>("/api/whatsapp/pairing-code", {
        method: "POST",
        body: JSON.stringify({ phone, force: Boolean(pairing?.pairingCode) }),
      });
      setPairing(payload);
      setCodeIssuedAt(payload.pairingCode ? Date.now() : null);
      if (payload.pairingCode) {
        setAviso("Código gerado. Digite-o no WhatsApp do celular.");
      } else if (payload.connected) {
        setAviso("WhatsApp já conectado.");
      } else if (payload.detail) {
        setErro(humanWhatsAppDetail(payload.detail, "Não foi possível gerar o código."));
      }
      await loadHistory();
    } catch (error) {
      setErro(
        error instanceof Error
          ? humanWhatsAppDetail(error.message, "Não foi possível gerar o código.")
          : "Não foi possível gerar o código.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function disconnect() {
    if (!window.confirm("Desconectar o WhatsApp do Studio Movimente?")) return;
    setBusy(true);
    setErro("");
    try {
      const next = await api<WhatsAppStatus>("/api/whatsapp/disconnect", { method: "POST" });
      setWhatsapp(next);
      setPairing(null);
      setCodeIssuedAt(null);
      setAviso("WhatsApp desconectado.");
      if (next.configured) {
        const payload = await api<WhatsAppQr>("/api/whatsapp/qr");
        setQr(payload);
        qrRequestedRef.current = true;
      } else {
        setQr(null);
        qrRequestedRef.current = false;
      }
    } catch (error) {
      setErro(
        error instanceof Error
          ? humanWhatsAppDetail(error.message, "Não foi possível desconectar.")
          : "Não foi possível desconectar.",
      );
    } finally {
      setBusy(false);
    }
  }

  const configured = Boolean(whatsapp?.configured);
  const connected = Boolean(whatsapp?.connected);

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">WhatsApp</p>
          <h1>Mensagens</h1>
          <p className="lead muted">Confirmações de horário, lembretes 24 horas antes da aula e lembretes de mensalidade enviados pela Evolution API.</p>
        </div>
      </div>
      {aviso ? <p className="notice aviso">{aviso}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <section className="card whatsapp-connect">
        <div className="section-head">
          <h2>Conectar WhatsApp</h2>
          <span className={`badge ${connected ? "ok" : "ruim"}`}>{connected ? "Conectado" : "Desconectado"}</span>
        </div>
        {whatsapp?.instance ? (
          <p className="muted">
            Instância <strong>{whatsapp.instance}</strong>
            {whatsapp.state ? ` · ${whatsapp.state}` : ""}
          </p>
        ) : null}
        {!configured ? (
          <p className="muted">
            {humanWhatsAppDetail(
              whatsapp?.detail,
              "Evolution API não configurada. O restante do sistema continua funcionando.",
            )}
          </p>
        ) : null}

        {connected ? (
          <div className="stack">
            <p>WhatsApp conectado. Os avisos de agenda, o lembrete de 24 horas e os avisos de mensalidade saem por este número.</p>
            {connectedPhone ? <p className="whatsapp-phone">{connectedPhone}</p> : null}
            <button className="btn-ghost" type="button" onClick={disconnect} disabled={busy}>
              Desconectar
            </button>
          </div>
        ) : null}

        {configured && !connected ? (
          <div className="whatsapp-pair">
            <div>
              <ol className="whatsapp-steps">
                <li>Abra esta tela em outro aparelho. O QR não pode ser lido no mesmo celular do WhatsApp.</li>
                <li>
                  No celular do estúdio: <strong>WhatsApp → Aparelhos conectados → Conectar um aparelho</strong>.
                </li>
              </ol>
              <div className="whatsapp-qr-frame" aria-label="QR Code do WhatsApp">
                {qr?.qrBase64 ? (
                  <img src={qr.qrBase64} alt="QR Code para conectar o WhatsApp" />
                ) : (
                  <p className="muted">{humanWhatsAppDetail(qr?.detail, "Carregando QR…")}</p>
                )}
              </div>
              <p className="muted">O status atualiza sozinho até conectar. O QR só muda se você tocar em Atualizar QR.</p>
              <div className="row">
                <button className="btn" type="button" onClick={refreshQr} disabled={busy}>
                  {busy ? "Aguarde…" : "Atualizar QR"}
                </button>
                <button className="btn-ghost" type="button" onClick={disconnect} disabled={busy}>
                  Desconectar
                </button>
              </div>
            </div>

            <form className="stack" onSubmit={generateCode}>
              <h3>Código por número</h3>
              <p className="muted">
                Alternativa ao QR: informe o WhatsApp do estúdio e digite o código em Aparelhos conectados → Conectar
                com número de telefone.
              </p>
              <label className="field">
                <span>WhatsApp (DDD + número)</span>
                <input
                  type="tel"
                  inputMode="numeric"
                  autoComplete="tel"
                  placeholder="11987654321"
                  value={phone}
                  onChange={(event) => setPhone(event.target.value)}
                  required
                />
              </label>
              <button className="btn" type="submit" disabled={busy}>
                {pairing?.pairingCode ? "Gerar novo código" : "Gerar código"}
              </button>
              {pairing?.pairingCode ? (
                <div className="whatsapp-code" aria-live="polite">
                  <p className="muted">{codeExpired ? "Código expirado" : "Seu código"}</p>
                  <p className={`whatsapp-code-value${codeExpired ? " is-expired" : ""}`}>
                    {formatPairingCode(pairing.pairingCode)}
                  </p>
                  {!codeExpired ? <p className="muted">Expira em {formatCountdown(codeMsLeft)}.</p> : null}
                </div>
              ) : null}
            </form>
          </div>
        ) : null}
      </section>

      <div className="messages-layout">
        <section className="card">
          <h2>Evolution API</h2>
          {status?.configured ? (
            <>
              <span className="badge ok">Envio disponível</span>
              {status.instance ? (
                <p className="muted">
                  Configurada para a instância <strong>{status.instance}</strong>.
                </p>
              ) : null}
            </>
          ) : (
            <div>
              <span className="badge ruim">Envio indisponível</span>
              <p className="muted">
                O envio ainda não está configurado. O restante do sistema continua funcionando e cada
                tentativa fica registrada abaixo.
              </p>
            </div>
          )}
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
                  {message.error ? (
                    <p className="message-error">
                      {humanWhatsAppDetail(message.error, "Não foi possível enviar esta mensagem.")}
                    </p>
                  ) : null}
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
