import assert from "node:assert/strict";
import { readFileSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

/**
 * Smoke platformy uruchamiany w istniejącym jobie web CI (pnpm test):
 * powłoka PWA (tylko offline, bez Web Push) i zgodność wersji w repo.
 * Pełny przepływ API (logowanie/plan/powiadomienie/zawody) pokrywa
 * backend/tests/e2e_flow.rs — patrz docs/CI-E2E.md.
 */
const webRoot = join(dirname(fileURLToPath(import.meta.url)), "..");
const repoRoot = join(webRoot, "..");
const read = (path: string) => readFileSync(join(repoRoot, path), "utf8");

test("PWA: manifest, service worker i strona offline istnieją", () => {
  assert.ok(existsSync(join(webRoot, "app/manifest.ts")));
  assert.ok(existsSync(join(webRoot, "public/offline.html")));
  assert.ok(existsSync(join(webRoot, "public/brand/icon.svg")));
  const sw = read("frontend-web/public/sw.js");
  assert.match(sw, /addEventListener\("install"/);
  assert.match(sw, /addEventListener\("fetch"/);
  // Bez Web Push: żadnych handlerów powiadomień w service workerze.
  assert.doesNotMatch(sw, /addEventListener\("push"/);
  assert.doesNotMatch(sw, /notificationclick|pushsubscriptionchange|showNotification/);
  assert.match(sw, /offline\.html/);
  // API nigdy nie trafia do cache service workera.
  assert.match(sw, /startsWith\("\/api\/"\)/);
  const manifest = read("frontend-web/app/manifest.ts");
  assert.match(manifest, /display: "standalone"/);
  assert.match(manifest, /start_url: "\/today"/);
});

test("wersje: VERSION.toml, Cargo.toml i package.json są zgodne", () => {
  const versionToml = read("VERSION.toml");
  const version = versionToml.match(/^\s*version\s*=\s*"([^"]+)"/m)?.[1];
  assert.ok(version);
  assert.match(read("backend/Cargo.toml"), new RegExp(`^version = "${version}"`, "m"));
  const pkg = JSON.parse(read("frontend-web/package.json")) as { version: string };
  assert.equal(pkg.version, version);
});

test("osobne kody aplikacji Android i minimalne wersje w VERSION.toml", () => {
  const versionToml = read("VERSION.toml");
  const code = (key: string) =>
    Number(versionToml.match(new RegExp(`^\\s*${key}\\s*=\\s*(\\d+)`, "m"))?.[1]);
  const athlete = code("athlete_android_version_code");
  const trainer = code("trainer_android_version_code");
  assert.ok(athlete >= 29, `kod zawodnika ${athlete}`);
  assert.ok(trainer >= 29, `kod trenera ${trainer}`);
  assert.ok(code("min_athlete_android_version_code") <= athlete);
  assert.ok(code("min_trainer_android_version_code") <= trainer);
  // Gradle każdej aplikacji czyta własny klucz.
  assert.match(read("android-app/app/build.gradle.kts"), /athlete_android_version_code/);
  assert.match(read("android-app/trainer-app/build.gradle.kts"), /trainer_android_version_code/);
});
