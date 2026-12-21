import { runFeeReminders } from "../src/lib/messages";
import { ensureDemoData } from "../src/lib/seed";

async function main() {
  ensureDemoData();
  const summary = await runFeeReminders();
  console.log(JSON.stringify(summary));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
