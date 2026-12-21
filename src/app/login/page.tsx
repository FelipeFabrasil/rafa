import { loginAction } from "@/app/actions";
import { Card, Field, Notice, PrimaryButton, inputClass } from "@/components/ui";

export default async function LoginPage({
  searchParams,
}: {
  searchParams: Promise<{ erro?: string }>;
}) {
  const params = await searchParams;
  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <Card className="w-full max-w-md">
        <p className="text-xs uppercase tracking-[0.2em] text-sage">Rafa Pilates</p>
        <h1 className="mt-2 text-3xl font-semibold">Entrar</h1>
        <p className="mt-2 text-sm text-muted">
          Acesso da equipe do estúdio. Demonstração: usuário <strong>equipe</strong> e senha{" "}
          <strong>rafa123</strong>.
        </p>
        {params.erro ? <div className="mt-4"><Notice tone="erro">Usuário ou senha inválidos.</Notice></div> : null}
        <form action={loginAction} className="mt-5 space-y-4">
          <Field label="Usuário">
            <input className={inputClass} name="usuario" defaultValue="equipe" autoComplete="username" />
          </Field>
          <Field label="Senha">
            <input
              className={inputClass}
              name="senha"
              type="password"
              defaultValue="rafa123"
              autoComplete="current-password"
            />
          </Field>
          <PrimaryButton type="submit">Entrar</PrimaryButton>
        </form>
      </Card>
    </div>
  );
}
