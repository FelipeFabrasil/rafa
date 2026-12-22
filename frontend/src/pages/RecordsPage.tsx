import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, EvolutionNote, Patient, PilatesEvolution } from "../api";
import { patientStatusLabel, personKindText } from "../format";

export default function RecordsPage() {
  const [patients, setPatients] = useState<Patient[]>([]);
  const [notes, setNotes] = useState<Record<number, EvolutionNote[]>>({});
  const [pilates, setPilates] = useState<Record<number, PilatesEvolution[]>>({});
  const [erro, setErro] = useState("");

  useEffect(() => {
    api<Patient[]>("/api/patients")
      .then(async (list) => {
        setPatients(list);
        const noteEntries = await Promise.all(
          list
            .filter((patient) => patient.kind !== "aluno")
            .map(async (patient) => [patient.id, await api<EvolutionNote[]>(`/api/patients/${patient.id}/notes`)] as const),
        );
        const pilatesEntries = await Promise.all(
          list
            .filter((patient) => patient.kind === "aluno")
            .map(
              async (patient) =>
                [patient.id, await api<PilatesEvolution[]>(`/api/patients/${patient.id}/pilates-evolutions`)] as const,
            ),
        );
        setNotes(Object.fromEntries(noteEntries));
        setPilates(Object.fromEntries(pilatesEntries));
      })
      .catch((error: Error) => setErro(error.message));
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <p className="eyebrow">Acompanhamento</p>
          <h1>Prontuário e evolução</h1>
          <p className="lead muted">
            Paciente de fisioterapia usa o prontuário clínico. Aluno de Pilates usa a ficha de evolução diária.
          </p>
        </div>
      </div>
      {erro ? <p className="notice erro">{erro}</p> : null}
      <section className="card">
        <ul>
          {patients.map((patient) => {
            const aluno = patient.kind === "aluno";
            const history = aluno ? (pilates[patient.id] ?? []) : (notes[patient.id] ?? []);
            const latest = history[0];
            const latestDate = aluno
              ? (latest as PilatesEvolution | undefined)?.sessionDate
              : (latest as EvolutionNote | undefined)?.recordedAt;
            return (
              <li key={patient.id} className="person-row">
                <div>
                  <Link to={`/prontuario/${patient.id}`}>
                    <strong>{patient.name}</strong>
                  </Link>
                  <p className="muted" style={{ margin: "4px 0 0" }}>
                    {latestDate
                      ? `Última evolução em ${latestDate.split("-").reverse().join("/")}`
                      : "Sem evolução registrada"}
                  </p>
                </div>
                <div className="row">
                  <span className={`badge ${patient.kind === "paciente" ? "alerta" : patient.kind === "aluno" ? "info" : "neutro"}`}>
                    {personKindText(patient.kind)}
                  </span>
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
