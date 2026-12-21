import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, EvolutionNote, Patient } from "../api";
import { patientStatusLabel } from "../format";

export default function RecordsPage() {
  const [patients, setPatients] = useState<Patient[]>([]);
  const [notes, setNotes] = useState<Record<number, EvolutionNote[]>>({});
  const [erro, setErro] = useState("");

  useEffect(() => {
    api<Patient[]>("/api/patients")
      .then(async (list) => {
        setPatients(list);
        const entries = await Promise.all(
          list.map(async (patient) => [patient.id, await api<EvolutionNote[]>(`/api/patients/${patient.id}/notes`)] as const),
        );
        setNotes(Object.fromEntries(entries));
      })
      .catch((error: Error) => setErro(error.message));
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Cuidado clínico</p>
          <h1>Prontuário</h1>
          <p className="lead muted">Evolução clínica de cada paciente, com anamnese e registros ao longo do tempo.</p>
        </div>
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      <section className="card">
        <ul>
          {patients.map((patient) => {
            const history = notes[patient.id] ?? [];
            const latest = history[0];
            return (
              <li key={patient.id} className="person-row">
                <div>
                  <Link to={`/prontuario/${patient.id}`}>
                    <strong>{patient.name}</strong>
                  </Link>
                  <p className="muted" style={{ margin: "4px 0 0" }}>
                    {latest
                      ? `Última evolução em ${latest.recordedAt.split("-").reverse().join("/")}`
                      : "Sem evolução registrada"}
                  </p>
                </div>
                <div className="row">
                  <span className={`badge ${patient.status === "ativo" ? "ok" : "neutro"}`}>
                    {patientStatusLabel[patient.status] ?? patient.status}
                  </span>
                  <span className="badge info">{history.length} registro(s)</span>
                </div>
              </li>
            );
          })}
        </ul>
      </section>
    </div>
  );
}
