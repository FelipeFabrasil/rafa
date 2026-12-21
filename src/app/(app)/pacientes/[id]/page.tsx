import Link from "next/link";
import { notFound } from "next/navigation";
import { Badge, Card, PageHeader } from "@/components/ui";
import { formatDateBR } from "@/lib/dates";
import { formatPhoneBR } from "@/lib/phone";
import { getPatient, listNotes } from "@/lib/queries";

export default async function PatientDetailPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ ok?: string }>;
}) {
  const { id } = await params;
  const query = await searchParams;
  const patient = getPatient(Number(id));
  if (!patient) notFound();
  const notes = listNotes(patient.id);

  return (
    <div>
      <PageHeader
        title={patient.name}
        description="Ficha do paciente. A evolução clínica fica no prontuário."
        action={
          <Link
            href={`/prontuario/${patient.id}`}
            className="rounded-xl bg-sage px-4 py-2 text-sm font-medium text-white"
          >
            Abrir prontuário
          </Link>
        }
      />
      {query.ok ? <p className="mb-4 text-sm text-sage-dark">{query.ok}</p> : null}
      <Card>
        <div className="flex items-center gap-2">
          <Badge tone={patient.status === "ativo" ? "ok" : "neutro"}>{patient.status}</Badge>
        </div>
        <dl className="mt-4 grid gap-3 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-muted">WhatsApp</dt>
            <dd>{formatPhoneBR(patient.phone)}</dd>
          </div>
          <div>
            <dt className="text-muted">E-mail</dt>
            <dd>{patient.email || "—"}</dd>
          </div>
          <div>
            <dt className="text-muted">Nascimento</dt>
            <dd>{patient.birth_date ? formatDateBR(patient.birth_date) : "—"}</dd>
          </div>
          <div>
            <dt className="text-muted">Evoluções registradas</dt>
            <dd>{notes.length}</dd>
          </div>
        </dl>
        <div className="mt-4">
          <p className="text-sm text-muted">Anamnese</p>
          <p className="mt-1 whitespace-pre-wrap">{patient.anamnesis || "Ainda não registrada."}</p>
        </div>
      </Card>
    </div>
  );
}
