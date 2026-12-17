"use client";

import { createContext, useContext, useEffect, useState } from "react";
import { api, readAccess, tryRefresh, writeAccess, writeView } from "./api";
import { disableWebPush, syncWebPushSubscription } from "./pwa";
import type { Athlete, Me, Mode, Session, User } from "./types";

const MODE_KEY = "slavsztanga.mode";

type Status = "loading" | "anon" | "ready";

type SessionState = {
  status: Status;
  user: User | null;
  athlete: Athlete | null;
  modes: Mode[];
  mode: Mode;
  setMode: (mode: Mode) => void;
  login: (login: string, password: string) => Promise<Session>;
  logout: () => Promise<void>;
  refreshMe: () => Promise<Me>;
};

const SessionContext = createContext<SessionState | null>(null);

function pickMode(modes: Mode[], stored: string | null): Mode {
  if (stored && modes.includes(stored as Mode)) return stored as Mode;
  if (modes.includes("coach")) return "coach";
  if (modes.includes("admin")) return "admin";
  return "athlete";
}

export function homePath(mode: Mode) {
  if (mode === "athlete") return "/today";
  if (mode === "admin") return "/admin";
  return "/dashboard";
}

export function SessionProvider({ children }: { children: React.ReactNode }) {
  const [status, setStatus] = useState<Status>("loading");
  const [me, setMe] = useState<Me | null>(null);
  const [mode, setModeState] = useState<Mode>("athlete");

  async function refreshMe() {
    const data = await api<Me>("/me");
    setMe(data);
    const stored = localStorage.getItem(MODE_KEY);
    setModeState(pickMode(data.modes, stored));
    setStatus("ready");
    void syncWebPushSubscription();
    return data;
  }

  useEffect(() => {
    let live = true;
    async function boot() {
      try {
        if (!readAccess()) {
          const ok = await tryRefresh();
          if (!ok) {
            if (live) setStatus("anon");
            return;
          }
        }
        if (live) await refreshMe();
      } catch {
        writeAccess(null);
        if (live) {
          setMe(null);
          setStatus("anon");
        }
      }
    }
    void boot();
    return () => {
      live = false;
    };
  }, []);

  async function login(loginName: string, password: string) {
    writeView(null);
    const session = await api<Session>("/auth/login", {
      method: "POST",
      body: JSON.stringify({ login: loginName, password }),
    });
    writeAccess(session.access_token);
    if (!session.must_change_password) await refreshMe();
    else setStatus("ready");
    return session;
  }

  async function logout() {
    // Push jest personalny: po wylogowaniu ta przeglądarka przestaje
    // dostawać powiadomienia konta.
    await disableWebPush().catch(() => undefined);
    try {
      await api("/auth/logout", { method: "POST", body: "{}" });
    } catch {
      /* sesja i tak znika lokalnie */
    }
    writeAccess(null);
    writeView(null);
    localStorage.removeItem(MODE_KEY);
    setMe(null);
    setStatus("anon");
  }

  function setMode(next: Mode) {
    setModeState(next);
    localStorage.setItem(MODE_KEY, next);
  }

  return (
    <SessionContext.Provider
      value={{
        status,
        user: me?.user ?? null,
        athlete: me?.athlete ?? null,
        modes: me?.modes ?? [],
        mode,
        setMode,
        login,
        logout,
        refreshMe,
      }}
    >
      {children}
    </SessionContext.Provider>
  );
}

export function useSession() {
  const value = useContext(SessionContext);
  if (!value) throw new Error("brak sesji");
  return value;
}
