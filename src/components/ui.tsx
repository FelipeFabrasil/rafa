import Link from "next/link";

export function PageHeader({
  title,
  description,
  action,
}: {
  title: string;
  description?: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-3xl font-semibold tracking-tight text-ink">{title}</h1>
        {description ? <p className="mt-1 max-w-2xl text-muted">{description}</p> : null}
      </div>
      {action}
    </div>
  );
}

export function Card({
  children,
  className = "",
}: {
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <section className={`rounded-2xl border border-line bg-card p-5 shadow-sm ${className}`}>
      {children}
    </section>
  );
}

export function Notice({
  tone = "ok",
  children,
}: {
  tone?: "ok" | "erro" | "aviso";
  children: React.ReactNode;
}) {
  const styles =
    tone === "erro"
      ? "border-clay/30 bg-clay/10 text-clay"
      : tone === "aviso"
        ? "border-gold/40 bg-gold/10 text-ink"
        : "border-sage/30 bg-sage/10 text-sage-dark";
  return <p className={`mb-4 rounded-xl border px-4 py-3 text-sm ${styles}`}>{children}</p>;
}

export function Badge({
  children,
  tone = "neutro",
}: {
  children: React.ReactNode;
  tone?: "neutro" | "ok" | "alerta" | "ruim" | "info";
}) {
  const styles = {
    neutro: "bg-line/70 text-ink",
    ok: "bg-sage/15 text-sage-dark",
    alerta: "bg-gold/20 text-ink",
    ruim: "bg-clay/15 text-clay",
    info: "bg-ink/5 text-ink",
  }[tone];
  return (
    <span className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${styles}`}>
      {children}
    </span>
  );
}

export function Field({
  label,
  children,
}: {
  label: string;
  children: React.ReactNode;
}) {
  return (
    <label className="block text-sm">
      <span className="mb-1 block font-medium text-ink">{label}</span>
      {children}
    </label>
  );
}

export const inputClass =
  "w-full rounded-xl border border-line bg-white px-3 py-2 text-ink outline-none focus:border-sage";

export function PrimaryButton({
  children,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      {...props}
      className={`rounded-xl bg-sage px-4 py-2 text-sm font-medium text-white hover:bg-sage-dark disabled:opacity-60 ${props.className ?? ""}`}
    >
      {children}
    </button>
  );
}

export function GhostButton({
  children,
  ...props
}: React.ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      {...props}
      className={`rounded-xl border border-line bg-white px-3 py-1.5 text-sm text-ink hover:border-sage ${props.className ?? ""}`}
    >
      {children}
    </button>
  );
}

export function TextLink({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <Link href={href} className="text-sm font-medium text-sage hover:underline">
      {children}
    </Link>
  );
}
