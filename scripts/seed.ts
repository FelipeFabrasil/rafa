import { seedDemoData } from "../src/lib/seed";

const result = seedDemoData({ force: true });
console.log(result.seeded ? "Dados de demonstração recriados." : "Nada a fazer.");
