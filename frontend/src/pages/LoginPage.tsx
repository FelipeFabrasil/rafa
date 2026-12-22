import { FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api, ApiError } from "../api";
import { BrandLockup } from "../BrandMark";

type SessionInfo = { usuario: string; nome: string; primeiroAcesso?: boolean };
type Tela = "entrar" | "primeiro" | "criar" | "recuperar";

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

function PasswordField({
  id,
  name,
  label,
  autoComplete,
  defaultValue,
  visible,
  onToggle,
}: {
  id: string;
  name: string;
  label: string;
  autoComplete: string;
  defaultValue?: string;
  visible: boolean;
  onToggle: () => void;
}) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="password-wrap">
        <input
          id={id}
          name={name}
          type={visible ? "text" : "password"}
          defaultValue={defaultValue}
          autoComplete={autoComplete}
        />
        <button
          className="password-toggle"
          type="button"
          aria-label={visible ? "Ocultar senha" : "Mostrar senha"}
          aria-pressed={visible}
          aria-controls={id}
          onClick={onToggle}
        >
          <EyeIcon hidden={visible} />
        </button>
      </div>
    </div>
  );
}

export default function LoginPage({
  onLogin,
}: {
  onLogin: (session: { usuario: string; nome: string }) => void;
}) {
  const navigate = useNavigate();
  const [tela, setTela] = useState<Tela>("entrar");
  const [erro, setErro] = useState("");
  const [senhaVisivel, setSenhaVisivel] = useState(false);
  const [codigoVisivel, setCodigoVisivel] = useState(false);
  const [novaVisivel, setNovaVisivel] = useState(false);
  const [recuperacaoAberta, setRecuperacaoAberta] = useState(false);
  const [usuarioAtual, setUsuarioAtual] = useState("equipe");
  const [codigoGuardado, setCodigoGuardado] = useState("");

  function entrarNaSessao(data: SessionInfo) {
    onLogin({ usuario: data.usuario, nome: data.nome || data.usuario });
    navigate("/", { replace: true });
  }

  function abrirTela(proxima: Tela) {
    setErro("");
    setRecuperacaoAberta(false);
    setSenhaVisivel(false);
    setCodigoVisivel(false);
    setNovaVisivel(false);
    setTela(proxima);
  }

  async function onSubmitLogin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const usuario = String(form.get("usuario") ?? "").trim();
    const senha = String(form.get("senha") ?? "");
    setUsuarioAtual(usuario);
    try {
      const data = await api<SessionInfo>("/api/auth/login", {
        method: "POST",
        body: JSON.stringify({ usuario, senha }),
      });
      if (data.primeiroAcesso) {
        setCodigoGuardado(senha);
        abrirTela("criar");
        return;
      }
      entrarNaSessao(data);
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : "Usuário ou senha inválidos.");
    }
  }

  async function onSubmitPrimeiro(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const usuario = String(form.get("usuario") ?? "").trim();
    const codigo = String(form.get("codigo") ?? "").trim();
    setUsuarioAtual(usuario);
    try {
      const data = await api<SessionInfo>("/api/auth/login", {
        method: "POST",
        body: JSON.stringify({ usuario, senha: codigo }),
      });
      if (!data.primeiroAcesso) {
        setErro("A senha já foi criada. Entre com usuário e senha.");
        return;
      }
      setCodigoGuardado(codigo);
      abrirTela("criar");
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : "Não foi possível conferir o código.");
    }
  }

  async function onSubmitCriar(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const data = await api<SessionInfo>("/api/auth/primeiro-acesso", {
        method: "POST",
        body: JSON.stringify({
          usuario: usuarioAtual || "rafaela",
          codigo: codigoGuardado,
          senha: String(form.get("senha") ?? ""),
          confirmacao: String(form.get("confirmacao") ?? ""),
        }),
      });
      setCodigoGuardado("");
      entrarNaSessao(data);
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : "Não foi possível criar a senha.");
    }
  }

  async function onSubmitRecuperar(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    try {
      const data = await api<SessionInfo>("/api/auth/redefinir-senha", {
        method: "POST",
        body: JSON.stringify({
          usuario: String(form.get("usuario") ?? "").trim(),
          codigo: String(form.get("codigo") ?? "").trim(),
          senha: String(form.get("senha") ?? ""),
          confirmacao: String(form.get("confirmacao") ?? ""),
        }),
      });
      entrarNaSessao(data);
    } catch (error) {
      setErro(error instanceof ApiError ? error.message : "Não foi possível redefinir a senha.");
    }
  }

  const titulo =
    tela === "primeiro"
      ? "Primeiro acesso"
      : tela === "criar"
        ? "Crie sua senha"
        : tela === "recuperar"
          ? "Redefinir senha"
          : "Entrar";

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
          <h2>{titulo}</h2>
          {tela === "entrar" ? (
            <p className="muted">
              Demonstração: usuário <strong>equipe</strong> e senha <strong>rafa123</strong>.
            </p>
          ) : null}
          {tela === "primeiro" || tela === "criar" || tela === "recuperar" ? (
            <p className="muted">
              <strong>Rafaela Cardoso Magalhães</strong>
              {tela === "primeiro"
                ? " — use o código de primeiro acesso e depois crie a sua senha."
                : tela === "criar"
                  ? " — o código foi aceito. Agora escolha a senha que você vai usar daqui para frente."
                  : " — informe o código de acesso e escolha uma senha nova."}
            </p>
          ) : null}
          {erro ? <p className="notice erro">{erro}</p> : null}

          {tela === "entrar" ? (
            <form className="stack" onSubmit={onSubmitLogin}>
              <label className="field">
                <span>Usuário</span>
                <input
                  name="usuario"
                  defaultValue={usuarioAtual}
                  autoComplete="username"
                  onChange={(event) => setUsuarioAtual(event.target.value)}
                />
              </label>
              <PasswordField
                id="senha"
                name="senha"
                label="Senha"
                autoComplete="current-password"
                defaultValue="rafa123"
                visible={senhaVisivel}
                onToggle={() => setSenhaVisivel((visivel) => !visivel)}
              />
              <button
                className="login-forgot"
                type="button"
                aria-expanded={recuperacaoAberta}
                aria-controls="recuperacao-senha"
                onClick={() => {
                  setErro("");
                  setRecuperacaoAberta((aberta) => !aberta);
                }}
              >
                Esqueceu a senha
              </button>
              {recuperacaoAberta ? (
                <div className="notice aviso" id="recuperacao-senha" role="status">
                  {usuarioAtual.trim().toLowerCase() === "rafaela" ? (
                    <>
                      <p>
                        Para a conta de Rafaela Cardoso Magalhães, a senha é redefinida com o
                        código de acesso. Não há redefinição por e-mail.
                      </p>
                      <button
                        className="btn"
                        type="button"
                        onClick={() => abrirTela("recuperar")}
                      >
                        Redefinir com o código
                      </button>
                    </>
                  ) : (
                    <>
                      <p>
                        O acesso da equipe é configurado no servidor do estúdio. Não há
                        redefinição por e-mail.
                      </p>
                      <p>
                        Se a senha da equipe foi esquecida, peça a quem administra o sistema para
                        conferir ou trocar essa senha no servidor. Depois, entre de novo nesta
                        tela.
                      </p>
                      <button
                        className="login-forgot"
                        type="button"
                        onClick={() => abrirTela("recuperar")}
                      >
                        Redefinir a senha de Rafaela Cardoso Magalhães
                      </button>
                    </>
                  )}
                </div>
              ) : null}
              <button className="btn" type="submit">
                Entrar
              </button>
              <button className="login-forgot" type="button" onClick={() => abrirTela("primeiro")}>
                Primeiro acesso
              </button>
            </form>
          ) : null}

          {tela === "primeiro" ? (
            <form className="stack" onSubmit={onSubmitPrimeiro}>
              <label className="field">
                <span>Usuário</span>
                <input name="usuario" defaultValue="rafaela" autoComplete="username" />
              </label>
              <PasswordField
                id="codigo"
                name="codigo"
                label="Código de primeiro acesso"
                autoComplete="one-time-code"
                visible={codigoVisivel}
                onToggle={() => setCodigoVisivel((visivel) => !visivel)}
              />
              <button className="btn" type="submit">
                Continuar
              </button>
              <button className="login-forgot" type="button" onClick={() => abrirTela("entrar")}>
                Voltar ao login
              </button>
            </form>
          ) : null}

          {tela === "criar" ? (
            <form className="stack" onSubmit={onSubmitCriar}>
              <PasswordField
                id="nova-senha"
                name="senha"
                label="Nova senha"
                autoComplete="new-password"
                visible={novaVisivel}
                onToggle={() => setNovaVisivel((visivel) => !visivel)}
              />
              <label className="field">
                <span>Confirmar senha</span>
                <input name="confirmacao" type="password" autoComplete="new-password" />
              </label>
              <button className="btn" type="submit">
                Salvar senha e entrar
              </button>
              <button className="login-forgot" type="button" onClick={() => abrirTela("entrar")}>
                Voltar ao login
              </button>
            </form>
          ) : null}

          {tela === "recuperar" ? (
            <form className="stack" onSubmit={onSubmitRecuperar}>
              <label className="field">
                <span>Usuário</span>
                <input name="usuario" defaultValue="rafaela" autoComplete="username" />
              </label>
              <PasswordField
                id="codigo-recuperacao"
                name="codigo"
                label="Código de acesso"
                autoComplete="one-time-code"
                visible={codigoVisivel}
                onToggle={() => setCodigoVisivel((visivel) => !visivel)}
              />
              <PasswordField
                id="senha-recuperacao"
                name="senha"
                label="Nova senha"
                autoComplete="new-password"
                visible={novaVisivel}
                onToggle={() => setNovaVisivel((visivel) => !visivel)}
              />
              <label className="field">
                <span>Confirmar senha</span>
                <input name="confirmacao" type="password" autoComplete="new-password" />
              </label>
              <button className="btn" type="submit">
                Salvar nova senha e entrar
              </button>
              <button className="login-forgot" type="button" onClick={() => abrirTela("entrar")}>
                Voltar ao login
              </button>
            </form>
          ) : null}
        </section>
      </div>
    </div>
  );
}
