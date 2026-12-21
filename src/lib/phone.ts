export function digitsOnly(value: string): string {
  return value.replace(/\D/g, "");
}

/** Normaliza para o formato exigido pela Evolution API: DDI + DDD + número, só dígitos. */
export function normalizeWhatsAppNumber(phone: string): string | null {
  const digits = digitsOnly(phone);
  if (!digits) return null;
  if (digits.startsWith("55") && (digits.length === 12 || digits.length === 13)) {
    return digits;
  }
  if (digits.length === 10 || digits.length === 11) {
    return `55${digits}`;
  }
  return null;
}

export function formatPhoneBR(phone: string): string {
  const digits = digitsOnly(phone);
  const local = digits.startsWith("55") && digits.length >= 12 ? digits.slice(2) : digits;
  if (local.length === 11) {
    return `(${local.slice(0, 2)}) ${local.slice(2, 7)}-${local.slice(7)}`;
  }
  if (local.length === 10) {
    return `(${local.slice(0, 2)}) ${local.slice(2, 6)}-${local.slice(6)}`;
  }
  return phone;
}
