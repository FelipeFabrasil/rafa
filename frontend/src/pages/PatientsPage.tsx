import { FormEvent, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { api, Patient, PersonKind } from "../api";
import { formatPhoneBR, patientStatusLabel, personKindText } from "../format";

function hasKind(patient: Patient): patient is Patient & { kind: PersonKind } {
  return patient.kind === "paciente" || patient.kind === "aluno";
}

export default function PatientsPage() {
  const [patients, setPatients] = useState<Patient[]>([]);
  const [filtro, setFiltro] = useState("todos");
  const [erro, setErro] = useState("");
  const [ok, setOk] = useState("");

  async function load() {
    setPatients(await api<Patient[]>("/api/patients"));
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, []);

  const pending = useMemo(() => patients.filter((patient) => !hasKind(patient)), [patients]);
  const classified = useMemo(() => patients.filter(hasKind), [patients]);
  const visible = useMemo(
    () => classified.filter((patient) => (filtro === "todos" ? true : patient.kind === filtro)),
    [classified, filtro],
  );

  async function classify(event: FormEvent<HTMLFormElement>, patient: Patient) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const kind = String(form.get("kind") ?? "");
    try {
      await api(`/api/patients/${patient.id}`, {
        method: "PUT",
        body: JSON.stringify({
          name: patient.name,
          phone: patient.phone,
          email: patient.email ?? "",
          birthDate: patient.birthDate ?? "",
          anamnesis: patient.anamnesis ?? "",
          status: patient.status,
          kind,
        }),
      });
      setOk(`${patient.name} agora aparece como ${kind === "aluno" ? "aluno" : "paciente"}.`);
      setErro("");
      await load();
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível classificar o cadastro.");
    }
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Cadastro</p>
          <h1>Pacientes e alunos</h1>
          <p className="lead muted">
            Paciente é fisioterapia. Aluno é Pilates. A agenda da Rafa mostra os dois.
          </p>
        </div>
        <Link className="btn" to="/cadastro">
          Novo cadastro
        </Link>
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      {ok ? <p className="notice ok">{ok}</p> : null}
      {pending.length > 0 ? (
        <section className="card" style={{ marginBottom: 16 }}>
          <div className="section-head">
            <h2>Escolha paciente ou aluno</h2>
            <span className="muted">{pending.length} cadastro(s) antigo(s)</span>
          </div>
          <p className="muted">
            Estes cadastros ainda não têm tipo. Escolha paciente ou aluno para cada um entrar na lista.
            O sistema não inventa o tipo.
          </p>
          <ul>
            {pending.map((patient) => (
              <li key={patient.id} className="person-row">
                <div>
                  <strong>{patient.name}</strong>
                  <p className="muted" style={{ margin: "4px 0 0" }}>
                    {formatPhoneBR(patient.phone)}
                  </p>
                </div>
                <form className="row" onSubmit={(event) => classify(event, patient)}>
                  <label className="field">
                    <span>Tipo</span>
                    <select name="kind" required defaultValue="">
                      <option value="" disabled>
                        Escolha paciente ou aluno
                      </option>
                      <option value="paciente">Paciente (fisioterapia)</option>
                      <option value="aluno">Aluno (pilates)</option>
                    </select>
                  </label>
                  <button className="btn" type="submit">
                    Classificar
                  </button>
                </form>
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      <div className="toolbar">
        {[
          { id: "todos", label: "Todos" },
          { id: "paciente", label: "Pacientes" },
          { id: "aluno", label: "Alunos" },
        ].map((item) => (
          <button
            key={item.id}
            type="button"
            className={`chip ${filtro === item.id ? "active" : ""}`}
            onClick={() => setFiltro(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>
      <section className="card">
        <div className="section-head">
          <h2>Pacientes e alunos</h2>
          <span className="muted">{visible.length} cadastro(s)</span>
        </div>
        {visible.length === 0 ? (
          <p className="muted">Nenhum cadastro neste filtro.</p>
        ) : (
          <ul>
            {visible.map((patient) => (
              <li key={patient.id} className="person-row">
                <div>
                  <Link to={`/pacientes/${patient.id}`}>
                    <strong>{patient.name}</strong>
                  </Link>
                  <p className="muted" style={{ margin: "4px 0 0" }}>
                    {formatPhoneBR(patient.phone)}
                  </p>
                </div>
                <div className="row">
                  <span className={`badge ${patient.kind === "paciente" ? "alerta" : "info"}`}>
                    {personKindText(patient.kind)}
                  </span>
                  <span className={`badge ${patient.status === "ativo" ? "ok" : "neutro"}`}>
                    {patientStatusLabel[patient.status] ?? patient.status}
                  </span>
                  <Link to={`/prontuario/${patient.id}`}>
                    {patient.kind === "aluno" ? "Evolução" : "Prontuário"}
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
