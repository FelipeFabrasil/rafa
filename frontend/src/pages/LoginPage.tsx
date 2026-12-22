import { FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api, ApiError } from "../api";
import { BrandLockup } from "../BrandMark";

function EyeIcon({ hidden }: { hidden: boolean }) {
  if (hidden) {
    return (
      <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" focusable="false">
        <path
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
          d="M3 3l18 18M10.6 10.6A2 2 0 0 0 12 14a2 2 0 0 0 1.4-.6M9.9 5.2A9.8 9.8 0 0 1 12 5c5 0 8.5 4.2 9.5 6-.4.8-1.3 2.1-2.6 3.3M6.1 6.1C4.4 7.3 3.3 8.8 2.5 11c1 1.8 4.5 6 9.5 6 1.3 0 2.5-.3 3.6-.8"
        />
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" focusable="false">
      <path
        fill="none"
        stroke="currentColor"
        strokeWidth="1.8"
        strokeLinecap="round"
        strokeLinejoin="round"
        d="M2.5 12C3.5 10.2 7 6 12 6s8.5 4.2 9.5 6c-1 1.8-4.5 6-9.5 6s-8.5-4.2-9.5-6z"
      />
      <circle cx="12" cy="12" r="2.4" fill="none" stroke="currentColor" strokeWidth="1.8" />
    </svg>
  );
}

export default function LoginPage({ onLogin }: { onLogin: (user: string) => void }) {
  const navigate = useNavigate();
  const [erro, setErro] = useState("");
  const [senhaVisivel, setSenhaVisivel] = useState(false);
  const [recuperacaoAberta, setRecuperacaoAberta] = useState(false);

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
      navigate("/", { replace: true });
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
            <div className="field">
              <label htmlFor="senha">Senha</label>
              <div className="password-wrap">
                <input
                  id="senha"
                  name="senha"
                  type={senhaVisivel ? "text" : "password"}
                  defaultValue="rafa123"
                  autoComplete="current-password"
                />
                <button
                  className="password-toggle"
                  type="button"
                  aria-label={senhaVisivel ? "Ocultar senha" : "Mostrar senha"}
                  aria-pressed={senhaVisivel}
                  aria-controls="senha"
                  onClick={() => setSenhaVisivel((visivel) => !visivel)}
                >
                  <EyeIcon hidden={senhaVisivel} />
                </button>
              </div>
            </div>
            <button
              className="login-forgot"
              type="button"
              aria-expanded={recuperacaoAberta}
              aria-controls="recuperacao-senha"
              onClick={() => setRecuperacaoAberta((aberta) => !aberta)}
            >
              Esqueceu a senha
            </button>
            {recuperacaoAberta ? (
              <div className="notice aviso" id="recuperacao-senha" role="status">
                <p>
                  Este sistema usa um único acesso da equipe, configurado no servidor do estúdio.
                  Não há redefinição por e-mail.
                </p>
                <p>
                  Se a senha foi esquecida, peça a quem administra o sistema para conferir ou
                  trocar a senha da equipe no servidor. Depois, entre de novo nesta tela.
                </p>
              </div>
            ) : null}
            <button className="btn" type="submit">
              Entrar
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
