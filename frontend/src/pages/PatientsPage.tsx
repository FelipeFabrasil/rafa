import { FormEvent, useEffect, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, Patient } from "../api";
import { formatPhoneBR, patientStatusLabel, personKindText } from "../format";

export default function PatientsPage() {
  const navigate = useNavigate();
  const [patients, setPatients] = useState<Patient[]>([]);
  const [filtro, setFiltro] = useState("todos");
  const [erro, setErro] = useState("");

  async function load() {
    setPatients(await api<Patient[]>("/api/patients"));
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, []);

  const visible = useMemo(
    () => patients.filter((patient) => (filtro === "todos" ? true : (patient.kind ?? "sem") === filtro)),
    [patients, filtro],
  );

  async function createPatient(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const created = await api<Patient>("/api/patients", {
        method: "POST",
        body: JSON.stringify({
          name: String(form.get("name") ?? ""),
          phone: String(form.get("phone") ?? ""),
          email: String(form.get("email") ?? ""),
          birthDate: String(form.get("birthDate") ?? ""),
          anamnesis: String(form.get("anamnesis") ?? ""),
          kind: String(form.get("kind") ?? ""),
          mensalidade: String(form.get("mensalidade") ?? "320"),
          vencimento: String(form.get("vencimento") ?? "10"),
        }),
      });
      navigate(`/pacientes/${created.id}`);
    } catch (error) {
      setErro(error instanceof Error ? error.message : "Não foi possível cadastrar.");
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
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      <div className="toolbar">
        {[
          { id: "todos", label: "Todos" },
          { id: "paciente", label: "Pacientes" },
          { id: "aluno", label: "Alunos" },
          { id: "sem", label: "Sem tipo" },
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
      <div className="patients-layout">
        <section className="card">
          <div className="section-head">
            <h2>Cadastros</h2>
            <span className="muted">{visible.length} cadastro(s)</span>
          </div>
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
                  <span className={`badge ${patient.kind === "paciente" ? "alerta" : patient.kind === "aluno" ? "info" : "neutro"}`}>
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
        </section>
        <section className="card">
          <h2>Novo cadastro</h2>
          <form className="stack" onSubmit={createPatient}>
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
            <label className="field">
              <span>Nome</span>
              <input name="name" required />
            </label>
            <label className="field">
              <span>WhatsApp</span>
              <input name="phone" placeholder="11900000000" required />
            </label>
            <label className="field">
              <span>E-mail</span>
              <input name="email" type="email" />
            </label>
            <label className="field">
              <span>Nascimento</span>
              <input name="birthDate" type="date" />
            </label>
            <label className="field">
              <span>Anamnese inicial</span>
              <textarea name="anamnesis" rows={3} />
            </label>
            <label className="field">
              <span>Mensalidade (R$)</span>
              <input name="mensalidade" defaultValue="320" />
            </label>
            <label className="field">
              <span>Dia de vencimento</span>
              <input name="vencimento" type="number" min={1} max={28} defaultValue={10} />
            </label>
            <button className="btn" type="submit">
              Cadastrar
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
