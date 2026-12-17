#!/usr/bin/env node
/**
 * Odczyt VERSION.toml.
 * Użycie: node scripts/read-version.mjs
 *   [version|code|athlete-code|trainer-code|min-athlete-code|min-trainer-code|json]
 * `code` to historyczny alias kodu aplikacji zawodnika (workflow Release).
 */
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const text = readFileSync(join(root, "VERSION.toml"), "utf8");
const read = (key) => text.match(new RegExp(`^\\s*${key}\\s*=\\s*(\\d+)`, "m"))?.[1];
const version = text.match(/^\s*version\s*=\s*"([^"]+)"/m)?.[1];
const athlete = read("athlete_android_version_code");
const trainer = read("trainer_android_version_code");
const minAthlete = read("min_athlete_android_version_code");
const minTrainer = read("min_trainer_android_version_code");
if (!version || !athlete || !trainer || !minAthlete || !minTrainer) {
  console.error("Nie udało się odczytać VERSION.toml (wersja i kody obu aplikacji)");
  process.exit(1);
}
const arg = process.argv[2] || "version";
const values = {
  version,
  code: athlete,
  "athlete-code": athlete,
  "trainer-code": trainer,
  "min-athlete-code": minAthlete,
  "min-trainer-code": minTrainer,
};
if (arg === "json") {
  console.log(
    JSON.stringify({
      version,
      athlete_android_version_code: Number(athlete),
      trainer_android_version_code: Number(trainer),
      min_athlete_android_version_code: Number(minAthlete),
      min_trainer_android_version_code: Number(minTrainer),
    }),
  );
} else if (values[arg]) console.log(values[arg]);
else {
  console.error(`Nieznany argument: ${arg}`);
  process.exit(1);
}
