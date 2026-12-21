import { retryMessageAction, runRemindersAction } from "@/app/actions";
import { Badge, Card, GhostButton, Notice, PageHeader, PrimaryButton } from "@/components/ui";
import { readEvolutionStatus } from "@/lib/evolution";
import { listMessages } from "@/lib/queries";

const kindLabel: Record<string, string> = {
  agendamento: "Agendamento",
  reagendamento: "Reagendamento",
  lembrete_vencimento: "Lembrete de vencimento",
  cobranca_vencimento: "Cobrança de mensalidade",
};

export default async function MessagesPage({
  searchParams,
}: {
  searchParams: Promise<{ aviso?: string; erro?: string }>;
}) {
  const params = await searchParams;
  const status = readEvolutionStatus();
  const messages = listMessages(100);

  return (
    <div>
      <PageHeader
        title="Mensagens"
        description="Confirmações de horário e lembretes de mensalidade enviados pela Evolution API."
      />
      {params.aviso ? <Notice tone="aviso">{params.aviso}</Notice> : null}
      {params.erro ? <Notice tone="erro">{params.erro}</Notice> : null}

      <div className="grid gap-4 lg:grid-cols-[320px_1fr]">
        <Card>
          <h2 className="text-lg font-semibold">Evolution API</h2>
          {status.configured ? (
            <p className="mt-2 text-sm text-sage-dark">
              Configurada para a instância <strong>{status.instance}</strong>.
            </p>
          ) : (
            <div className="mt-2 text-sm">
              <p className="font-medium text-clay">Envio indisponível</p>
              <p className="mt-1 text-muted">
                Faltam as variáveis {status.missing.join(", ")}. O restante do sistema continua
                funcionando e cada tentativa fica registrada abaixo.
              </p>
            </div>
          )}
          <dl className="mt-4 space-y-1 text-xs text-muted">
            <div>EVOLUTION_BASE_URL: {status.baseUrl ? "definida" : "ausente"}</div>
            <div>EVOLUTION_API_KEY: {process.env.EVOLUTION_API_KEY ? "definida" : "ausente"}</div>
            <div>EVOLUTION_INSTANCE: {status.instance ? "definida" : "ausente"}</div>
          </dl>
          <form action={runRemindersAction} className="mt-4">
            <PrimaryButton type="submit">Processar lembretes de mensalidade</PrimaryButton>
          </form>
          <p className="mt-2 text-xs text-muted">
            O sistema também processa esses lembretes sozinho ao iniciar e a cada 15 minutos.
          </p>
        </Card>

        <Card>
          <h2 className="mb-3 text-lg font-semibold">Histórico</h2>
          {messages.length === 0 ? (
            <p className="text-sm text-muted">Nenhuma mensagem registrada ainda.</p>
          ) : (
            <ul className="space-y-3">
              {messages.map((message) => (
                <li key={message.id} className="rounded-xl border border-line p-3">
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge tone={message.status === "enviado" ? "ok" : "ruim"}>
                      {message.status === "enviado" ? "Enviado" : "Falhou"}
                    </Badge>
                    <span className="text-sm font-medium">{kindLabel[message.kind] ?? message.kind}</span>
                    <span className="text-sm text-muted">{message.patient_name ?? "Paciente"}</span>
                  </div>
                  <p className="mt-2 text-sm">{message.body}</p>
                  {message.error ? <p className="mt-1 text-xs text-clay">{message.error}</p> : null}
                  {message.status === "falhou" ? (
                    <form action={retryMessageAction} className="mt-2">
                      <input type="hidden" name="id" value={message.id} />
                      <GhostButton type="submit">Tentar de novo</GhostButton>
                    </form>
                  ) : null}
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
