import { FormEvent, useEffect, useState } from "react";
import { Navigate, NavLink, Route, Routes, useNavigate } from "react-router-dom";
import { api } from "./api";
import BackButton, { useAppHistory } from "./BackButton";
import { BrandLockup } from "./BrandMark";
import AgendaPage from "./pages/AgendaPage";
import FinancePage from "./pages/FinancePage";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/LoginPage";
import MessagesPage from "./pages/MessagesPage";
import CadastroPage from "./pages/CadastroPage";
import PatientDetailPage from "./pages/PatientDetailPage";
import PatientsPage from "./pages/PatientsPage";
import RecordDetailPage from "./pages/RecordDetailPage";
import RecordsPage from "./pages/RecordsPage";

const links = [
  { href: "/", label: "Início" },
  { href: "/agenda", label: "Agenda" },
  { href: "/cadastro", label: "Cadastro" },
  { href: "/pacientes", label: "Pacientes e alunos" },
  { href: "/prontuario", label: "Prontuário" },
  { href: "/financeiro", label: "Financeiro" },
  { href: "/mensagens", label: "Mensagens" },
];

type SessionUser = { usuario: string; nome: string };

export default function App() {
  const [user, setUser] = useState<SessionUser | null>(null);
  const [ready, setReady] = useState(false);
  const navigate = useNavigate();
  useAppHistory();

  useEffect(() => {
    api<{ usuario: string; nome?: string }>("/api/auth/me")
      .then((data) => setUser({ usuario: data.usuario, nome: data.nome || data.usuario }))
      .catch(() => setUser(null))
      .finally(() => setReady(true));
  }, []);

  async function logout(event: FormEvent) {
    event.preventDefault();
    await api("/api/auth/logout", { method: "POST" });
    setUser(null);
    navigate("/login");
  }

  if (!ready) {
    return <p className="loading">Preparando o estúdio…</p>;
  }

  return (
    <Routes>
      <Route
        path="/login"
        element={user ? <Navigate to="/" replace /> : <LoginPage onLogin={setUser} />}
      />
      <Route
        path="/*"
        element={
          user ? (
            <div className="shell">
              <aside className="sidebar">
                <BrandLockup />
                <nav>
                  {links.map((link) => (
                    <NavLink key={link.href} to={link.href} end={link.href === "/"}>
                      {link.label}
                    </NavLink>
                  ))}
                </nav>
                <form className="session-box" onSubmit={logout}>
                  <p>Conectado como {user.nome}</p>
                  <button className="linkish" type="submit">
                    Sair
                  </button>
                </form>
              </aside>
              <main className="main">
                <BackButton />
                <Routes>
                  <Route path="/" element={<HomePage nome={user.nome} />} />
                  <Route path="/agenda" element={<AgendaPage />} />
                  <Route path="/cadastro" element={<CadastroPage />} />
                  <Route path="/pacientes" element={<PatientsPage />} />
                  <Route path="/pacientes/:id" element={<PatientDetailPage />} />
                  <Route path="/prontuario" element={<RecordsPage />} />
                  <Route path="/prontuario/:id" element={<RecordDetailPage />} />
                  <Route path="/financeiro" element={<FinancePage />} />
                  <Route path="/mensagens" element={<MessagesPage />} />
                </Routes>
              </main>
            </div>
          ) : (
            <Navigate to="/login" replace />
          )
        }
      />
    </Routes>
  );
}
