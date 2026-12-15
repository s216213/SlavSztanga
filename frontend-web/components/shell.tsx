"use client";

import Image from "next/image";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { api, readAccess, wsUrl } from "@/lib/api";
import { modes, t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";
import type { Mode, Note } from "@/lib/types";

const links: Record<Mode, { href: string; label: string }[]> = {
  coach: [
    { href: "/dashboard", label: t.dashboard },
    { href: "/athletes", label: t.athletes },
    { href: "/plans", label: t.plans },
    { href: "/dictionary", label: t.dictionary },
    { href: "/attendance", label: t.attendance },
    { href: "/ranking", label: t.ranking },
  ],
  athlete: [
    { href: "/today", label: t.today },
    { href: "/history", label: t.history },
    { href: "/records", label: t.records },
    { href: "/progress", label: t.progress },
    { href: "/ranking", label: t.ranking },
    { href: "/achievements", label: t.achievements },
  ],
  admin: [
    { href: "/admin", label: t.admin },
    { href: "/admin/users", label: t.users },
    { href: "/dictionary", label: t.dictionary },
    { href: "/admin/achievements", label: t.achievements },
    { href: "/admin/settings", label: t.settings },
    { href: "/admin/audit", label: t.audit },
  ],
};

export function Shell({ children }: { children: React.ReactNode }) {
  const session = useSession();
  const pathname = usePathname();
  const router = useRouter();
  const [unread, setUnread] = useState(0);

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

  if (session.status !== "ready" || !session.user || session.user.must_change_password) {
    return <main className="p-8 text-mute">{t.loading}</main>;
  }

  const nav = links[session.mode];

  return (
    <div className="mx-auto flex min-h-screen w-full max-w-6xl flex-col md:flex-row">
      <aside className="flex flex-col gap-6 border-line px-5 py-6 md:w-60 md:border-r">
        <div>
          <Link
            href={homePath(session.mode)}
            className="flex items-center gap-3 text-2xl font-semibold tracking-tight"
          >
            <Image
              src="/brand/icon.png"
              alt=""
              width={40}
              height={40}
              className="rounded-[22%]"
              priority
            />
            {t.app}
          </Link>
          <a href={t.clubUrl} className="mt-1 block text-sm text-mute">
            {t.club}
          </a>
        </div>
        {session.modes.length > 1 ? (
          <label className="text-sm text-mute">
            Widok
            <select
              className="mt-1 min-h-12 w-full rounded-2xl border border-line bg-ink px-3 text-paper"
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
        <nav aria-label="Główne" className="flex gap-2 overflow-x-auto md:flex-col">
          {nav.map((item) => {
            const active =
              pathname === item.href || (item.href !== "/admin" && pathname.startsWith(`${item.href}/`));
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`rounded-2xl px-3 py-2 whitespace-nowrap ${active ? "bg-accent text-white" : "text-paper"}`}
              >
                {item.label}
              </Link>
            );
          })}
          <Link href="/notifications" className="rounded-2xl px-3 py-2 text-paper">
            {t.notifications}
            {unread > 0 ? <span className="ml-2 text-accent">{unread}</span> : null}
          </Link>
        </nav>
        <div className="mt-auto hidden text-sm text-mute md:block">
          <p>{session.user.display_name}</p>
          <button type="button" className="mt-2 underline" onClick={() => void session.logout()}>
            {t.signOut}
          </button>
        </div>
      </aside>
      <div className="flex-1 px-5 py-6 pb-24 md:pb-8">{children}</div>
    </div>
  );
}
