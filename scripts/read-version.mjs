#!/usr/bin/env node
/** Odczyt VERSION.toml. Użycie: node scripts/read-version.mjs [version|code|json] */
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const text = readFileSync(join(root, "VERSION.toml"), "utf8");
const version = text.match(/^\s*version\s*=\s*"([^"]+)"/m)?.[1];
const code = text.match(/^\s*android_version_code\s*=\s*(\d+)/m)?.[1];
if (!version || !code) {
  console.error("Nie udało się odczytać VERSION.toml");
  process.exit(1);
}
const arg = process.argv[2] || "version";
if (arg === "code") console.log(code);
else if (arg === "json") console.log(JSON.stringify({ version, android_version_code: Number(code) }));
else console.log(version);
