import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api, Patient } from "../api";
import { formatDateBR, formatPhoneBR } from "../format";

export default function PatientDetailPage() {
  const { id } = useParams();
  const [patient, setPatient] = useState<Patient | null>(null);
  const [erro, setErro] = useState("");

  useEffect(() => {
    api<Patient>(`/api/patients/${id}`)
      .then(setPatient)
      .catch((error: Error) => setErro(error.message));
  }, [id]);

  if (erro) return <p className="notice erro">{erro}</p>;
  if (!patient) return <p className="muted">Carregando paciente…</p>;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{patient.name}</h1>
          <p className="muted">Ficha do paciente. A evolução clínica fica no prontuário.</p>
        </div>
        <Link className="btn" to={`/prontuario/${patient.id}`}>
          Abrir prontuário
        </Link>
      </div>
      <section className="card">
        <span className={`badge ${patient.status === "ativo" ? "ok" : "neutro"}`}>{patient.status}</span>
        <div className="grid-2" style={{ marginTop: 16 }}>
          <div>
            <p className="muted">WhatsApp</p>
            <p>{formatPhoneBR(patient.phone)}</p>
          </div>
          <div>
            <p className="muted">E-mail</p>
            <p>{patient.email || "—"}</p>
          </div>
          <div>
            <p className="muted">Nascimento</p>
            <p>{patient.birthDate ? formatDateBR(patient.birthDate) : "—"}</p>
          </div>
          <div>
            <p className="muted">Evoluções registradas</p>
            <p>{patient.notesCount ?? 0}</p>
          </div>
        </div>
        <p className="muted">Anamnese</p>
        <p style={{ whiteSpace: "pre-wrap" }}>{patient.anamnesis || "Ainda não registrada."}</p>
      </section>
    </div>
  );
}
