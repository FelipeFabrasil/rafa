import { FormEvent, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, Patient } from "../api";

export default function CadastroPage() {
  const navigate = useNavigate();
  const [erro, setErro] = useState("");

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
          <h1>Novo cadastro</h1>
          <p className="lead muted">
            Cadastre a pessoa e escolha se ela é paciente (fisioterapia) ou aluno (pilates).
          </p>
        </div>
        <Link className="btn" to="/pacientes">
          Ver pacientes e alunos
        </Link>
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      <section className="card">
        <h2>Dados do cadastro</h2>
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
  );
}
