import Link from "next/link";
import { Badge, Card, PageHeader } from "@/components/ui";
import { listNotes, listPatients } from "@/lib/queries";

export default async function RecordsPage({
  searchParams,
}: {
  searchParams: Promise<{ erro?: string }>;
}) {
  const params = await searchParams;
  const patients = listPatients(true);

  return (
    <div>
      <PageHeader
        title="Prontuário"
        description="Evolução clínica de cada paciente, com anamnese e registros ao longo do tempo."
      />
      {params.erro ? <p className="mb-4 text-sm text-clay">{params.erro}</p> : null}
      <Card>
        <ul className="divide-y divide-line">
          {patients.map((patient) => {
            const notes = listNotes(patient.id);
            const latest = notes[0];
            return (
              <li key={patient.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div>
                  <Link href={`/prontuario/${patient.id}`} className="font-medium hover:underline">
                    {patient.name}
                  </Link>
                  <p className="text-sm text-muted">
                    {latest
                      ? `Última evolução em ${latest.recorded_at.split("-").reverse().join("/")}`
                      : "Sem evolução registrada"}
                  </p>
                </div>
                <Badge tone="info">{notes.length} registro(s)</Badge>
              </li>
            );
          })}
        </ul>
      </Card>
    </div>
  );
}
