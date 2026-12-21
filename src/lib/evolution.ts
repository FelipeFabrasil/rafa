export type EvolutionConfig = {
  baseUrl: string;
  apiKey: string;
  instance: string;
};

export type EvolutionStatus = {
  configured: boolean;
  missing: string[];
  baseUrl: string | null;
  instance: string | null;
};

export function readEvolutionStatus(): EvolutionStatus {
  const baseUrl = process.env.EVOLUTION_BASE_URL?.trim() || "";
  const apiKey = process.env.EVOLUTION_API_KEY?.trim() || "";
  const instance = process.env.EVOLUTION_INSTANCE?.trim() || "";
  const missing: string[] = [];
  if (!baseUrl) missing.push("EVOLUTION_BASE_URL");
  if (!apiKey) missing.push("EVOLUTION_API_KEY");
  if (!instance) missing.push("EVOLUTION_INSTANCE");
  return {
    configured: missing.length === 0,
    missing,
    baseUrl: baseUrl || null,
    instance: instance || null,
  };
}

export function readEvolutionConfig(): EvolutionConfig | null {
  const status = readEvolutionStatus();
  if (!status.configured || !status.baseUrl || !status.instance) return null;
  return {
    baseUrl: status.baseUrl.replace(/\/$/, ""),
    apiKey: process.env.EVOLUTION_API_KEY!.trim(),
    instance: status.instance,
  };
}

export type SendResult =
  | { ok: true; providerId: string | null }
  | { ok: false; error: string };

export async function sendEvolutionText(
  number: string,
  text: string,
): Promise<SendResult> {
  const config = readEvolutionConfig();
  if (!config) {
    const missing = readEvolutionStatus().missing.join(", ");
    return {
      ok: false,
      error: `Evolution API não configurada. Defina ${missing} nas variáveis de ambiente.`,
    };
  }

  const url = `${config.baseUrl}/message/sendText/${encodeURIComponent(config.instance)}`;
  try {
    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: config.apiKey,
      },
      body: JSON.stringify({ number, text }),
      signal: AbortSignal.timeout(10000),
    });
    const raw = await response.text();
    if (!response.ok) {
      return {
        ok: false,
        error: `A Evolution API respondeu ${response.status}: ${raw.slice(0, 280) || "sem detalhes"}`,
      };
    }
    let providerId: string | null = null;
    try {
      const parsed = JSON.parse(raw) as { key?: { id?: string } };
      providerId = parsed.key?.id ?? null;
    } catch {
      providerId = null;
    }
    return { ok: true, providerId };
  } catch (error) {
    const message =
      error instanceof Error ? error.message : "Falha de rede ao contatar a Evolution API.";
    return { ok: false, error: message };
  }
}
