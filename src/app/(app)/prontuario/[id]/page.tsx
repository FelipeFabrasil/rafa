import { notFound } from "next/navigation";
import { addEvolutionAction, updatePatientAction } from "@/app/actions";
import { Badge, Card, Field, Notice, PageHeader, PrimaryButton, inputClass } from "@/components/ui";
import { formatDateBR, todayISO } from "@/lib/dates";
import { getPatient, listNotes } from "@/lib/queries";

export default async function RecordDetailPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ ok?: string; erro?: string }>;
}) {
  const { id } = await params;
  const query = await searchParams;
  const patient = getPatient(Number(id));
  if (!patient) notFound();
  const notes = listNotes(patient.id);

  return (
    <div>
      <PageHeader
        title={`Prontuário · ${patient.name}`}
        description="Registre a evolução e consulte o histórico clínico do paciente."
      />
      {query.ok ? <Notice>{query.ok}</Notice> : null}
      {query.erro ? <Notice tone="erro">{query.erro}</Notice> : null}

      <div className="grid gap-4 lg:grid-cols-[0.9fr_1.1fr]">
        <Card>
          <h2 className="mb-3 text-lg font-semibold">Anamnese e dados</h2>
          <form action={updatePatientAction} className="space-y-3">
            <input type="hidden" name="id" value={patient.id} />
            <Field label="Nome">
              <input className={inputClass} name="name" defaultValue={patient.name} />
            </Field>
            <Field label="WhatsApp">
              <input className={inputClass} name="phone" defaultValue={patient.phone} />
            </Field>
            <Field label="E-mail">
              <input className={inputClass} name="email" defaultValue={patient.email ?? ""} />
            </Field>
            <Field label="Nascimento">
              <input className={inputClass} name="birth_date" type="date" defaultValue={patient.birth_date ?? ""} />
            </Field>
            <Field label="Situação">
              <select className={inputClass} name="status" defaultValue={patient.status}>
                <option value="ativo">Ativo</option>
                <option value="inativo">Inativo</option>
              </select>
            </Field>
            <Field label="Anamnese">
              <textarea className={inputClass} name="anamnesis" rows={6} defaultValue={patient.anamnesis ?? ""} />
            </Field>
            <PrimaryButton type="submit">Salvar prontuário</PrimaryButton>
          </form>
        </Card>

        <div className="space-y-4">
          <Card>
            <h2 className="mb-3 text-lg font-semibold">Nova evolução</h2>
            <form action={addEvolutionAction} className="space-y-3">
              <input type="hidden" name="patient_id" value={patient.id} />
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Data">
                  <input className={inputClass} name="recorded_at" type="date" defaultValue={todayISO()} />
                </Field>
                <Field label="Dor (0 a 10)">
                  <input className={inputClass} name="pain_level" type="number" min={0} max={10} />
                </Field>
              </div>
              <Field label="Profissional">
                <input className={inputClass} name="professional" defaultValue="Rafaela Mendes" />
              </Field>
              <Field label="Evolução">
                <textarea
                  className={inputClass}
                  name="content"
                  rows={4}
                  required
                  placeholder="O que foi trabalhado, resposta do paciente e próximos passos."
                />
              </Field>
              <PrimaryButton type="submit">Registrar evolução</PrimaryButton>
            </form>
          </Card>

          <Card>
            <h2 className="mb-3 text-lg font-semibold">Histórico</h2>
            {notes.length === 0 ? (
              <p className="text-sm text-muted">Nenhuma evolução registrada ainda.</p>
            ) : (
              <ol className="space-y-4">
                {notes.map((note) => (
                  <li key={note.id} className="border-l-2 border-sage/40 pl-3">
                    <div className="flex flex-wrap items-center gap-2 text-sm">
                      <strong>{formatDateBR(note.recorded_at)}</strong>
                      <span className="text-muted">{note.professional}</span>
                      {note.pain_level !== null ? <Badge tone="alerta">Dor {note.pain_level}/10</Badge> : null}
                    </div>
                    <p className="mt-1 whitespace-pre-wrap text-sm">{note.content}</p>
                  </li>
                ))}
              </ol>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
}
