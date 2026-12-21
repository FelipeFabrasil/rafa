import Link from "next/link";
import { createPatientAction } from "@/app/actions";
import { Badge, Card, Field, Notice, PageHeader, PrimaryButton, inputClass } from "@/components/ui";
import { formatPhoneBR } from "@/lib/phone";
import { listPatients } from "@/lib/queries";

export default async function PatientsPage({
  searchParams,
}: {
  searchParams: Promise<{ erro?: string; ok?: string }>;
}) {
  const params = await searchParams;
  const patients = listPatients(true);

  return (
    <div>
      <PageHeader
        title="Pacientes"
        description="Cadastro usado pela agenda, pelo prontuário e pelas mensalidades."
      />
      {params.erro ? <Notice tone="erro">{params.erro}</Notice> : null}
      {params.ok ? <Notice>{params.ok}</Notice> : null}

      <div className="grid gap-4 lg:grid-cols-[1.2fr_0.8fr]">
        <Card>
          <h2 className="mb-3 text-lg font-semibold">Lista</h2>
          <ul className="divide-y divide-line">
            {patients.map((patient) => (
              <li key={patient.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                <div>
                  <Link href={`/pacientes/${patient.id}`} className="font-medium hover:underline">
                    {patient.name}
                  </Link>
                  <p className="text-sm text-muted">{formatPhoneBR(patient.phone)}</p>
                </div>
                <div className="flex items-center gap-2">
                  <Badge tone={patient.status === "ativo" ? "ok" : "neutro"}>{patient.status}</Badge>
                  <Link href={`/prontuario/${patient.id}`} className="text-sm text-sage hover:underline">
                    Prontuário
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        </Card>

        <Card>
          <h2 className="mb-3 text-lg font-semibold">Novo paciente</h2>
          <form action={createPatientAction} className="space-y-3">
            <Field label="Nome">
              <input className={inputClass} name="name" required />
            </Field>
            <Field label="WhatsApp">
              <input className={inputClass} name="phone" placeholder="11900000000" required />
            </Field>
            <Field label="E-mail">
              <input className={inputClass} name="email" type="email" />
            </Field>
            <Field label="Nascimento">
              <input className={inputClass} name="birth_date" type="date" />
            </Field>
            <Field label="Anamnese inicial">
              <textarea className={inputClass} name="anamnesis" rows={3} />
            </Field>
            <Field label="Mensalidade (R$)">
              <input className={inputClass} name="mensalidade" defaultValue="320" />
            </Field>
            <Field label="Dia de vencimento">
              <input className={inputClass} name="vencimento" type="number" min={1} max={28} defaultValue={10} />
            </Field>
            <PrimaryButton type="submit">Cadastrar</PrimaryButton>
          </form>
        </Card>
      </div>
    </div>
  );
}
