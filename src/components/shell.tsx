import Link from "next/link";
import { logoutAction } from "@/app/actions";

const links = [
  { href: "/", label: "Início" },
  { href: "/agenda", label: "Agenda" },
  { href: "/pacientes", label: "Pacientes" },
  { href: "/prontuario", label: "Prontuário" },
  { href: "/financeiro", label: "Financeiro" },
  { href: "/mensagens", label: "Mensagens" },
];

export function Shell({
  user,
  children,
}: {
  user: string;
  children: React.ReactNode;
}) {
  return (
    <div className="min-h-screen lg:grid lg:grid-cols-[240px_1fr]">
      <aside className="bg-sage-dark px-5 py-6 text-white">
        <p className="text-xs uppercase tracking-[0.2em] text-white/70">Estúdio</p>
        <p className="mt-1 text-2xl font-semibold">Rafa Pilates</p>
        <nav className="mt-8 flex flex-wrap gap-2 lg:flex-col">
          {links.map((link) => (
            <Link
              key={link.href}
              href={link.href}
              className="rounded-xl px-3 py-2 text-sm text-white/90 hover:bg-white/10"
            >
              {link.label}
            </Link>
          ))}
        </nav>
        <form action={logoutAction} className="mt-8">
          <p className="mb-2 text-xs text-white/70">Conectado como {user}</p>
          <button className="text-sm text-white underline-offset-2 hover:underline" type="submit">
            Sair
          </button>
        </form>
      </aside>
      <main className="px-4 py-6 sm:px-8">{children}</main>
    </div>
  );
}
