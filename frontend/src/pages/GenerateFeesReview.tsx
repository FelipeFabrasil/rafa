import { FormEvent, useState } from "react";
import { FeeDraft, FeeDraftRow } from "../api";
import { addDaysISO, competenceLabel, formatDateBR, formatMoney, parseMoneyCents, personKindText } from "../format";

export type FeeDraftItem = { patientId: number; amountCents: number; dueDay: number };

type RowState = { on: boolean; amount: string; dueDay: string };

const plural = (count: number, one: string, many: string) => `${count} ${count === 1 ? one : many}`;

function amountText(cents?: number): string {
  return cents ? (cents / 100).toLocaleString("pt-BR", { minimumFractionDigits: 2 }) : "";
}

function parseDay(text: string): number | null {
  const day = Number(text);
  return Number.isInteger(day) && day >= 1 && day <= 28 ? day : null;
}

function whatsAppNotice(draft: FeeDraft, due: string): { text: string; tone: string } {
  const reminder = addDaysISO(due, -draft.reminderDays);
  if (due < draft.today) return { text: "Cobrança de atraso sai logo", tone: "ruim" };
  if (reminder <= draft.today) return { text: "Lembrete sai logo", tone: "alerta" };
  return { text: `Lembrete em ${formatDateBR(reminder).slice(0, 5)}`, tone: "info" };
}

export default function GenerateFeesReview({
  draft,
  onCancel,
  onConfirm,
}: {
  draft: FeeDraft;
  onCancel: () => void;
  onConfirm: (items: FeeDraftItem[]) => Promise<void>;
}) {
  const [busy, setBusy] = useState(false);
  const [erro, setErro] = useState("");
  const [state, setState] = useState<Record<number, RowState>>(() =>
    Object.fromEntries(
      draft.rows.map((row) => [
        row.patientId,
        { on: true, amount: amountText(row.amountCents), dueDay: row.dueDay ? String(row.dueDay) : "" },
      ]),
    ),
  );
  const month = competenceLabel(draft.competence);

  function update(id: number, change: Partial<RowState>) {
    setState((current) => ({ ...current, [id]: { ...current[id], ...change } }));
  }

  function read(row: FeeDraftRow) {
    const { on, amount, dueDay } = state[row.patientId];
    const cents = parseMoneyCents(amount) || null;
    const day = parseDay(dueDay);
    const due = day ? `${draft.competence}-${String(day).padStart(2, "0")}` : null;
    const late = due !== null && due < draft.today && row.registeredAt.slice(0, 10) > due;
    return { on: on && !late, cents, day, due, late };
  }

  const chosen = draft.rows.map((row) => ({ row, ...read(row) })).filter((item) => item.on);
  const missing = chosen.filter((item) => item.cents === null || item.day === null);
  const total = chosen.reduce((sum, item) => sum + (item.cents ?? 0), 0);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (missing.length || !chosen.length) return;
    setBusy(true);
    setErro("");
    try {
      await onConfirm(
        chosen.map((item) => ({ patientId: item.row.patientId, amountCents: item.cents!, dueDay: item.day! })),
      );
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível gerar.");
      setBusy(false);
    }
  }

  return (
    <form className="card gerar" onSubmit={submit}>
      <h2>Gerar {month}</h2>
      <p className="muted gerar-lead">
        Confira o valor e o dia de cada pessoa. Desmarque quem não deve ser cobrado neste mês. Nada é gerado antes de
        você confirmar.
      </p>

      {draft.rows.length === 0 ? <p>Todas as pessoas ativas já têm mensalidade de {month}.</p> : null}
      <ul className="gerar-list">
        {draft.rows.map((row) => {
          const { on, cents, day, due, late } = read(row);
          const values = state[row.patientId];
          const changed = on && cents !== null && row.amountCents !== undefined && cents !== row.amountCents;
          const notice = due ? whatsAppNotice(draft, due) : null;
          return (
            <li key={row.patientId} className={`gerar-row${on ? "" : " off"}`}>
              <label className="gerar-person">
                <input
                  type="checkbox"
                  checked={on}
                  disabled={late}
                  onChange={(event) => update(row.patientId, { on: event.target.checked })}
                />
                <span>
                  <strong>{row.patientName}</strong>
                  <small className="muted">{personKindText(row.patientKind)}</small>
                </span>
              </label>
              <label className="field gerar-amount">
                <span>Valor (R$)</span>
                <input
                  inputMode="decimal"
                  placeholder="Informe"
                  value={values.amount}
                  disabled={!on}
                  className={on && cents === null ? "invalid" : ""}
                  onChange={(event) => update(row.patientId, { amount: event.target.value })}
                />
              </label>
              <label className="field gerar-day">
                <span>Vence dia</span>
                <input
                  type="number"
                  min={1}
                  max={28}
                  value={values.dueDay}
                  disabled={!on && !late}
                  className={on && day === null ? "invalid" : ""}
                  onChange={(event) => update(row.patientId, { dueDay: event.target.value })}
                />
              </label>
              <div className="gerar-notice">
                {late ? (
                  <span className="badge neutro">Entrou depois do vencimento</span>
                ) : !on ? (
                  <span className="badge neutro">Fora deste mês</span>
                ) : cents === null ? (
                  <span className="badge ruim">Falta o valor</span>
                ) : day === null ? (
                  <span className="badge ruim">Dia de 1 a 28</span>
                ) : notice ? (
                  <span className={`badge ${notice.tone}`}>{notice.text}</span>
                ) : null}
              </div>
              {changed ? (
                <p className="gerar-changed">
                  Era {formatMoney(row.amountCents!)}.{row.hasLaterFee ? "" : " O novo valor fica para os próximos meses."}
                </p>
              ) : null}
            </li>
          );
        })}
      </ul>

      {draft.alreadyCharged.length ? (
        <p className="muted gerar-already">
          <strong>Já têm mensalidade de {month}:</strong> {draft.alreadyCharged.join(", ")}. Não serão cobradas de novo.
        </p>
      ) : null}

      <div className="gerar-footer">
        <div>
          <p className="muted">{plural(chosen.length, "pessoa", "pessoas")}</p>
          <strong className="gerar-total">{formatMoney(total)}</strong>
        </div>
        <div className="gerar-actions">
          {missing.length ? (
            <p className="message-error">
              Falta completar {plural(missing.length, "pessoa", "pessoas")}. Preencha ou desmarque.
            </p>
          ) : erro ? (
            <p className="message-error" role="alert">
              {erro}
            </p>
          ) : null}
          <button className="btn-ghost" type="button" onClick={onCancel} disabled={busy}>
            Cancelar
          </button>
          <button className="btn" type="submit" disabled={busy || missing.length > 0 || chosen.length === 0}>
            Gerar {plural(chosen.length, "mensalidade", "mensalidades")}
          </button>
        </div>
      </div>
    </form>
  );
}
