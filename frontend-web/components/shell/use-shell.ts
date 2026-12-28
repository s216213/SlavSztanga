"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, useMemo, useRef, useState, type FormEvent, type KeyboardEvent } from "react";
import { api, readAccess, readView, wsUrl } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { homePath, useSession } from "@/lib/session";
import { pathAllowed, routeFor } from "@/lib/routes";
import { useFeedback } from "@/components/feedback";
import type { Note, NoteUnread } from "@/lib/types";
import { sections, bottomHrefs, isActive } from "./nav";
import { applyTheme, readThemePref, resolvedTheme } from "@/lib/theme";
import type { NavItem, PaletteResult, PaletteEntry } from "./nav";

export function useShell() {
  const session = useSession();
  const feedback = useFeedback();
  const bouncedRef = useRef<string | null>(null);
  const pathname = usePathname();
  const router = useRouter();
  const [unread, setUnread] = useState(0);
  const [theme, setTheme] = useState(() =>
    typeof window === "undefined" ? "light" : resolvedTheme(readThemePref()),
  );
  const [viewAs, setViewAs] = useState<string | null>(() => (typeof window === "undefined" ? null : readView()));
  // Arkusz/paleta otwarte tylko dla bieżącej ścieżki — nawigacja sama je zamyka.
  const [sheetPath, setSheetPath] = useState<string | null>(null);
  const [palettePath, setPalettePath] = useState<string | null>(null);
  const sheetOpen = sheetPath === pathname;
  const paletteOpen = palettePath === pathname;
  const setSheetOpen = (open: boolean) => setSheetPath(open ? pathname : null);
  const setPaletteOpen = (open: boolean) => setPalettePath(open ? pathname : null);
  const [paletteQuery, setPaletteQuery] = useState("");
  const [paletteHits, setPaletteHits] = useState<PaletteEntry[]>([]);
  const [paletteIndex, setPaletteIndex] = useState(0);
  const paletteInputRef = useRef<HTMLInputElement>(null);
  const [online, setOnline] = useState(() =>
    typeof window === "undefined" ? true : navigator.onLine,
  );
  const [offlineDataAt, setOfflineDataAt] = useState<number | null>(null);

  useEffect(() => {
    const goOnline = () => {
      setOnline(true);
      setOfflineDataAt(null);
    };
    const goOffline = () => setOnline(false);
    const stale = (event: Event) => {
      setOnline(false);
      setOfflineDataAt((event as CustomEvent<number>).detail ?? Date.now());
    };
    window.addEventListener("online", goOnline);
    window.addEventListener("offline", goOffline);
    window.addEventListener("slavsztanga-offline-data", stale);
    return () => {
      window.removeEventListener("online", goOnline);
      window.removeEventListener("offline", goOffline);
      window.removeEventListener("slavsztanga-offline-data", stale);
    };
  }, []);

  useEffect(() => {
    if (session.status === "anon") router.replace("/login");
    if (session.status === "ready" && session.user?.must_change_password) {
      router.replace("/change-password");
    } else if (session.status === "ready" && pathname && !pathAllowed(session.mode, pathname)) {
      // Zamiast cichego odbicia: powiedz, dlaczego ekran się nie otworzył.
      if (bouncedRef.current !== pathname) {
        bouncedRef.current = pathname;
        const label = routeFor(pathname)?.label;
        feedback.toast(
          label
            ? `Sekcja „${label}" nie jest dostępna w trybie ${session.mode === "athlete" ? "zawodnika" : session.mode === "coach" ? "trenera" : "superadmina"}.`
            : "Ta strona nie jest dostępna w bieżącym trybie.",
        );
      }
      router.replace(homePath(session.mode));
    }
  }, [session.status, session.user, session.mode, pathname, router, feedback]);

  useEffect(() => {
    if (session.status !== "ready" || session.user?.must_change_password) return;
    let socket: WebSocket | null = null;
    let stop = false;

    async function loadNotes() {
      // Bez parametru audience: licznik w webie obejmuje wszystkie role.
      const data = await api<{ notifications: Note[]; unread?: NoteUnread }>("/notifications");
      if (!stop) setUnread(data.unread?.total ?? data.notifications.filter((note) => !note.read_at).length);
    }

    async function connect() {
      if (!readAccess() || stop) return;
      try {
        const { ticket } = await api<{ ticket: string }>("/ws/ticket", { method: "POST" });
        if (stop) return;
        socket = new WebSocket(wsUrl(ticket));
        socket.onmessage = () => {
          void loadNotes();
        };
        socket.onclose = () => {
          // Nowy ticket przy każdym połączeniu (stary jest jednorazowy);
          // po odświeżeniu sesji api() samo odnowi access token.
          if (!stop) window.setTimeout(() => void connect(), 3000);
        };
      } catch {
        if (!stop) window.setTimeout(() => void connect(), 5000);
      }
    }

    void loadNotes();
    void connect();
    return () => {
      stop = true;
      socket?.close();
    };
  }, [session.status, session.user]);

  const themePainted = useRef(false);
  useEffect(() => {
    if (!themePainted.current) {
      themePainted.current = true;
      return;
    }
    document.documentElement.dataset.theme = theme;
  }, [theme]);

  // Nowy ekran zawsze od góry; nawigacja zamyka arkusz i paletę.
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);

  useEffect(() => {
    const sync = () => setViewAs(readView());
    sync();
    window.addEventListener("slavsztanga-view", sync);
    return () => window.removeEventListener("slavsztanga-view", sync);
  }, []);

  // ⌘K / Ctrl+K otwiera paletę wyszukiwania z każdego ekranu.
  useEffect(() => {
    function onKey(event: globalThis.KeyboardEvent) {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setPaletteQuery("");
        setPaletteHits([]);
        setPaletteIndex(0);
        setPalettePath((current) => (current === pathname ? null : pathname));
      }
      if (event.key === "Escape") {
        setPalettePath(null);
        setSheetPath(null);
      }
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [pathname]);

  useEffect(() => {
    if (paletteOpen) paletteInputRef.current?.focus();
  }, [paletteOpen]);

  // Blokada przewijania tła, gdy arkusz albo paleta są otwarte.
  useEffect(() => {
    if (!sheetOpen && !paletteOpen) return;
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = previous;
    };
  }, [sheetOpen, paletteOpen]);

  const navSections = sections[session.mode];
  const allItems = useMemo(() => navSections.flatMap((section) => section.items), [navSections]);
  const bottomItems = bottomHrefs[session.mode]
    .map((href) => allItems.find((item) => item.href === href))
    .filter((item): item is NavItem => Boolean(item));
  const sheetItems = allItems.filter((item) => !bottomHrefs[session.mode].includes(item.href));
  const sheetActive = sheetItems.some((item) => isActive(pathname, item.href));

  // Paleta ⌘K: bez frazy pokazuje sekcje, z frazą szuka przez istniejące /search.
  const paletteEntries = useMemo<PaletteEntry[]>(() => {
    const query = paletteQuery.trim().toLowerCase();
    if (!query) {
      return allItems.map((item) => ({ href: item.href, label: item.label, hint: "Sekcja", icon: item.icon }));
    }
    const matchingSections = allItems
      .filter((item) => item.label.toLowerCase().includes(query) || item.short.toLowerCase().includes(query))
      .map((item) => ({ href: item.href, label: item.label, hint: "Sekcja", icon: item.icon }));
    const seen = new Set<string>();
    return [
      ...matchingSections,
      ...paletteHits,
      { href: `/search?q=${encodeURIComponent(paletteQuery.trim())}`, label: `Szukaj „${paletteQuery.trim()}”`, hint: "Wszystkie wyniki", icon: "search" },
    ].filter((entry) => {
      const key = `${entry.href}|${entry.label.toLowerCase()}`;
      if (seen.has(key)) return false;
      seen.add(key);
      return true;
    });
  }, [allItems, paletteQuery, paletteHits]);

  useEffect(() => {
    const query = paletteQuery.trim();
    if (!paletteOpen || query.length < 2) return;
    let live = true;
    const timer = setTimeout(() => {
      api<PaletteResult>(`/search?q=${encodeURIComponent(query)}`)
        .then((data) => {
          if (!live) return;
          // Tylko linki otwieralne w bieżącym trybie (bez martwych) i bez
          // ukrytych kont (chyba że superadmin).
          const canAthletes = pathAllowed(session.mode, "/athletes");
          const canPlans = pathAllowed(session.mode, "/plans");
          const canDictionary = pathAllowed(session.mode, "/dictionary");
          const isSuperadmin = session.user?.role === "superadmin";
          setPaletteHits([
            ...(canAthletes
              ? data.athletes.filter((row) => isSuperadmin || !row.hidden).slice(0, 5).map((row) => ({ href: athleteHref(row.slug, row.id), label: row.name, hint: "Zawodnik", icon: "athletes" }))
              : []),
            ...(canPlans
              ? data.plans.slice(0, 5).map((row) => ({ href: `/plans/${row.id}`, label: row.name, hint: "Plan", icon: "plans" }))
              : []),
            ...(data.logs ?? []).slice(0, 3).map((row) => ({ href: `/history/${row.id}`, label: row.name, hint: `Wpis dziennika${row.date ? ` · ${row.date}` : ""}`, icon: "history" })),
            ...(canDictionary
              ? data.exercises.slice(0, 3).map((row) => ({ href: "/dictionary", label: row.name, hint: "Ćwiczenie", icon: "dictionary" }))
              : []),
            ...(data.events ?? []).slice(0, 3).map((row) => ({ href: `/events/${row.id}`, label: row.name, hint: `Wydarzenie${row.date ? ` · ${row.date}` : ""}`, icon: "events" })),
          ]);
        })
        .catch(() => {
          if (live) setPaletteHits([]);
        });
    }, 250);
    return () => {
      live = false;
      clearTimeout(timer);
    };
  }, [paletteOpen, paletteQuery, session.mode, session.user]);

  function toggleTheme() {
    const next = theme === "light" ? "dark" : "light";
    setTheme(next);
    applyTheme(next);
  }

  useEffect(() => {
    const media = window.matchMedia("(prefers-color-scheme: dark)");
    const sync = () => {
      if (readThemePref() === "system") setTheme(resolvedTheme("system"));
    };
    media.addEventListener("change", sync);
    return () => media.removeEventListener("change", sync);
  }, []);

  function openPalette() {
    setPaletteQuery("");
    setPaletteHits([]);
    setPaletteIndex(0);
    setPaletteOpen(true);
  }

  function paletteSubmit(event: FormEvent) {
    event.preventDefault();
    const entry = paletteEntries[paletteIndex] ?? paletteEntries[0];
    if (entry) {
      setPaletteOpen(false);
      router.push(entry.href);
    }
  }

  function paletteKeys(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "ArrowDown") {
      event.preventDefault();
      setPaletteIndex((index) => Math.min(index + 1, paletteEntries.length - 1));
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setPaletteIndex((index) => Math.max(index - 1, 0));
    } else if (event.key === "Home") {
      event.preventDefault();
      setPaletteIndex(0);
    } else if (event.key === "End") {
      event.preventDefault();
      setPaletteIndex(Math.max(0, paletteEntries.length - 1));
    }
  }
  return {
    session,
    pathname,
    router,
    unread,
    theme,
    viewAs,
    setViewAs,
    sheetOpen,
    paletteOpen,
    setSheetOpen,
    setPaletteOpen,
    paletteQuery,
    setPaletteQuery,
    setPaletteHits,
    paletteIndex,
    setPaletteIndex,
    paletteInputRef,
    online,
    offlineDataAt,
    navSections,
    allItems,
    bottomItems,
    sheetItems,
    sheetActive,
    paletteEntries,
    toggleTheme,
    openPalette,
    paletteSubmit,
    paletteKeys,
  };
}
