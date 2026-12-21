type BrandMarkProps = {
  className?: string;
  title?: string;
};

export function BrandMark({ className, title = "Studio Movimente" }: BrandMarkProps) {
  return <img className={className} src="/logo-movimente.png" alt={title} />;
}

export function BrandLockup() {
  return (
    <div className="brand-lockup">
      <BrandMark className="brand-mark" />
      <div>
        <p className="brand-kicker">Studio</p>
        <p className="brand-name">Movimente</p>
        <p className="brand-services">Pilates · Fisioterapia · Estética</p>
      </div>
    </div>
  );
}
