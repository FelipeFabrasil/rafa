import { FormEvent, useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import { api, downloadFile, EvolutionNote, Patient, PilatesEvolution } from "../api";
import { formatDateBR, personKindText, pilatesEntradaLabel, pilatesEntradaOptions, todayISO } from "../format";

export default function RecordDetailPage() {
  const { id } = useParams();
  const [patient, setPatient] = useState<Patient | null>(null);
  const [notes, setNotes] = useState<EvolutionNote[]>([]);
  const [pilates, setPilates] = useState<PilatesEvolution[]>([]);
  const [entrada, setEntrada] = useState<string[]>([]);
  const [ok, setOk] = useState("");
  const [erro, setErro] = useState("");
  const [baixandoPdf, setBaixandoPdf] = useState(false);

  async function load() {
    const loadedPatient = await api<Patient>(`/api/patients/${id}`);
    setPatient(loadedPatient);
    if (loadedPatient.kind === "aluno") {
      setPilates(await api<PilatesEvolution[]>(`/api/patients/${id}/pilates-evolutions`));
      setNotes([]);
    } else {
      setNotes(await api<EvolutionNote[]>(`/api/patients/${id}/notes`));
      setPilates([]);
    }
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
          kind: String(form.get("kind") ?? ""),
          anamnesis: String(form.get("anamnesis") ?? ""),
        }),
      });
      setOk("Cadastro atualizado");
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

  async function addPilatesEvolution(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    try {
      await api(`/api/patients/${id}/pilates-evolutions`, {
        method: "POST",
        body: JSON.stringify({
          sessionDate: String(data.get("sessionDate") ?? ""),
          entrada,
          saida: String(data.get("saida") ?? ""),
          therapistSignature: String(data.get("therapistSignature") ?? ""),
        }),
      });
      form.reset();
      setEntrada([]);
      setOk("Evolução de Pilates registrada");
      setErro("");
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível registrar.");
    }
  }

  function toggleEntrada(code: string) {
    setEntrada((current) => (current.includes(code) ? current.filter((item) => item !== code) : [...current, code]));
  }

  async function baixarFichaPdf() {
    if (!patient) return;
    setBaixandoPdf(true);
    try {
      const slug = patient.name
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, "-")
        .replace(/(^-|-$)/g, "");
      if (patient.kind === "aluno") {
        await downloadFile(
          `/api/patients/${patient.id}/pilates-ficha.pdf`,
          `ficha-evolucao-pilates-${slug || "aluno"}.pdf`,
        );
        setOk("PDF da ficha baixado");
      } else {
        await downloadFile(
          `/api/patients/${patient.id}/prontuario.pdf`,
          `prontuario-${slug || "paciente"}.pdf`,
        );
        setOk("PDF do prontuário baixado");
      }
      setErro("");
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível baixar o PDF.");
    } finally {
      setBaixandoPdf(false);
    }
  }

  if (erro && !patient) return <p className="notice erro">{erro}</p>;
  if (!patient) return <p className="muted">Carregando ficha…</p>;

  const aluno = patient.kind === "aluno";

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">{aluno ? "Ficha de evolução diária Pilates" : "Prontuário"}</p>
          <h1>{patient.name}</h1>
          <p className="lead muted">
            {aluno
              ? "Ficha de evolução diária Pilates. Cada sessão do aluno fica no histórico."
              : patient.kind === "paciente"
                ? "Registre a evolução e consulte o histórico clínico do paciente."
                : "Escolha se este cadastro é paciente ou aluno. O prontuário clínico continua disponível até a classificação."}
          </p>
        </div>
        <button className="btn" type="button" onClick={baixarFichaPdf} disabled={baixandoPdf}>
          {baixandoPdf ? "Baixando PDF…" : aluno ? "Baixar PDF da ficha" : "Baixar PDF do prontuário"}
        </button>
      </div>
      {ok ? <p className="notice ok">{ok}</p> : null}
      {erro ? <p className="notice erro">{erro}</p> : null}

      <div className="record-layout">
        <section className="card">
          <h2>Dados do {personKindText(patient.kind).toLowerCase()}</h2>
          <form className="stack" key={`${patient.id}-${patient.kind ?? "sem"}`} onSubmit={saveRecord}>
            <label className="field">
              <span>Tipo</span>
              <select name="kind" required defaultValue={patient.kind ?? ""}>
                <option value="" disabled>
                  Escolha paciente ou aluno
                </option>
                <option value="paciente">Paciente (fisioterapia)</option>
                <option value="aluno">Aluno (pilates)</option>
              </select>
            </label>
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
              Salvar cadastro
            </button>
          </form>
        </section>

        {aluno ? (
          <div className="stack">
            <section className="card pilates-sheet">
              <h2>Ficha de evolução diária Pilates</h2>
              <p className="muted">Nova sessão</p>
              <p className="muted">Aluno: {patient.name}</p>
              <form className="stack" onSubmit={addPilatesEvolution}>
                <div className="grid-2">
                  <label className="field">
                    <span>Data</span>
                    <input name="sessionDate" type="date" defaultValue={todayISO()} required />
                  </label>
                  <label className="field">
                    <span>Assinatura fisioterapeuta</span>
                    <input name="therapistSignature" defaultValue="Rafaela Mendes" required />
                  </label>
                </div>
                <fieldset className="entrada-grid">
                  <legend>Entrada</legend>
                  {pilatesEntradaOptions.map((item) => (
                    <label key={item.code} className="check-item">
                      <input
                        type="checkbox"
                        checked={entrada.includes(item.code)}
                        onChange={() => toggleEntrada(item.code)}
                      />
                      <span>{item.label}</span>
                    </label>
                  ))}
                </fieldset>
                <label className="field">
                  <span>Saída</span>
                  <textarea name="saida" rows={4} placeholder="Como o aluno saiu da sessão." />
                </label>
                <button className="btn" type="submit">
                  Registrar sessão
                </button>
              </form>
            </section>

            <section className="card">
              <h2>Histórico</h2>
              {pilates.length === 0 ? (
                <p className="muted">Nenhuma sessão registrada ainda.</p>
              ) : (
                <ol className="stack">
                  {pilates.map((item) => (
                    <li className="note" key={item.id}>
                      <div className="row">
                        <strong>{formatDateBR(item.sessionDate)}</strong>
                        <span className="muted">{item.therapistSignature}</span>
                      </div>
                      <p className="muted">
                        Entrada:{" "}
                        {item.entrada.length === 0
                          ? "—"
                          : item.entrada.map((code) => pilatesEntradaLabel(code)).join(", ")}
                      </p>
                      <p style={{ whiteSpace: "pre-wrap" }}>{item.saida || "Sem anotação de saída."}</p>
                    </li>
                  ))}
                </ol>
              )}
            </section>
          </div>
        ) : (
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
        )}
      </div>
    </div>
  );
}
