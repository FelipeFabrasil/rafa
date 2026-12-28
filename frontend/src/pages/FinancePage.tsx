import { FormEvent, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api, Fee, FeeDraft } from "../api";
import GenerateFeesReview, { FeeDraftItem } from "./GenerateFeesReview";
import { competenceLabel, currentCompetence, feeLabels, formatDateBR, formatMoney, personKindText } from "../format";

const filters = [
  { id: "todos", label: "Todos" },
  { id: "atrasado", label: "Atrasados" },
  { id: "vence_em_breve", label: "Vencem em breve" },
  { id: "pendente", label: "Em aberto" },
  { id: "pago", label: "Pagos" },
];

const tones: Record<Fee["viewStatus"], string> = {
  pago: "ok",
  pendente: "neutro",
  vence_em_breve: "alerta",
  atrasado: "ruim",
};

export default function FinancePage() {
  const [params, setParams] = useSearchParams();
  const filtro = params.get("filtro") ?? "todos";
  const [fees, setFees] = useState<Fee[]>([]);
  const [ok, setOk] = useState("");
  const [erro, setErro] = useState("");
  const [draft, setDraft] = useState<FeeDraft | null>(null);

  async function load() {
    setFees(await api<Fee[]>("/api/fees"));
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, []);

  const visible = useMemo(
    () => fees.filter((fee) => (filtro === "todos" ? true : fee.viewStatus === filtro)),
    [fees, filtro],
  );

  function sum(status?: Fee["viewStatus"]) {
    return fees
      .filter((fee) => (status ? fee.viewStatus === status : fee.status !== "pago"))
      .reduce((total, fee) => total + fee.amountCents, 0);
  }

  async function markPaid(id: number) {
    await api(`/api/fees/${id}/pay`, { method: "POST" });
    setOk("Mensalidade marcada como paga");
    await load();
  }

  async function reopen(id: number) {
    await api(`/api/fees/${id}/reopen`, { method: "POST" });
    setOk("Mensalidade reaberta");
    await load();
  }

  async function openDraft(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const competence = String(new FormData(event.currentTarget).get("competence") ?? "");
    try {
      setDraft(await api<FeeDraft>(`/api/fees/generate/preview?competence=${encodeURIComponent(competence)}`));
      setOk("");
      setErro("");
      window.scrollTo(0, 0);
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível montar a lista.");
    }
  }

  async function generate(items: FeeDraftItem[]) {
    if (!draft) return;
    const result = await api<{ aviso: string }>("/api/fees/generate", {
      method: "POST",
      body: JSON.stringify({ competence: draft.competence, items }),
    });
    setDraft(null);
    setOk(result.aviso);
    setErro("");
    window.scrollTo(0, 0);
    await load().catch((error: Error) => setErro(error.message));
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Mensalidades</p>
          <h1>Financeiro</h1>
          <p className="lead muted">Mensalidades do estúdio: quem deve, vencimento e situação de pagamento.</p>
        </div>
      </div>
      {ok ? <p className="notice ok">{ok}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      {draft ? (
        <GenerateFeesReview draft={draft} onCancel={() => setDraft(null)} onConfirm={generate} />
      ) : (
        <>
          <div className="stats">
            <section className="card stat">
              <p className="muted">Em aberto</p>
              <strong>{formatMoney(sum())}</strong>
            </section>
            <section className="card stat alert">
              <p className="muted">Atrasado</p>
              <strong>{formatMoney(sum("atrasado"))}</strong>
            </section>
            <section className="card stat">
              <p className="muted">Vence em breve</p>
              <strong>{formatMoney(sum("vence_em_breve"))}</strong>
            </section>
            <section className="card stat">
              <p className="muted">Recebido</p>
              <strong>{formatMoney(sum("pago"))}</strong>
            </section>
          </div>

          <div className="toolbar" style={{ marginTop: 18 }}>
            {filters.map((item) => (
              <button
                key={item.id}
                type="button"
                className={`chip ${filtro === item.id ? "active" : ""}`}
                onClick={() => setParams({ filtro: item.id })}
              >
                {item.label}
              </button>
            ))}
          </div>

          <div className="finance-layout">
            <section className="card">
              <ul className="fee-cards">
                {visible.map((fee) => (
                  <li key={`card-${fee.id}`} className="fee-card">
                    <div className="section-head">
                      <strong>{fee.patientName}</strong>
                      <span className="muted"> · {personKindText(fee.patientKind)}</span>
                      <span className={`badge ${tones[fee.viewStatus]}`}>{feeLabels[fee.viewStatus]}</span>
                    </div>
                    <p className="muted">
                      {competenceLabel(fee.competence)} · vence {formatDateBR(fee.dueDate)} · {formatMoney(fee.amountCents)}
                    </p>
                    {fee.status === "pago" ? (
                      <button className="btn-ghost" type="button" onClick={() => reopen(fee.id)}>
                        Reabrir
                      </button>
                    ) : (
                      <button className="btn-ghost" type="button" onClick={() => markPaid(fee.id)}>
                        Marcar pago
                      </button>
                    )}
                  </li>
                ))}
              </ul>
              <div className="table-wrap fee-table">
                <table>
                  <thead>
                    <tr>
                      <th>Cadastro</th>
                      <th>Competência</th>
                      <th>Vencimento</th>
                      <th>Valor</th>
                      <th>Situação</th>
                      <th>Ação</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visible.map((fee) => (
                      <tr key={fee.id}>
                        <td>
                          {fee.patientName} · {personKindText(fee.patientKind)}
                        </td>
                        <td>{competenceLabel(fee.competence)}</td>
                        <td>{formatDateBR(fee.dueDate)}</td>
                        <td>{formatMoney(fee.amountCents)}</td>
                        <td>
                          <span className={`badge ${tones[fee.viewStatus]}`}>{feeLabels[fee.viewStatus]}</span>
                        </td>
                        <td>
                          {fee.status === "pago" ? (
                            <button className="btn-ghost" type="button" onClick={() => reopen(fee.id)}>
                              Reabrir
                            </button>
                          ) : (
                            <button className="btn-ghost" type="button" onClick={() => markPaid(fee.id)}>
                              Marcar pago
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>

            <section className="card">
              <h2>Gerar mensalidades</h2>
              <form className="stack" onSubmit={openDraft}>
                <label className="field">
                  <span>Mês</span>
                  <input type="month" name="competence" defaultValue={currentCompetence()} required />
                </label>
                <button className="btn" type="submit">
                  Ver lista
                </button>
              </form>
              <p className="muted">
                Cada pessoa entra com o valor e o dia da última mensalidade dela. Você confere a lista antes de gerar.
              </p>
            </section>
          </div>
        </>
      )}
    </div>
  );
}
