"use client";

import { useCallback, useEffect, useState } from "react";
import { api, readView } from "./api";
import { offlineOwner } from "./offline";

type CacheEntry = { at: number; data: unknown };
const cache = new Map<string, CacheEntry>();

/**
 * Klucz cache zawiera konto i widok podglądu: lista zawodników (i każdy
 * inny GET) poprzedniego konta nigdy nie pokazuje się następnemu na
 * wspólnym urządzeniu. Wylogowanie dodatkowo czyści cały cache.
 */
export function apiCacheKey(path: string): string {
  return `${offlineOwner() ?? "anon"}|${readView() ?? ""}|${path}`;
}

export function clearApiCache(): void {
  cache.clear();
}

function cached<T>(path: string | null): T | null {
  if (!path) return null;
  const hit = cache.get(apiCacheKey(path));
  return (hit?.data as T | undefined) ?? null;
}

/** Wspólne ładowanie GET z krótkim cache (stale-while-revalidate). */
export function useApi<T>(path: string | null, staleMs = 8_000) {
  const [state, setState] = useState<{ path: string | null; data: T | null }>(() => ({
    path,
    data: cached<T>(path),
  }));
  const [error, setError] = useState<string | null>(null);
  const [fetching, setFetching] = useState(() => cached<T>(path) == null);
  // Zmiana ścieżki/konta: nie pokazuj danych poprzedniego zapytania.
  const data = state.path === path ? state.data : cached<T>(path);
  const loading = fetching || (path != null && data == null && error == null);

  const reload = useCallback(async () => {
    if (!path) return;
    try {
      const next = await api<T>(path);
      cache.set(apiCacheKey(path), { at: Date.now(), data: next });
      setState({ path, data: next });
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Błąd");
    } finally {
      setFetching(false);
    }
  }, [path]);

  useEffect(() => {
    if (!path) return;
    const hit = cache.get(apiCacheKey(path));
    if (hit && Date.now() - hit.at < staleMs) return;
    let live = true;
    void api<T>(path)
      .then((next) => {
        if (!live) return;
        cache.set(apiCacheKey(path), { at: Date.now(), data: next });
        setState({ path, data: next });
        setError(null);
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : "Błąd");
      })
      .finally(() => {
        if (live) setFetching(false);
      });
    return () => {
      live = false;
    };
  }, [path, staleMs]);

  const setData = useCallback(
    (next: T | null) => setState({ path, data: next }),
    [path],
  );

  return { data, error, loading, reload, setData };
}
