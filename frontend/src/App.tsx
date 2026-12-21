import { FormEvent, useEffect, useState } from "react";
import { Navigate, NavLink, Route, Routes, useNavigate } from "react-router-dom";
import { api } from "./api";
import AgendaPage from "./pages/AgendaPage";
import FinancePage from "./pages/FinancePage";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/LoginPage";
import MessagesPage from "./pages/MessagesPage";
import PatientDetailPage from "./pages/PatientDetailPage";
import PatientsPage from "./pages/PatientsPage";
import RecordDetailPage from "./pages/RecordDetailPage";
import RecordsPage from "./pages/RecordsPage";

const links = [
  { href: "/", label: "Início" },
  { href: "/agenda", label: "Agenda" },
  { href: "/pacientes", label: "Pacientes" },
  { href: "/prontuario", label: "Prontuário" },
  { href: "/financeiro", label: "Financeiro" },
  { href: "/mensagens", label: "Mensagens" },
];

export default function App() {
  const [user, setUser] = useState<string | null>(null);
  const [ready, setReady] = useState(false);
  const navigate = useNavigate();

  useEffect(() => {
    api<{ usuario: string }>("/api/auth/me")
      .then((data) => setUser(data.usuario))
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
    return <p className="main">Carregando…</p>;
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
                <p style={{ margin: 0, letterSpacing: "0.2em", fontSize: 12, opacity: 0.7 }}>ESTÚDIO</p>
                <p style={{ margin: "4px 0 0", fontSize: 28, fontWeight: 700 }}>Rafa Pilates</p>
                <nav>
                  {links.map((link) => (
                    <NavLink key={link.href} to={link.href} end={link.href === "/"}>
                      {link.label}
                    </NavLink>
                  ))}
                </nav>
                <form onSubmit={logout} style={{ marginTop: 32 }}>
                  <p style={{ margin: "0 0 8px", fontSize: 12, opacity: 0.7 }}>Conectado como {user}</p>
                  <button className="linkish" type="submit">
                    Sair
                  </button>
                </form>
              </aside>
              <main className="main">
                <Routes>
                  <Route path="/" element={<HomePage />} />
                  <Route path="/agenda" element={<AgendaPage />} />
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
