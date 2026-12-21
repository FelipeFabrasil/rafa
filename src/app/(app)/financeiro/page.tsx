import {
  generateFeesAction,
  markFeePaidAction,
  reopenFeeAction,
} from "@/app/actions";
import { Badge, Card, Field, Notice, PageHeader, PrimaryButton, GhostButton, inputClass } from "@/components/ui";
import {
  competenceLabel,
  currentCompetence,
  formatDateBR,
  formatMoney,
  todayISO,
} from "@/lib/dates";
import { feeViewStatus, listFees } from "@/lib/queries";
import type { FeeViewStatus } from "@/lib/types";

const labels: Record<FeeViewStatus, string> = {
  pago: "Pago",
  pendente: "Em aberto",
  vence_em_breve: "Vence em breve",
  atrasado: "Atrasado",
};

const tones: Record<FeeViewStatus, "ok" | "neutro" | "alerta" | "ruim"> = {
  pago: "ok",
  pendente: "neutro",
  vence_em_breve: "alerta",
  atrasado: "ruim",
};

export default async function FinancePage({
  searchParams,
}: {
  searchParams: Promise<{ ok?: string; filtro?: string }>;
}) {
  const params = await searchParams;
  const today = todayISO();
  const filtro = params.filtro ?? "todos";
  const fees = listFees().map((fee) => ({ ...fee, view: feeViewStatus(fee, today) }));
  const visible = fees.filter((fee) => (filtro === "todos" ? true : fee.view === filtro));

  const sum = (status?: FeeViewStatus) =>
    fees
      .filter((fee) => (status ? fee.view === status : fee.status !== "pago"))
      .reduce((total, fee) => total + fee.amount_cents, 0);

  const filters: Array<{ id: string; label: string }> = [
    { id: "todos", label: "Todos" },
    { id: "atrasado", label: "Atrasados" },
    { id: "vence_em_breve", label: "Vencem em breve" },
    { id: "pendente", label: "Em aberto" },
    { id: "pago", label: "Pagos" },
  ];

  return (
    <div>
      <PageHeader
        title="Financeiro"
        description="Mensalidades do estúdio: quem deve, vencimento e situação de pagamento."
      />
      {params.ok ? <Notice>{params.ok}</Notice> : null}

      <div className="grid gap-4 md:grid-cols-4">
        <Card>
          <p className="text-sm text-muted">Em aberto</p>
          <p className="mt-2 text-2xl font-semibold">{formatMoney(sum())}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Atrasado</p>
          <p className="mt-2 text-2xl font-semibold text-clay">{formatMoney(sum("atrasado"))}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Vence em breve</p>
          <p className="mt-2 text-2xl font-semibold">{formatMoney(sum("vence_em_breve"))}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Recebido</p>
          <p className="mt-2 text-2xl font-semibold text-sage-dark">{formatMoney(sum("pago"))}</p>
        </Card>
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        {filters.map((item) => (
          <a
            key={item.id}
            href={`/financeiro?filtro=${item.id}`}
            className={`rounded-xl px-3 py-1.5 text-sm ${filtro === item.id ? "bg-sage text-white" : "border border-line bg-white"}`}
          >
            {item.label}
          </a>
        ))}
      </div>

      <div className="mt-4 grid gap-4 xl:grid-cols-[1fr_300px]">
        <Card>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[640px] text-left text-sm">
              <thead className="text-muted">
                <tr>
                  <th className="pb-2 font-medium">Paciente</th>
                  <th className="pb-2 font-medium">Competência</th>
                  <th className="pb-2 font-medium">Vencimento</th>
                  <th className="pb-2 font-medium">Valor</th>
                  <th className="pb-2 font-medium">Situação</th>
                  <th className="pb-2 font-medium">Ação</th>
                </tr>
              </thead>
              <tbody>
                {visible.map((fee) => (
                  <tr key={fee.id} className="border-t border-line">
                    <td className="py-3">{fee.patient_name}</td>
                    <td className="py-3">{competenceLabel(fee.competence)}</td>
                    <td className="py-3">{formatDateBR(fee.due_date)}</td>
                    <td className="py-3">{formatMoney(fee.amount_cents)}</td>
                    <td className="py-3">
                      <Badge tone={tones[fee.view]}>{labels[fee.view]}</Badge>
                    </td>
                    <td className="py-3">
                      {fee.status === "pago" ? (
                        <form action={reopenFeeAction}>
                          <input type="hidden" name="id" value={fee.id} />
                          <GhostButton type="submit">Reabrir</GhostButton>
                        </form>
                      ) : (
                        <form action={markFeePaidAction}>
                          <input type="hidden" name="id" value={fee.id} />
                          <GhostButton type="submit">Marcar pago</GhostButton>
                        </form>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>

        <Card className="h-fit">
          <h2 className="mb-3 text-lg font-semibold">Gerar mensalidades</h2>
          <form action={generateFeesAction} className="space-y-3">
            <Field label="Competência">
              <input className={inputClass} type="month" name="competence" defaultValue={currentCompetence()} />
            </Field>
            <Field label="Dia de vencimento">
              <input className={inputClass} type="number" name="due_day" min={1} max={28} defaultValue={10} />
            </Field>
            <Field label="Valor (R$)">
              <input className={inputClass} name="amount" defaultValue="320" />
            </Field>
            <PrimaryButton type="submit">Gerar para ativos</PrimaryButton>
          </form>
          <p className="mt-3 text-xs text-muted">
            Pacientes que já têm mensalidade nesta competência não são duplicados.
          </p>
        </Card>
      </div>
    </div>
  );
}
