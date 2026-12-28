"use client";

import { createContext, useContext, useEffect, useState } from "react";
import { api, readAccess, tryRefresh, writeAccess, writeView } from "./api";
import { clearOfflineCache, clearShellCaches, hasCachedMe } from "./offline";
import type { Athlete, ClubMembership, Me, Mode, Session, User } from "./types";
import { clearApiCache } from "./use-api";

const MODE_KEY = "slavsztanga.mode";
const CLUB_KEY = "slavsztanga.club";

type Status = "loading" | "anon" | "ready";

type SessionState = {
  status: Status;
  user: User | null;
  athlete: Athlete | null;
  modes: Mode[];
  mode: Mode;
  setMode: (mode: Mode) => void;
  clubs: ClubMembership[];
  activeClubId: string | null;
  setActiveClubId: (clubId: string) => void;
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

export { homePath } from "./routes";

export function SessionProvider({ children }: { children: React.ReactNode }) {
  const [status, setStatus] = useState<Status>("loading");
  const [me, setMe] = useState<Me | null>(null);
  const [mode, setModeState] = useState<Mode>("athlete");
  const [activeClubId, setActiveClubIdState] = useState<string | null>(null);

  async function refreshMe() {
    const data = await api<Me>("/me");
    setMe(data);
    const storedClub = localStorage.getItem(CLUB_KEY);
    const clubIds = (data.clubs ?? []).map((club) => club.club_id);
    setActiveClubIdState(
      storedClub && clubIds.includes(storedClub) ? storedClub : (clubIds[0] ?? null),
    );
    const stored = localStorage.getItem(MODE_KEY);
    setModeState(pickMode(data.modes, stored));
    setStatus("ready");
    return data;
  }

  useEffect(() => {
    let live = true;
    async function boot() {
      try {
        if (!readAccess()) {
          const ok = await tryRefresh();
          // Offline z cache: ostatnie dane konta są czytelne bez sieci;
          // sesja odświeży się po powrocie połączenia.
          if (!ok && !hasCachedMe()) {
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
    // /me działa też przy wymuszonej zmianie hasła tymczasowego —
    // bez tego strona /change-password nie wie, że to pierwsze
    // logowanie, i błędnie pokazuje pole obecnego hasła.
    await refreshMe();
    return session;
  }

  async function logout() {
    try {
      await api("/auth/logout", { method: "POST", body: "{}" });
    } catch {
      /* sesja i tak znika lokalnie */
    }
    writeAccess(null);
    writeView(null);
    clearOfflineCache();
    clearApiCache();
    void clearShellCaches();
    // Stan zwijania sekcji należy do konta — nie przechodzi na następne.
    for (const key of Object.keys(localStorage)) {
      if (key.startsWith("slav-collapsed:")) localStorage.removeItem(key);
    }
    localStorage.removeItem(MODE_KEY);
    localStorage.removeItem(CLUB_KEY);
    setActiveClubIdState(null);
    setMe(null);
    setStatus("anon");
  }

  function setMode(next: Mode) {
    setModeState(next);
    localStorage.setItem(MODE_KEY, next);
  }

  function setActiveClubId(clubId: string) {
    setActiveClubIdState(clubId);
    localStorage.setItem(CLUB_KEY, clubId);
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
        clubs: me?.clubs ?? [],
        activeClubId,
        setActiveClubId,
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
