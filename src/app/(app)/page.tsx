import Link from "next/link";
import { Badge, Card, PageHeader, TextLink } from "@/components/ui";
import { addDaysISO, formatDateBR, formatMoney, todayISO } from "@/lib/dates";
import { readEvolutionStatus } from "@/lib/evolution";
import {
  feeViewStatus,
  listAppointmentsBetween,
  listFees,
  listMessages,
  listPatients,
} from "@/lib/queries";

export default function HomePage() {
  const today = todayISO();
  const appointments = listAppointmentsBetween(`${today}T00:00`, `${addDaysISO(today, 1)}T00:00`).filter(
    (item) => item.status !== "cancelado",
  );
  const fees = listFees();
  const overdue = fees.filter((fee) => feeViewStatus(fee, today) === "atrasado");
  const soon = fees.filter((fee) => feeViewStatus(fee, today) === "vence_em_breve");
  const openAmount = fees
    .filter((fee) => fee.status !== "pago")
    .reduce((sum, fee) => sum + fee.amount_cents, 0);
  const patients = listPatients(false);
  const failedMessages = listMessages(30).filter((item) => item.status === "falhou");
  const evolution = readEvolutionStatus();

  return (
    <div>
      <PageHeader
        title="Início"
        description="Resumo do dia: agenda, mensalidades em aberto e avisos de WhatsApp."
      />

      {!evolution.configured ? (
        <Card className="mb-4 border-gold/40">
          <p className="font-medium">Evolution API ainda não configurada</p>
          <p className="mt-1 text-sm text-muted">
            Agenda, prontuário e financeiro seguem funcionando. As mensagens automáticas ficam
            registradas como falha até você definir {evolution.missing.join(", ")}.
          </p>
        </Card>
      ) : null}

      <div className="grid gap-4 md:grid-cols-4">
        <Card>
          <p className="text-sm text-muted">Pacientes ativos</p>
          <p className="mt-2 text-3xl font-semibold">{patients.length}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Aulas hoje</p>
          <p className="mt-2 text-3xl font-semibold">{appointments.length}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Em aberto</p>
          <p className="mt-2 text-3xl font-semibold">{formatMoney(openAmount)}</p>
        </Card>
        <Card>
          <p className="text-sm text-muted">Mensalidades atrasadas</p>
          <p className="mt-2 text-3xl font-semibold">{overdue.length}</p>
        </Card>
      </div>

      <div className="mt-6 grid gap-4 lg:grid-cols-2">
        <Card>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-lg font-semibold">Agenda de hoje</h2>
            <TextLink href={`/agenda?view=dia&data=${today}`}>Ver agenda</TextLink>
          </div>
          {appointments.length === 0 ? (
            <p className="text-sm text-muted">Nenhum horário para hoje.</p>
          ) : (
            <ul className="space-y-2">
              {appointments.map((item) => (
                <li key={item.id} className="flex items-center justify-between gap-3 text-sm">
                  <span>
                    <strong>{item.starts_at.slice(11, 16)}</strong> · {item.patient_name}
                  </span>
                  <Badge tone={item.status === "realizado" ? "ok" : "info"}>{item.status}</Badge>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-lg font-semibold">Mensalidades</h2>
            <TextLink href="/financeiro">Abrir financeiro</TextLink>
          </div>
          <p className="text-sm text-muted">
            {soon.length} vencem em breve · {overdue.length} atrasada(s)
          </p>
          <ul className="mt-3 space-y-2 text-sm">
            {[...overdue, ...soon].slice(0, 6).map((fee) => (
              <li key={fee.id} className="flex justify-between gap-3">
                <span>{fee.patient_name}</span>
                <span className="text-muted">
                  {formatDateBR(fee.due_date)} · {formatMoney(fee.amount_cents)}
                </span>
              </li>
            ))}
          </ul>
        </Card>
      </div>

      {failedMessages.length > 0 ? (
        <Card className="mt-4">
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-lg font-semibold">Mensagens com falha</h2>
            <Link href="/mensagens" className="text-sm font-medium text-sage hover:underline">
              Ver histórico
            </Link>
          </div>
          <p className="text-sm text-muted">
            {failedMessages.length} envio(s) recente(s) não concluído(s). O atendimento não foi
            bloqueado.
          </p>
        </Card>
      ) : null}
    </div>
  );
}
