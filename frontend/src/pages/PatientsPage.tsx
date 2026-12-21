import { FormEvent, useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, Patient } from "../api";
import { formatPhoneBR, patientStatusLabel } from "../format";

export default function PatientsPage() {
  const navigate = useNavigate();
  const [patients, setPatients] = useState<Patient[]>([]);
  const [erro, setErro] = useState("");

  async function load() {
    setPatients(await api<Patient[]>("/api/patients"));
  }

  useEffect(() => {
    load().catch((error: Error) => setErro(error.message));
  }, []);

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
          <h1>Pacientes</h1>
          <p className="lead muted">Cadastro usado pela agenda, pelo prontuário e pelas mensalidades.</p>
        </div>
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      <div className="patients-layout">
        <section className="card">
          <div className="section-head">
            <h2>Alunos</h2>
            <span className="muted">{patients.length} cadastro(s)</span>
          </div>
          <ul>
            {patients.map((patient) => (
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
                  <span className={`badge ${patient.status === "ativo" ? "ok" : "neutro"}`}>
                    {patientStatusLabel[patient.status] ?? patient.status}
                  </span>
                  <Link to={`/prontuario/${patient.id}`}>Prontuário</Link>
                </div>
              </li>
            ))}
          </ul>
        </section>
        <section className="card">
          <h2>Novo paciente</h2>
          <form className="stack" onSubmit={createPatient}>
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
