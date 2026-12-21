import { FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api, ApiError } from "../api";
import { BrandLockup } from "../BrandMark";

export default function LoginPage({ onLogin }: { onLogin: (user: string) => void }) {
  const navigate = useNavigate();
  const [erro, setErro] = useState("");

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const data = await api<{ usuario: string }>("/api/auth/login", {
        method: "POST",
        body: JSON.stringify({
          usuario: String(form.get("usuario") ?? ""),
          senha: String(form.get("senha") ?? ""),
        }),
      });
      onLogin(data.usuario);
      navigate("/");
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : "Usuário ou senha inválidos.");
    }
  }

  return (
    <div className="login-wrap">
      <div className="login-shell">
        <section className="login-panel">
          <BrandLockup />
          <h1>Movimento, cuidado e acolhimento no mesmo espaço.</h1>
          <p>
            Entre para acompanhar a agenda, o prontuário e as mensalidades do Studio Movimente,
            em Pilates, Fisioterapia e Estética.
          </p>
          <p className="login-address">Rafaela C. Magalhães, Santos 8, Porto · 41 3858 9053</p>
        </section>
        <section className="login-card">
          <p className="eyebrow">Acesso da equipe</p>
          <h2>Entrar</h2>
          <p className="muted">
            Demonstração: usuário <strong>equipe</strong> e senha <strong>rafa123</strong>.
          </p>
          {erro ? <p className="notice erro">{erro}</p> : null}
          <form className="stack" onSubmit={onSubmit}>
            <label className="field">
              <span>Usuário</span>
              <input name="usuario" defaultValue="equipe" autoComplete="username" />
            </label>
            <label className="field">
              <span>Senha</span>
              <input name="senha" type="password" defaultValue="rafa123" autoComplete="current-password" />
            </label>
            <button className="btn" type="submit">
              Entrar
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
