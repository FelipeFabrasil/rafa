type BrandMarkProps = {
  className?: string;
  title?: string;
};

export function BrandMark({ className, title = "Studio Movimente" }: BrandMarkProps) {
  return (
    <svg className={className} viewBox="0 0 80 80" role="img" aria-label={title}>
      <path
        d="M17 58C8 46 10 28 22 18c12-10 32-8 42 6"
        fill="none"
        stroke="#c49298"
        strokeWidth="2.6"
        strokeLinecap="round"
      />
      <path
        d="M46 16c5 1 8 5 7 10-4-1-7-4-7-10z"
        fill="#c49298"
      />
      <circle cx="38" cy="23" r="6.2" fill="#3d9a92" />
      <path
        d="M33 31c-2 8 1 14 8 16 3 1 4 4 3 8"
        fill="none"
        stroke="#3d9a92"
        strokeWidth="7.2"
        strokeLinecap="round"
      />
      <path
        d="M44 33c7-1 12-7 13-14"
        fill="none"
        stroke="#c49298"
        strokeWidth="3.1"
        strokeLinecap="round"
      />
      <path
        d="M27 51c7 3 14 1 20-4"
        fill="none"
        stroke="#3d9a92"
        strokeWidth="5.4"
        strokeLinecap="round"
      />
      <path
        d="M24 56c-2 4 1 7 6 6"
        fill="none"
        stroke="#3d9a92"
        strokeWidth="4.4"
        strokeLinecap="round"
      />
      <path
        d="M20 64c11-8 28-8 42-1"
        fill="none"
        stroke="#7eb8ae"
        strokeWidth="4.2"
        strokeLinecap="round"
      />
    </svg>
  );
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
