import { FormEvent, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api, Patient } from "../api";
import PhoneField, { isPhoneError } from "../PhoneField";
import { formatDateBR, parseMoneyCents, todayISO } from "../format";

function clampDueDay(value: string): number | null {
  const day = Number(value);
  if (!Number.isInteger(day) || day < 1 || day > 28) return null;
  return day;
}

function pad(day: number): string {
  return String(day).padStart(2, "0");
}

function nextCompetence(competence: string): string {
  const [year, month] = competence.split("-").map(Number);
  if (month === 12) return `${year + 1}-01`;
  return `${year}-${pad(month + 1)}`;
}

function dueHelpText(today: string, dueDay: number | null, monthPaid: boolean): string | null {
  if (dueDay == null) return null;
  const competence = today.slice(0, 7);
  const dueThisMonth = `${competence}-${pad(dueDay)}`;
  if (dueThisMonth >= today) return null;
  const start = `Hoje é ${formatDateBR(today)} e o dia ${dueDay} deste mês já passou.`;
  if (monthPaid) {
    return `${start} Como a mensalidade deste mês já foi paga, a próxima cobrança começa no mês seguinte:`;
  }
  return `${start} Se a mensalidade deste mês não foi paga, a primeira cobrança começa no mês seguinte:`;
}

export default function CadastroPage() {
  const navigate = useNavigate();
  const [erro, setErro] = useState("");
  const [erroTelefone, setErroTelefone] = useState("");
  const [vencimento, setVencimento] = useState("10");
  const [mensalidadePaga, setMensalidadePaga] = useState(false);
  const today = todayISO();
  const dueDay = clampDueDay(vencimento);
  const help = useMemo(() => dueHelpText(today, dueDay, mensalidadePaga), [today, dueDay, mensalidadePaga]);
  const firstDue =
    dueDay == null
      ? ""
      : `${dueDay < Number(today.slice(8, 10)) ? nextCompetence(today.slice(0, 7)) : today.slice(0, 7)}-${pad(dueDay)}`;

  async function createPatient(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setErro("");
    setErroTelefone("");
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
          mensalidadePaga,
        }),
      });
      navigate(`/pacientes/${created.id}`);
    } catch (error) {
      const message = error instanceof Error ? error.message : "Não foi possível cadastrar.";
      if (isPhoneError(message)) setErroTelefone(message);
      else setErro(message);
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
          <PhoneField error={erroTelefone} onChange={() => setErroTelefone("")} required />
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
            <input
              name="mensalidade"
              defaultValue="320"
              onChange={(event) =>
                event.target.setCustomValidity(
                  parseMoneyCents(event.target.value) === null ? "Informe um valor, por exemplo 320,00." : "",
                )
              }
            />
          </label>
          <label className="field">
            <span>Dia de vencimento</span>
            <input
              name="vencimento"
              type="number"
              min={1}
              max={28}
              value={vencimento}
              onChange={(event) => setVencimento(event.target.value)}
            />
          </label>
          {help ? (
            <p className="cadastro-due-help">
              {help} <strong>{formatDateBR(firstDue)}</strong>
            </p>
          ) : null}
          <label className={`cadastro-paid${mensalidadePaga ? " on" : ""}`}>
            <input
              type="checkbox"
              checked={mensalidadePaga}
              onChange={(event) => setMensalidadePaga(event.target.checked)}
            />
            <span>A mensalidade deste mês já foi paga</span>
          </label>
          <button className="btn" type="submit">
            Cadastrar
          </button>
        </form>
      </section>
    </div>
  );
}
