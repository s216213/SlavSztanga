"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useMemo, useRef, useState, type FormEvent, type KeyboardEvent } from "react";
import { Icon, Initials, Pending, VersionTag } from "@/components/ui";
import { api, readAccess, readView, writeView, wsUrl } from "@/lib/api";
import { modes, t } from "@/lib/i18n/pl";
import { offlineTimeLabel } from "@/lib/offline";
import { homePath, useSession } from "@/lib/session";
import type { Mode, Note, NoteUnread } from "@/lib/types";

/**
 * Nawigacja 2.0 (etap A): responsywny shell weba.
 * - telefon (<768 px): górny pasek + dolna nawigacja jak w aplikacjach + arkusz „Więcej",
 * - tablet (768–1439 px): wąski rail z ikonami i krótkimi etykietami,
 * - desktop (≥1440 px): sidebar 232 px z sekcjami i pełnymi etykietami.
 * Trasy i funkcje bez zmian — to wyłącznie warstwa prezentacji.
 */

type NavItem = {
  href: string;
  label: string;
  short: string;
  icon: string;
  badge?: boolean;
};

type NavSection = { title: string; items: NavItem[] };

const inbox: NavItem = { href: "/notifications", label: "Skrzynka", short: "Skrzynka", icon: "inbox", badge: true };
const events: NavItem = { href: "/events", label: "Zawody i wydarzenia", short: "Zawody", icon: "events" };
const dictionary: NavItem = { href: "/dictionary", label: "Słownik ćwiczeń", short: "Słownik", icon: "dictionary" };
const archive: NavItem = { href: "/archive", label: t.archiveList, short: "Archiwum", icon: "history" };
const groups: NavItem = { href: "/groups", label: "Grupy", short: "Grupy", icon: "athletes" };
const club: NavItem = { href: "/club", label: "Panel klubu", short: "Klub", icon: "athletes" };
const transfer: NavItem = { href: "/transfer", label: "Import i eksport", short: "Import", icon: "plans" };
const readiness: NavItem = { href: "/readiness", label: "Gotowość zawodnika", short: "Gotowość", icon: "progress" };
const progression: NavItem = { href: "/progression", label: "Automatyczna progresja", short: "Progresja", icon: "ranking" };
const report: NavItem = { href: "/report", label: "Raport miesięczny", short: "Raport", icon: "progress" };
const programs: NavItem = { href: "/programs", label: "Programy treningowe", short: "Programy", icon: "plans" };

const sections: Record<Mode, NavSection[]> = {
  coach: [
    {
      title: "Trening",
      items: [
        { href: "/dashboard", label: "Pulpit dnia", short: "Pulpit", icon: "dashboard" },
        { href: "/athletes", label: t.athletes, short: "Zawodnicy", icon: "athletes" },
        { href: "/plans", label: "Kreator planów", short: "Plany", icon: "plans" },
        programs,
        events,
        progression,
        readiness,
        report,
      ],
    },
    {
      title: "Komunikacja",
      items: [inbox, { href: "/ranking", label: "Analityka", short: "Analityka", icon: "progress" }],
    },
    {
      title: "Klub",
      items: [
        club,
        { href: "/attendance", label: t.attendance, short: "Obecność", icon: "attendance" },
        groups,
        transfer,
        dictionary,
        archive,
      ],
    },
  ],
  athlete: [
    {
      title: "Trening",
      items: [
        { href: "/today", label: t.today, short: "Dziś", icon: "today" },
        { href: "/attendance", label: t.attendance, short: "Obecność", icon: "attendance" },
        { href: "/records", label: t.records, short: "Rekordy", icon: "records" },
        { href: "/achievements", label: t.achievements, short: "Osiągnięcia", icon: "achievements" },
        events,
        readiness,
        report,
      ],
    },
    { title: "Komunikacja", items: [inbox] },
    {
      title: "Klub",
      items: [
        { href: "/history", label: t.history, short: "Historia", icon: "history" },
        { href: "/progress", label: t.progress, short: "Postępy", icon: "progress" },
        { href: "/ranking", label: t.ranking, short: "Ranking", icon: "ranking" },
      ],
    },
  ],
  admin: [
    {
      title: "Platforma",
      items: [
        { href: "/admin", label: t.admin, short: "Platforma", icon: "admin" },
        { href: "/admin/users", label: t.users, short: "Konta", icon: "users" },
        { href: "/admin/settings", label: t.settings, short: "Ustawienia", icon: "settings" },
        { href: "/admin/audit", label: t.audit, short: "Audyt", icon: "audit" },
        { href: "/admin/dev", label: t.devTools, short: "Dev tools", icon: "dev" },
      ],
    },
    {
      title: "Trening",
      items: [club, programs, events, progression, readiness, report, groups, transfer, dictionary, { href: "/admin/achievements", label: t.achievements, short: "Osiągnięcia", icon: "achievements" }, archive],
    },
    { title: "Komunikacja", items: [inbox] },
  ],
};

/** Pozycje dolnej nawigacji na telefonie (reszta trafia do arkusza „Więcej"). */
const bottomHrefs: Record<Mode, string[]> = {
  coach: ["/dashboard", "/athletes", "/plans", "/events", "/notifications"],
  athlete: ["/today", "/attendance", "/records", "/events", "/notifications"],
  admin: ["/admin", "/admin/users", "/events", "/notifications", "/admin/settings"],
};

const ease = "ease-[cubic-bezier(.22,1,.36,1)]";

function isActive(pathname: string, href: string) {
  return pathname === href || (href !== "/admin" && pathname.startsWith(`${href}/`));
}

function UnreadBadge({ unread, className = "" }: { unread: number; className?: string }) {
  if (unread <= 0) return null;
  return (
    <span
      aria-hidden
      className={`grid min-h-5 min-w-5 place-items-center rounded-full bg-accent px-1 text-[11px] leading-none font-black text-on-accent ${className}`}
    >
      {unread > 99 ? "99+" : unread}
    </span>
  );
}

function SidebarLink({ item, pathname, unread }: { item: NavItem; pathname: string; unread: number }) {
  const active = isActive(pathname, item.href);
  return (
    <Link
      href={item.href}
      aria-current={active ? "page" : undefined}
      aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
      className={`flex min-h-12 items-center gap-3 rounded-2xl px-3 text-sm font-semibold transition-all duration-300 ${ease} ${
        active
          ? "bg-accent text-on-accent shadow-[0_10px_28px_-12px_rgba(212,245,66,0.85)]"
          : "text-mute hover:bg-raised hover:text-paper"
      }`}
    >
      <Icon name={item.icon} />
      <span className="min-w-0 flex-1 truncate">{item.label}</span>
      {item.badge ? (
        <UnreadBadge unread={unread} className={active ? "bg-on-accent text-accent" : ""} />
      ) : null}
    </Link>
  );
}

function RailLink({ item, pathname, unread }: { item: NavItem; pathname: string; unread: number }) {
  const active = isActive(pathname, item.href);
  return (
    <Link
      href={item.href}
      aria-current={active ? "page" : undefined}
      aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
      className={`flex min-h-14 w-16 flex-col items-center justify-center gap-1 rounded-2xl px-1 py-1.5 text-[11px] leading-tight font-semibold transition-all duration-300 ${ease} ${
        active ? "text-accent-text" : "text-mute hover:text-paper"
      }`}
    >
      <span
        className={`relative grid h-8 w-12 place-items-center rounded-full transition-all duration-300 ${ease} ${
          active ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.85)]" : ""
        }`}
      >
        <Icon name={item.icon} />
        {item.badge ? <UnreadBadge unread={unread} className="absolute -top-1.5 -right-1" /> : null}
      </span>
      <span className="max-w-full truncate">{item.short}</span>
    </Link>
  );
}

type PaletteHit = { id: string; name: string; date?: string };
type PaletteResult = { exercises: PaletteHit[]; athletes: PaletteHit[]; plans: PaletteHit[]; logs?: PaletteHit[] };
type PaletteEntry = { href: string; label: string; hint: string; icon: string };

export function Shell({ children }: { children: React.ReactNode }) {
  const session = useSession();
  const pathname = usePathname();
  const router = useRouter();
  const [unread, setUnread] = useState(0);
  const [theme, setTheme] = useState(() =>
    typeof window === "undefined" ? "dark" : (localStorage.getItem("slavsztanga.theme") ?? "dark"),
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
    }
  }, [session.status, session.user, router]);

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

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
  }, [theme]);

  // Nowy ekran zawsze od góry; nawigacja zamyka arkusz i paletę.
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);

  useEffect(() => {
    const sync = () => setViewAs(readView());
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
    return [
      ...matchingSections,
      ...paletteHits,
      { href: `/search?q=${encodeURIComponent(paletteQuery.trim())}`, label: `Szukaj „${paletteQuery.trim()}”`, hint: "Wszystkie wyniki", icon: "search" },
    ];
  }, [allItems, paletteQuery, paletteHits]);

  useEffect(() => {
    const query = paletteQuery.trim();
    if (!paletteOpen || query.length < 2) return;
    let live = true;
    const timer = setTimeout(() => {
      api<PaletteResult>(`/search?q=${encodeURIComponent(query)}`)
        .then((data) => {
          if (!live) return;
          setPaletteHits([
            ...data.athletes.slice(0, 5).map((row) => ({ href: `/athletes/${row.id}`, label: row.name, hint: "Zawodnik", icon: "athletes" })),
            ...data.plans.slice(0, 5).map((row) => ({ href: `/plans/${row.id}`, label: row.name, hint: "Plan", icon: "plans" })),
            ...(data.logs ?? []).slice(0, 3).map((row) => ({ href: `/history/${row.id}`, label: row.name, hint: `Wpis dziennika${row.date ? ` · ${row.date}` : ""}`, icon: "history" })),
            ...data.exercises.slice(0, 3).map((row) => ({ href: "/dictionary", label: row.name, hint: "Ćwiczenie", icon: "dictionary" })),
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
  }, [paletteOpen, paletteQuery]);

  if (session.status !== "ready" || !session.user || session.user.must_change_password) {
    return (
      <main className="mx-auto w-full max-w-6xl px-4 py-6">
        <Pending />
      </main>
    );
  }

  const role = modes[session.mode] ?? session.mode;
  const displayName = session.user.display_name || session.user.login;

  function toggleTheme() {
    const next = theme === "light" ? "dark" : "light";
    setTheme(next);
    localStorage.setItem("slavsztanga.theme", next);
    document.documentElement.dataset.theme = next;
  }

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
    }
  }

  const modeSelect = session.modes.length > 1 ? (
    <label className="block">
      <span className="sr-only">Widok</span>
      <select
        className="min-h-12 w-full rounded-2xl border border-line bg-ink px-3 text-sm font-semibold text-paper"
        value={session.mode}
        onChange={(event) => {
          const next = event.target.value as Mode;
          session.setMode(next);
          setSheetOpen(false);
          router.push(homePath(next));
        }}
      >
        {session.modes.map((item) => (
          <option key={item} value={item}>
            {modes[item]}
          </option>
        ))}
      </select>
    </label>
  ) : null;

  const bell = (
    <Link
      href="/notifications"
      className="relative grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-paper transition-colors duration-300 hover:bg-raised"
      aria-label={unread > 0 ? `${t.notifications}: ${unread} nieprzeczytanych` : t.notifications}
    >
      <Icon name="bell" />
      <UnreadBadge unread={unread} className="absolute top-0.5 right-0.5" />
    </Link>
  );

  return (
    <div className="min-h-screen">
      {/* ── Sidebar (desktop ≥1440 px) ─────────────────────────────── */}
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-[232px] flex-col border-r border-line bg-card/70 backdrop-blur-xl min-[1440px]:flex">
        <div className="px-5 pt-6 pb-4">
          <Link href={homePath(session.mode)} className="text-xl font-black tracking-[-0.02em]">
            {t.app}
            <span className="text-accent">.</span>
          </Link>
          <p className="mt-1 text-xs font-semibold tracking-wide text-mute">CKS Slavia · Ruda Śląska</p>
          <p className="mt-0.5 text-[11px] font-semibold tracking-[0.14em] text-faint uppercase">Web trenera</p>
        </div>
        <nav aria-label="Główne" className="scrollbar-none flex-1 overflow-y-auto px-3 pb-4">
          {navSections.map((section) => (
            <div key={section.title} className="mt-4 first:mt-0">
              <p className="px-3 pb-2 text-[11px] font-bold tracking-[0.14em] text-faint uppercase">{section.title}</p>
              <div className="flex flex-col gap-1">
                {section.items.map((item) => (
                  <SidebarLink key={item.href} item={item} pathname={pathname} unread={unread} />
                ))}
              </div>
            </div>
          ))}
        </nav>
        <div className="border-t border-line px-4 py-4">
          {modeSelect ? <div className="mb-3">{modeSelect}</div> : null}
          <div className="flex items-center gap-3">
            <Initials name={displayName} />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-bold">{displayName}</p>
              <p className="truncate text-xs text-mute">{role}</p>
            </div>
          </div>
          <div className="mt-3 flex items-center justify-between gap-2">
            <VersionTag className="text-[11px] text-faint" />
            <div className="flex gap-1">
              <button
                type="button"
                className="min-h-12 rounded-full px-3 text-xs font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={toggleTheme}
              >
                {theme === "light" ? t.dark : t.light}
              </button>
              <button
                type="button"
                className="min-h-12 rounded-full px-3 text-xs font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={() => void session.logout()}
              >
                {t.signOut}
              </button>
            </div>
          </div>
        </div>
      </aside>

      {/* ── Rail (tablet 768–1439 px) ──────────────────────────────── */}
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-[84px] flex-col items-center border-r border-line bg-card/70 backdrop-blur-xl md:max-[1439px]:flex">
        <Link
          href={homePath(session.mode)}
          aria-label={`${t.app} — strona główna`}
          className="mt-4 grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-accent text-lg font-black text-on-accent"
        >
          S
        </Link>
        <nav aria-label="Główne" className="scrollbar-none mt-4 flex flex-1 flex-col items-center gap-1 overflow-y-auto px-1 pb-2">
          {allItems.map((item) => (
            <RailLink key={item.href} item={item} pathname={pathname} unread={unread} />
          ))}
        </nav>
        <div className="flex shrink-0 flex-col items-center gap-1 pb-4">
          <span title={`${displayName} · ${role}`}>
            <Initials name={displayName} />
          </span>
          <button
            type="button"
            className="min-h-12 rounded-full px-2 text-[11px] font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
            onClick={() => void session.logout()}
          >
            {t.signOut}
          </button>
        </div>
      </aside>

      {/* ── Treść ──────────────────────────────────────────────────── */}
      <div className="md:pl-[84px] min-[1440px]:pl-[232px]">
        <header className="sticky top-0 z-30 border-b border-line bg-ink/80 pt-[env(safe-area-inset-top)] shadow-[0_12px_32px_-24px_rgba(0,0,0,0.9)] backdrop-blur-xl">
          <div className="mx-auto flex min-h-16 w-full max-w-[1200px] items-center gap-2 px-4 sm:px-6 lg:px-10">
            {/* Telefon: marka + rola; tablet/desktop: wyszukiwarka ⌘K. */}
            <div className="min-w-0 md:hidden">
              <Link href={homePath(session.mode)} className="block truncate text-lg leading-tight font-black tracking-[-0.02em]">
                {t.app}
                <span className="text-accent">.</span>
              </Link>
              <p className="truncate text-[11px] font-semibold tracking-wide text-mute uppercase">Web trenera · {role}</p>
            </div>
            <button
              type="button"
              onClick={openPalette}
              className={`hidden min-h-12 w-full max-w-md items-center gap-3 rounded-2xl border border-line bg-card px-4 text-sm text-mute transition-all duration-300 ${ease} hover:border-accent/50 hover:text-paper md:flex`}
              aria-label="Wyszukiwarka globalna (⌘K)"
            >
              <Icon name="search" />
              <span className="flex-1 text-left">Szukaj zawodnika, planu, wydarzenia…</span>
              <kbd className="rounded-md border border-line bg-raised px-1.5 py-0.5 text-[11px] font-bold text-faint">⌘K</kbd>
            </button>
            <div className="ml-auto flex shrink-0 items-center gap-1">
              <button
                type="button"
                onClick={openPalette}
                className="grid min-h-12 min-w-12 place-items-center rounded-full text-paper transition-colors duration-300 hover:bg-raised md:hidden"
                aria-label={t.search}
              >
                <Icon name="search" />
              </button>
              {bell}
              <button
                type="button"
                className="hidden min-h-12 rounded-full px-3 text-sm font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper md:max-[1439px]:block"
                onClick={toggleTheme}
              >
                {theme === "light" ? t.dark : t.light}
              </button>
              <button
                type="button"
                onClick={() => setSheetOpen(true)}
                className="shrink-0 rounded-full md:hidden"
                aria-label={`Profil: ${displayName}, ${role}. Otwórz menu „Więcej”`}
              >
                <Initials name={displayName} />
              </button>
            </div>
          </div>
        </header>

        <main
          key={pathname}
          className="page-in mx-auto w-full max-w-[1200px] px-4 pt-5 pb-[calc(104px+env(safe-area-inset-bottom))] sm:px-6 sm:pt-6 md:pb-8 lg:px-10"
        >
          {!online ? (
            <p
              className="mb-4 rounded-2xl border border-warn/30 bg-warn/15 px-4 py-3 text-sm font-semibold"
              role="status"
            >
              Tryb offline
              {offlineDataAt
                ? ` — pokazuję ostatnie dane z ${offlineTimeLabel(offlineDataAt)}. Zapisy wrócą po odzyskaniu połączenia.`
                : " — pokazuję ostatnie zapisane dane. Zapisy wrócą po odzyskaniu połączenia."}
            </p>
          ) : null}
          {viewAs ? (
            <p className="mb-4 rounded-2xl border border-warn/30 bg-warn/15 px-4 py-3 text-sm" role="status">
              Podgląd jako zawodnik — tylko odczyt.{" "}
              <button
                type="button"
                className="min-h-12 font-semibold underline"
                onClick={() => {
                  writeView(null);
                  setViewAs(null);
                  const back = session.modes.includes("coach") ? "coach" : "admin";
                  session.setMode(back);
                  router.push(homePath(back));
                }}
              >
                Zakończ
              </button>
            </p>
          ) : null}
          {children}
        </main>

        <footer className="mx-auto hidden w-full max-w-[1200px] flex-wrap items-center justify-between gap-2 px-4 pb-8 text-xs text-faint sm:px-6 md:flex lg:px-10">
          <span>CKS Slavia · Ruda Śląska</span>
          <VersionTag />
        </footer>
      </div>

      {/* ── Dolna nawigacja (telefon) ──────────────────────────────── */}
      <nav
        aria-label="Główne"
        className="fixed inset-x-0 bottom-0 z-40 border-t border-line bg-card/90 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl md:hidden"
      >
        <div className="mx-auto grid max-w-xl grid-cols-6 px-1">
          {bottomItems.map((item) => {
            const active = isActive(pathname, item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? "page" : undefined}
                aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
                className={`flex min-h-[64px] flex-col items-center justify-center gap-1 px-0.5 py-1.5 text-[11px] leading-tight font-semibold transition-colors duration-300 ${ease} ${
                  active ? "text-accent-text" : "text-mute"
                }`}
              >
                <span
                  className={`relative grid h-8 w-12 place-items-center rounded-full transition-all duration-300 ${ease} ${
                    active ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.85)]" : ""
                  }`}
                >
                  <Icon name={item.icon} />
                  {item.badge ? <UnreadBadge unread={unread} className="absolute -top-1.5 -right-1" /> : null}
                </span>
                <span className="max-w-full truncate">{item.short}</span>
              </Link>
            );
          })}
          <button
            type="button"
            onClick={() => setSheetOpen(true)}
            aria-expanded={sheetOpen}
            aria-label="Więcej sekcji"
            className={`flex min-h-[64px] flex-col items-center justify-center gap-1 px-0.5 py-1.5 text-[11px] leading-tight font-semibold transition-colors duration-300 ${ease} ${
              sheetActive || sheetOpen ? "text-accent-text" : "text-mute"
            }`}
          >
            <span
              className={`grid h-8 w-12 place-items-center rounded-full transition-all duration-300 ${ease} ${
                sheetActive ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.85)]" : ""
              }`}
            >
              <Icon name="more" />
            </span>
            Więcej
          </button>
        </div>
      </nav>

      {/* ── Arkusz „Więcej" (telefon) ──────────────────────────────── */}
      {sheetOpen ? (
        <div className="fixed inset-0 z-50 md:hidden" role="dialog" aria-modal="true" aria-label="Więcej sekcji">
          <button
            type="button"
            aria-label="Zamknij menu"
            className="fade-in absolute inset-0 h-full w-full bg-black/60 backdrop-blur-sm"
            onClick={() => setSheetOpen(false)}
          />
          <div className="sheet-up absolute inset-x-0 bottom-0 max-h-[86dvh] overflow-y-auto rounded-t-[30px] border-t border-line bg-card px-4 pt-3 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-[0_-24px_64px_-24px_rgba(0,0,0,0.9)]">
            <div aria-hidden className="mx-auto mb-4 h-1.5 w-12 rounded-full bg-line" />
            <div className="mb-4 flex items-center gap-3">
              <Initials name={displayName} />
              <div className="min-w-0 flex-1">
                <p className="truncate text-base font-bold">{displayName}</p>
                <p className="truncate text-sm text-mute">
                  {role} · CKS Slavia · Ruda Śląska
                </p>
              </div>
              <button
                type="button"
                aria-label="Zamknij menu"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={() => setSheetOpen(false)}
              >
                <Icon name="close" />
              </button>
            </div>
            {modeSelect ? <div className="mb-4">{modeSelect}</div> : null}
            <nav aria-label="Pozostałe sekcje" className="flex flex-col gap-1">
              {sheetItems.map((item) => {
                const active = isActive(pathname, item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={`flex min-h-[52px] items-center gap-3 rounded-2xl px-3 text-[15px] font-semibold transition-all duration-300 ${ease} ${
                      active ? "bg-accent text-on-accent" : "text-paper hover:bg-raised"
                    }`}
                  >
                    <Icon name={item.icon} />
                    <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    {item.badge ? <UnreadBadge unread={unread} className={active ? "bg-on-accent text-accent" : ""} /> : null}
                  </Link>
                );
              })}
            </nav>
            <div className="mt-4 flex gap-2 border-t border-line pt-4">
              <button
                type="button"
                className="min-h-12 flex-1 rounded-2xl border border-line text-sm font-semibold transition-colors duration-300 hover:bg-raised"
                onClick={toggleTheme}
              >
                Motyw: {theme === "light" ? t.light : t.dark}
              </button>
              <button
                type="button"
                className="min-h-12 flex-1 rounded-2xl border border-line text-sm font-semibold transition-colors duration-300 hover:bg-raised"
                onClick={() => void session.logout()}
              >
                {t.signOut}
              </button>
            </div>
            <p className="mt-4 text-center text-[11px] text-faint">
              <VersionTag />
            </p>
          </div>
        </div>
      ) : null}

      {/* ── Paleta wyszukiwania ⌘K ─────────────────────────────────── */}
      {paletteOpen ? (
        <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-label="Wyszukiwarka globalna">
          <button
            type="button"
            aria-label="Zamknij wyszukiwarkę"
            className="fade-in absolute inset-0 h-full w-full bg-black/60 backdrop-blur-sm"
            onClick={() => setPaletteOpen(false)}
          />
          <div className="palette-in relative mx-auto mt-[max(16px,env(safe-area-inset-top))] w-[calc(100%-24px)] max-w-xl overflow-hidden rounded-[26px] border border-line bg-card shadow-[0_32px_80px_-24px_rgba(0,0,0,0.95)] sm:mt-[10dvh]">
            <form onSubmit={paletteSubmit} className="flex items-center gap-2 border-b border-line px-4">
              <span className="shrink-0 text-mute">
                <Icon name="search" />
              </span>
              <label className="sr-only" htmlFor="palette-search">
                {t.search}
              </label>
              <input
                id="palette-search"
                ref={paletteInputRef}
                className="min-h-14 w-full min-w-0 bg-transparent text-base outline-none"
                placeholder="Szukaj zawodnika, planu, wydarzenia…"
                value={paletteQuery}
                onChange={(event) => {
                  setPaletteQuery(event.target.value);
                  setPaletteIndex(0);
                  if (event.target.value.trim().length < 2) setPaletteHits([]);
                }}
                onKeyDown={paletteKeys}
                autoComplete="off"
                enterKeyHint="search"
              />
              <kbd className="hidden shrink-0 rounded-md border border-line bg-raised px-1.5 py-0.5 text-[11px] font-bold text-faint sm:block">
                ESC
              </kbd>
              <button
                type="button"
                aria-label="Zamknij wyszukiwarkę"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-300 hover:bg-raised hover:text-paper sm:hidden"
                onClick={() => setPaletteOpen(false)}
              >
                <Icon name="close" />
              </button>
            </form>
            <div className="max-h-[min(56dvh,480px)] overflow-y-auto p-2" role="listbox" aria-label="Wyniki wyszukiwania">
              {paletteEntries.length === 0 ? (
                <p className="px-3 py-6 text-center text-sm text-mute">{t.noResults}</p>
              ) : (
                paletteEntries.map((entry, index) => (
                  <Link
                    key={`${entry.href}-${entry.label}-${index}`}
                    href={entry.href}
                    role="option"
                    aria-selected={index === paletteIndex}
                    onMouseEnter={() => setPaletteIndex(index)}
                    onClick={() => setPaletteOpen(false)}
                    className={`flex min-h-[52px] items-center gap-3 rounded-2xl px-3 transition-colors duration-200 ${ease} ${
                      index === paletteIndex ? "bg-raised text-paper" : "text-mute"
                    }`}
                  >
                    <span className={index === paletteIndex ? "text-accent-text" : ""}>
                      <Icon name={entry.icon} />
                    </span>
                    <span className="min-w-0 flex-1 truncate text-[15px] font-semibold text-paper">{entry.label}</span>
                    <span className="shrink-0 text-xs text-faint">{entry.hint}</span>
                  </Link>
                ))
              )}
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
