"use client";

import { useCallback, useEffect, useState } from "react";
import { api } from "./api";

type CacheEntry = { at: number; data: unknown };
const cache = new Map<string, CacheEntry>();

function cached<T>(path: string | null, staleMs: number): T | null {
  if (!path) return null;
  const hit = cache.get(path);
  if (!hit || Date.now() - hit.at >= staleMs) return (hit?.data as T | undefined) ?? null;
  return hit.data as T;
}

/** Wspólne ładowanie GET z krótkim cache (stale-while-revalidate). */
export function useApi<T>(path: string | null, staleMs = 8_000) {
  const [data, setData] = useState<T | null>(() => cached<T>(path, staleMs));
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(() => cached<T>(path, staleMs) == null);

  const reload = useCallback(async () => {
    if (!path) return;
    try {
      const next = await api<T>(path);
      cache.set(path, { at: Date.now(), data: next });
      setData(next);
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Błąd");
    } finally {
      setLoading(false);
    }
  }, [path]);

  useEffect(() => {
    if (!path) return;
    const hit = cache.get(path);
    if (hit && Date.now() - hit.at < staleMs) return;
    let live = true;
    void api<T>(path)
      .then((next) => {
        if (!live) return;
        cache.set(path, { at: Date.now(), data: next });
        setData(next);
        setError(null);
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : "Błąd");
      })
      .finally(() => {
        if (live) setLoading(false);
      });
    return () => {
      live = false;
    };
  }, [path, staleMs]);

  return { data, error, loading, reload, setData };
}
