import assert from "node:assert/strict";
import test from "node:test";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const webRoot = join(dirname(fileURLToPath(import.meta.url)), "..");

test("useApi istnieje i lista zawodników z niego korzysta", () => {
  const hook = readFileSync(join(webRoot, "lib/use-api.ts"), "utf8");
  assert.match(hook, /export function useApi/);
  assert.match(hook, /stale-while-revalidate|staleMs/);
  // Cache per konto i widok podglądu, czyszczony przy wylogowaniu.
  assert.match(hook, /offlineOwner/);
  assert.match(hook, /clearApiCache/);
  const athletes = readFileSync(join(webRoot, "components/coach/athletes.tsx"), "utf8");
  assert.match(athletes, /useApi<Athlete\[]>\("\/athletes"\)/);
});
