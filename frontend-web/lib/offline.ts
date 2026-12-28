/**
 * Cache odczytu offline weba (1.4.0): ostatnie odpowiedzi GET API są
 * czytelne bez sieci. Wpisy należą do konta (owner) i widoku podglądu;
 * wylogowanie i zmiana konta czyszczą cache, więc cudze dane nie
 * wyciekają na wspólnym urządzeniu. Zapisy (POST/PATCH/...) nigdy nie
 * idą z cache — offline kończą się czytelnym błędem, bez martwych opcji.
 */

export type OfflineEntry = {
  owner: string;
  at: number;
  data: unknown;
};

const PREFIX = "slavsztanga.offline:";
const OWNER_KEY = "slavsztanga.offline-owner";

export function offlineKey(path: string, view: string | null): string {
  return `${PREFIX}${view ?? ""}:${path}`;
}

/**
 * Tylko odczyty danych; auth, strumienie i endpointy admina nigdy nie
 * trafiają do cache offline (dane platformy nie zostają na urządzeniu).
 */
export function shouldCacheGet(path: string): boolean {
  const clean = path.split("?")[0];
  return (
    !clean.startsWith("/auth/") &&
    !clean.startsWith("/admin/") &&
    clean !== "/admin" &&
    clean !== "/ws" &&
    !clean.startsWith("/ws/")
  );
}

export function parseEntry(raw: string | null): OfflineEntry | null {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as Partial<OfflineEntry>;
    if (typeof parsed.owner !== "string" || typeof parsed.at !== "number") return null;
    return { owner: parsed.owner, at: parsed.at, data: parsed.data };
  } catch {
    return null;
  }
}

/** Wpis wolno pokazać tylko właścicielowi; /me ustala właściciela. */
export function entryVisible(
  entry: OfflineEntry | null,
  owner: string | null,
  path: string,
): entry is OfflineEntry {
  if (!entry) return false;
  if (path === "/me") return true;
  return owner !== null && entry.owner === owner;
}

function storage(): Storage | null {
  if (typeof window === "undefined") return null;
  try {
    return window.localStorage;
  } catch {
    return null;
  }
}

export function offlineOwner(): string | null {
  return storage()?.getItem(OWNER_KEY) ?? null;
}

export function clearOfflineCache(): void {
  const store = storage();
  if (!store) return;
  const keys: string[] = [];
  for (let i = 0; i < store.length; i += 1) {
    const key = store.key(i);
    if (key?.startsWith(PREFIX)) keys.push(key);
  }
  keys.forEach((key) => store.removeItem(key));
  store.removeItem(OWNER_KEY);
}

/** Zmiana konta kasuje cache poprzedniego właściciela. */
export function setOfflineOwner(owner: string): void {
  const store = storage();
  if (!store) return;
  const previous = store.getItem(OWNER_KEY);
  if (previous && previous !== owner) clearOfflineCache();
  store.setItem(OWNER_KEY, owner);
}

export function cacheOfflineGet(path: string, view: string | null, data: unknown): void {
  const store = storage();
  if (!store || !shouldCacheGet(path)) return;
  let owner = offlineOwner();
  if (path === "/me") {
    const id = (data as { user?: { id?: string } } | null)?.user?.id;
    if (id) {
      setOfflineOwner(id);
      owner = id;
    }
  }
  if (!owner) return;
  const entry: OfflineEntry = { owner, at: Date.now(), data };
  try {
    store.setItem(offlineKey(path, view), JSON.stringify(entry));
  } catch {
    /* pełny localStorage: cache jest opcjonalny */
  }
}

export function readOfflineGet(
  path: string,
  view: string | null,
): OfflineEntry | null {
  const store = storage();
  if (!store || !shouldCacheGet(path)) return null;
  const entry = parseEntry(store.getItem(offlineKey(path, view)));
  return entryVisible(entry, offlineOwner(), path) ? entry : null;
}

export function hasCachedMe(): boolean {
  return readOfflineGet("/me", null) !== null;
}

export function offlineTimeLabel(at: number): string {
  return new Date(at).toLocaleTimeString("pl-PL", {
    hour: "2-digit",
    minute: "2-digit",
  });
}

/** Wylogowanie: kasuje cache powłoki SW, żeby nic po koncie nie zostało. */
export async function clearShellCaches(): Promise<void> {
  if (typeof window === "undefined" || !("caches" in window)) return;
  try {
    const keys = await caches.keys();
    await Promise.all(keys.map((key) => caches.delete(key)));
  } catch {
    /* cache jest opcjonalny */
  }
}
