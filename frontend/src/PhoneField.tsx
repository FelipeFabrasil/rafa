import { useEffect, useRef } from "react";

export function isPhoneError(message: string): boolean {
  return message.startsWith("Informe o WhatsApp com DDD");
}

type Props = {
  error: string;
  onChange: () => void;
  defaultValue?: string;
  required?: boolean;
};

export default function PhoneField({ error, onChange, defaultValue, required }: Props) {
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!error) return;
    input.current?.focus({ preventScroll: true });
    input.current?.scrollIntoView({ block: "center" });
  }, [error]);

  return (
    <div className="field">
      <label htmlFor="phone">WhatsApp (DDD + número)</label>
      <input
        ref={input}
        id="phone"
        name="phone"
        type="tel"
        placeholder="Ex.: 11 97000-0000"
        defaultValue={defaultValue}
        required={required}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? "phone-error" : undefined}
        onChange={onChange}
      />
      {error ? (
        <p id="phone-error" className="field-error" role="alert">
          {error}
        </p>
      ) : null}
    </div>
  );
}
