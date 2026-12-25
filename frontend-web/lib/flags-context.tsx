"use client";

import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { api } from "./api";
import { DEFAULT_FLAGS, normalizeFlags, type Flags } from "./flags";

type FlagsState = { flags: Flags; loaded: boolean; refreshFlags: () => Promise<Flags>; setFlags: (next: Flags) => void };
const FlagsContext = createContext<FlagsState>({ flags: DEFAULT_FLAGS, loaded: false, refreshFlags: async () => DEFAULT_FLAGS, setFlags: () => undefined });

export function FlagsProvider({ children }: { children: ReactNode }) {
  const [flags, setFlagsState] = useState<Flags>(DEFAULT_FLAGS);
  const [loaded, setLoaded] = useState(false);
  const inflight = useRef(false);

  const refreshFlags = useCallback((): Promise<Flags> => {
    if (inflight.current) return Promise.resolve(DEFAULT_FLAGS);
    inflight.current = true;
    return api<unknown>("/flags")
      .then((data) => {
        const next = normalizeFlags(data);
        setFlagsState(next);
        setLoaded(true);
        return next;
      })
      .catch(() => {
        // Backend bez flag / offline: działamy na domyślnych, bez blokowania UI.
        setLoaded(true);
        return DEFAULT_FLAGS;
      })
      .finally(() => { inflight.current = false; });
  }, []);

  useEffect(() => {
    void refreshFlags();
    const onFocus = () => { if (document.visibilityState === "visible") void refreshFlags(); };
    const onChanged = () => void refreshFlags();
    window.addEventListener("focus", onFocus);
    document.addEventListener("visibilitychange", onFocus);
    window.addEventListener("slavsztanga-flags-changed", onChanged);
    window.addEventListener("slavsztanga-auth", onChanged);
    const timer = window.setInterval(onFocus, 120_000);
    return () => {
      window.removeEventListener("focus", onFocus);
      document.removeEventListener("visibilitychange", onFocus);
      window.removeEventListener("slavsztanga-flags-changed", onChanged);
      window.removeEventListener("slavsztanga-auth", onChanged);
      window.clearInterval(timer);
    };
  }, [refreshFlags]);

  useEffect(() => {
    const root = document.documentElement;
    root.dataset.glass = flags.glass_default ? "on" : "off";
    root.dataset.look = flags.new_look ? "new" : "classic";
    root.dataset.modals = flags.modals ? "on" : "off";
  }, [flags.glass_default, flags.new_look, flags.modals]);

  const setFlags = useCallback((next: Flags) => setFlagsState(next), []);
  return <FlagsContext.Provider value={{ flags, loaded, refreshFlags, setFlags }}>{children}</FlagsContext.Provider>;
}

export function useFlags() { return useContext(FlagsContext); }
