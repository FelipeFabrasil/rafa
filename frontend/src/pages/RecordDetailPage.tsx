import { FormEvent, useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { api, EvolutionNote, Patient } from "../api";
import { formatDateBR, todayISO } from "../format";

export default function RecordDetailPage() {
  const { id } = useParams();
  const [patient, setPatient] = useState<Patient | null>(null);
  const [notes, setNotes] = useState<EvolutionNote[]>([]);
  const [ok, setOk] = useState("");
  const [erro, setErro] = useState("");

  async function load() {
    const [loadedPatient, loadedNotes] = await Promise.all([
      api<Patient>(`/api/patients/${id}`),
      api<EvolutionNote[]>(`/api/patients/${id}/notes`),
    ]);
    setPatient(loadedPatient);
    setNotes(loadedNotes);
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, [id]);

  async function saveRecord(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      await api(`/api/patients/${id}`, {
        method: "PUT",
        body: JSON.stringify({
          name: String(form.get("name") ?? ""),
          phone: String(form.get("phone") ?? ""),
          email: String(form.get("email") ?? ""),
          birthDate: String(form.get("birthDate") ?? ""),
          status: String(form.get("status") ?? "ativo"),
          anamnesis: String(form.get("anamnesis") ?? ""),
        }),
      });
      setOk("Prontuário atualizado");
      setErro("");
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível salvar.");
    }
  }

  async function addEvolution(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    try {
      await api(`/api/patients/${id}/notes`, {
        method: "POST",
        body: JSON.stringify({
          recordedAt: String(data.get("recordedAt") ?? ""),
          professional: String(data.get("professional") ?? ""),
          content: String(data.get("content") ?? ""),
          painLevel: String(data.get("painLevel") ?? ""),
        }),
      });
      form.reset();
      setOk("Evolução registrada");
      setErro("");
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível registrar.");
    }
  }

  if (erro && !patient) return <p className="notice erro">{erro}</p>;
  if (!patient) return <p className="muted">Carregando prontuário…</p>;

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Prontuário</p>
          <h1>{patient.name}</h1>
          <p className="lead muted">Registre a evolução e consulte o histórico clínico do paciente.</p>
        </div>
      </div>
      {ok ? <p className="notice ok">{ok}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <div className="record-layout">
        <section className="card">
          <h2>Anamnese e dados</h2>
          <form className="stack" onSubmit={saveRecord}>
            <label className="field">
              <span>Nome</span>
              <input name="name" defaultValue={patient.name} />
            </label>
            <label className="field">
              <span>WhatsApp</span>
              <input name="phone" defaultValue={patient.phone} />
            </label>
            <label className="field">
              <span>E-mail</span>
              <input name="email" defaultValue={patient.email ?? ""} />
            </label>
            <label className="field">
              <span>Nascimento</span>
              <input name="birthDate" type="date" defaultValue={patient.birthDate ?? ""} />
            </label>
            <label className="field">
              <span>Situação</span>
              <select name="status" defaultValue={patient.status}>
                <option value="ativo">Ativo</option>
                <option value="inativo">Inativo</option>
              </select>
            </label>
            <label className="field">
              <span>Anamnese</span>
              <textarea name="anamnesis" rows={6} defaultValue={patient.anamnesis ?? ""} />
            </label>
            <button className="btn" type="submit">
              Salvar prontuário
            </button>
          </form>
        </section>

        <div className="stack">
          <section className="card">
            <h2>Nova evolução</h2>
            <form className="stack" onSubmit={addEvolution}>
              <div className="grid-2">
                <label className="field">
                  <span>Data</span>
                  <input name="recordedAt" type="date" defaultValue={todayISO()} />
                </label>
                <label className="field">
                  <span>Dor (0 a 10)</span>
                  <input name="painLevel" type="number" min={0} max={10} />
                </label>
              </div>
              <label className="field">
                <span>Profissional</span>
                <input name="professional" defaultValue="Rafaela Mendes" />
              </label>
              <label className="field">
                <span>Evolução</span>
                <textarea
                  name="content"
                  rows={4}
                  required
                  placeholder="O que foi trabalhado, resposta do paciente e próximos passos."
                />
              </label>
              <button className="btn" type="submit">
                Registrar evolução
              </button>
            </form>
          </section>

          <section className="card">
            <h2>Histórico</h2>
            {notes.length === 0 ? (
              <p className="muted">Nenhuma evolução registrada ainda.</p>
            ) : (
              <ol className="stack">
                {notes.map((note) => (
                  <li className="note" key={note.id}>
                    <div className="row">
                      <strong>{formatDateBR(note.recordedAt)}</strong>
                      <span className="muted">{note.professional}</span>
                      {note.painLevel !== null ? <span className="badge alerta">Dor {note.painLevel}/10</span> : null}
                    </div>
                    <p style={{ whiteSpace: "pre-wrap" }}>{note.content}</p>
                  </li>
                ))}
              </ol>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
