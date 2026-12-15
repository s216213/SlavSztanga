"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { Icon, Pending } from "@/components/ui";
import { api, readAccess, readView, writeView, wsUrl } from "@/lib/api";
import { modes, t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";
import type { Mode, Note } from "@/lib/types";

const links: Record<Mode, { href: string; label: string; icon: string }[]> = {
  coach: [
    { href: "/dashboard", label: t.dashboard, icon: "dashboard" },
    { href: "/athletes", label: t.athletes, icon: "athletes" },
    { href: "/plans", label: t.plans, icon: "plans" },
    { href: "/dictionary", label: t.dictionary, icon: "dictionary" },
    { href: "/attendance", label: t.attendance, icon: "attendance" },
    { href: "/ranking", label: t.ranking, icon: "ranking" },
    { href: "/archive", label: t.archiveList, icon: "history" },
  ],
  athlete: [
    { href: "/today", label: t.today, icon: "today" },
    { href: "/history", label: t.history, icon: "history" },
    { href: "/records", label: t.records, icon: "records" },
    { href: "/progress", label: t.progress, icon: "progress" },
    { href: "/ranking", label: t.ranking, icon: "ranking" },
    { href: "/achievements", label: t.achievements, icon: "achievements" },
  ],
  admin: [
    { href: "/admin", label: t.admin, icon: "admin" },
    { href: "/admin/users", label: t.users, icon: "users" },
    { href: "/dictionary", label: t.dictionary, icon: "dictionary" },
    { href: "/admin/achievements", label: t.achievements, icon: "achievements" },
    { href: "/admin/settings", label: t.settings, icon: "settings" },
    { href: "/admin/dev", label: t.devTools, icon: "dev" },
    { href: "/admin/audit", label: t.audit, icon: "audit" },
    { href: "/archive", label: t.archiveList, icon: "history" },
  ],
};

function NavLinks({
  items,
  pathname,
}: {
  items: { href: string; label: string; icon: string }[];
  pathname: string;
}) {
  return (
    <nav aria-label="Główne" className="flex w-full flex-wrap gap-1">
      {items.map((item) => {
        const active = pathname === item.href || (item.href !== "/admin" && pathname.startsWith(`${item.href}/`));
        return (
          <Link
            key={item.href}
            href={item.href}
            aria-current={active ? "page" : undefined}
            className={`inline-flex min-h-11 items-center gap-2 rounded-full px-3 text-sm font-semibold transition-colors duration-150 ${active ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.8)]" : "text-paper hover:bg-raised"}`}
          >
            <Icon name={item.icon} />
            {item.label}
          </Link>
        );
      })}
    </nav>
  );
}

export function Shell({ children }: { children: React.ReactNode }) {
  const session = useSession();
  const pathname = usePathname();
  const router = useRouter();
  const [unread, setUnread] = useState(0);
  const [theme, setTheme] = useState(() =>
    typeof window === "undefined" ? "dark" : (localStorage.getItem("slavsztanga.theme") ?? "dark"),
  );
  const [viewAs, setViewAs] = useState<string | null>(() => (typeof window === "undefined" ? null : readView()));
  const [query, setQuery] = useState("");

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
      const data = await api<{ notifications: Note[] }>("/notifications");
      if (!stop) setUnread(data.notifications.filter((note) => !note.read_at).length);
    }

    function connect() {
      const token = readAccess();
      if (!token || stop) return;
      socket = new WebSocket(wsUrl(token));
      socket.onmessage = () => {
        void loadNotes();
      };
    }

    void loadNotes();
    connect();
    return () => {
      stop = true;
      socket?.close();
    };
  }, [session.status, session.user]);

  useEffect(() => {
    document.documentElement.dataset.theme = theme;
  }, [theme]);

  useEffect(() => {
    const sync = () => setViewAs(readView());
    window.addEventListener("slavsztanga-view", sync);
    return () => window.removeEventListener("slavsztanga-view", sync);
  }, []);

  function toggleTheme() {
    const next = theme === "light" ? "dark" : "light";
    setTheme(next);
    localStorage.setItem("slavsztanga.theme", next);
    document.documentElement.dataset.theme = next;
  }

  if (session.status !== "ready" || !session.user || session.user.must_change_password) {
    return (
      <main className="mx-auto w-full max-w-6xl px-4 py-6">
        <Pending />
      </main>
    );
  }

  const nav = links[session.mode];
  const role = modes[session.mode] ?? session.mode;

  function search(event: FormEvent) {
    event.preventDefault();
    if (query.trim()) router.push(`/search?q=${encodeURIComponent(query.trim())}`);
  }

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-40 border-b border-line bg-ink/80 shadow-[0_12px_32px_-24px_rgba(0,0,0,0.9)] backdrop-blur-xl">
        <div className="mx-auto flex max-w-6xl flex-col gap-2 px-4 py-3">
          <div className="flex flex-wrap items-center gap-2">
            <Link href={homePath(session.mode)} className="text-lg font-black tracking-[-0.02em]">
              {t.app}
              <span className="text-accent">.</span>
            </Link>
            <span className="text-xs font-semibold tracking-wide text-mute uppercase">{role}</span>
            <div className="ml-auto flex flex-wrap items-center justify-end gap-2">
              <form className="hidden lg:block" onSubmit={search}>
                <label className="sr-only" htmlFor="global-search">
                  {t.search}
                </label>
                <input
                  id="global-search"
                  className="min-h-11 w-44 rounded-xl border border-line bg-ink px-3 text-sm"
                  placeholder={t.search}
                  value={query}
                  onChange={(event) => setQuery(event.target.value)}
                />
              </form>
              <Link href="/notifications" className="relative inline-flex min-h-11 min-w-11 items-center justify-center rounded-full text-paper" aria-label={t.notifications}>
                <Icon name="bell" />
                {unread > 0 ? <span className="absolute top-1 right-1 h-2 w-2 rounded-full bg-accent" /> : null}
              </Link>
              {session.modes.length > 1 ? (
                <label>
                  <span className="sr-only">Widok</span>
                  <select
                    className="min-h-11 rounded-full border border-line bg-ink px-3 text-sm text-paper"
                    value={session.mode}
                    onChange={(event) => {
                      const next = event.target.value as Mode;
                      session.setMode(next);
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
              ) : null}
              <button type="button" className="min-h-11 rounded-full px-3 text-sm font-semibold" onClick={toggleTheme}>
                {theme === "light" ? t.dark : t.light}
              </button>
              <button type="button" className="min-h-11 rounded-full border border-line px-3 text-sm font-semibold" onClick={() => void session.logout()}>
                {t.signOut}
              </button>
            </div>
          </div>
          <form className="lg:hidden" onSubmit={search}>
            <label className="sr-only" htmlFor="global-search-mobile">
              {t.search}
            </label>
            <input
              id="global-search-mobile"
              className="min-h-11 w-full rounded-xl border border-line bg-ink px-3 text-sm"
              placeholder={t.search}
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
          </form>
          <NavLinks items={nav} pathname={pathname} />
        </div>
      </header>
      <main key={pathname} className="page-in mx-auto w-full max-w-6xl px-4 py-6">
        {viewAs ? (
          <p className="mb-4 rounded-xl border border-warn/30 bg-warn/15 px-4 py-3 text-sm" role="status">
            Podgląd jako zawodnik — tylko odczyt.{" "}
            <button
              type="button"
              className="min-h-11 font-semibold underline"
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
    </div>
  );
}
