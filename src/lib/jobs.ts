import { runFeeReminders } from "./messages";
import { ensureDemoData } from "./seed";

const globalForJobs = globalThis as unknown as {
  rafaReminderTimer?: ReturnType<typeof setInterval>;
};

export function startReminderLoop() {
  if (globalForJobs.rafaReminderTimer) return;
  ensureDemoData();

  const tick = () => {
    runFeeReminders().catch((error) => {
      console.error("Falha ao processar lembretes de mensalidade:", error);
    });
  };

  // Primeira execução logo após o processo subir, para o estúdio ver o resultado.
  setTimeout(tick, 4000);
  globalForJobs.rafaReminderTimer = setInterval(tick, 15 * 60 * 1000);
}
