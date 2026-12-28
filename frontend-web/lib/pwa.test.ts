import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

/**
 * PWA zostaje tylko jako instalowalna powłoka offline — Web Push/VAPID
 * usunięte z weba w całości (skrzynka i WebSocket działają jak wcześniej).
 */
const webRoot = join(dirname(fileURLToPath(import.meta.url)), "..");
const read = (path: string) => readFileSync(join(webRoot, path), "utf8");

test("lib/pwa rejestruje service workera i nie ma subskrypcji push", () => {
  const pwa = read("lib/pwa.ts");
  assert.match(pwa, /registerServiceWorker/);
  assert.match(pwa, /navigator\.serviceWorker\.register\("\/sw\.js"/);
  assert.doesNotMatch(pwa, /PushManager|VAPID|webPush|WebPush|\/push\//);
  assert.equal(existsSync(join(webRoot, "lib/pwa-key.ts")), false);
});

test("komponent PWA nie pokazuje karty powiadomień w przeglądarce", () => {
  const component = read("components/pwa.tsx");
  assert.match(component, /ServiceWorkerRegister/);
  assert.doesNotMatch(component, /WebPushCard|Powiadomienia w przeglądarce/);
  assert.doesNotMatch(read("components/journal.tsx"), /WebPushCard/);
});

test("sesja nie synchronizuje ani nie wyłącza subskrypcji push", () => {
  const session = read("lib/session.tsx");
  assert.doesNotMatch(session, /syncWebPush|disableWebPush|from "\.\/pwa"/);
});

test("service worker to tylko powłoka offline, bez handlerów push", () => {
  const sw = read("public/sw.js");
  assert.match(sw, /offline\.html/);
  assert.doesNotMatch(sw, /"push"|notificationclick|pushsubscriptionchange|showNotification/);
  // HTML zalogowanych ekranów nie trafia do cache: kopia tylko dla stron publicznych.
  assert.match(sw, /PUBLIC_PAGES/);
  assert.match(sw, /response\.ok && publicPage/);
});

test("wylogowanie czyści cache API, offline i powłoki SW", () => {
  const session = read("lib/session.tsx");
  assert.match(session, /clearOfflineCache\(\)/);
  assert.match(session, /clearApiCache\(\)/);
  assert.match(session, /clearShellCaches\(\)/);
});
