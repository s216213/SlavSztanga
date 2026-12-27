"use client";

import Link from "next/link";
import { Icon } from "@/components/ui";
import { t } from "@/lib/i18n/pl";
import type { Mode } from "@/lib/types";

export type NavItem = {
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

const progression: NavItem = { href: "/progression", label: "Automatyczna progresja", short: "Progresja", icon: "ranking" };

const report: NavItem = { href: "/report", label: "Raport miesięczny", short: "Raport", icon: "progress" };

const dayPlans: NavItem = { href: "/plans", label: "Plany", short: "Plany", icon: "today" };

const extraSessions: NavItem = { href: "/extra-sessions", label: "Treningi dodatkowe", short: "Dodatkowe", icon: "today" };

const programs: NavItem = { href: "/programs", label: "Plany długoterminowe", short: "Programy", icon: "progress" };

export const sections: Record<Mode, NavSection[]> = {
  coach: [
    {
      title: "Trening",
      items: [
        { href: "/dashboard", label: "Dziś", short: "Dziś", icon: "dashboard" },
        { href: "/athletes", label: t.athletes, short: "Zawodnicy", icon: "athletes" },
        dayPlans,
        extraSessions,
        programs,
        events,
        progression,
        report,
      ],
    },
    {
      title: "Komunikacja",
      items: [inbox, { href: "/ranking", label: "Ranking", short: "Ranking", icon: "ranking" }],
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
    { title: "Konto", items: [{ href: "/account", label: "Konto", short: "Konto", icon: "settings" }] },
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
        report,
      ],
    },
    { title: "Komunikacja", items: [inbox] },
    {
      title: "Klub",
      items: [
        { href: "/history", label: t.history, short: "Historia", icon: "history" },
        { href: "/progress", label: "Statystyki i starty", short: "Statystyki", icon: "progress" },
        { href: "/ranking", label: t.ranking, short: "Ranking", icon: "ranking" },
      ],
    },
    { title: "Konto", items: [{ href: "/account", label: "Profil", short: "Profil", icon: "settings" }] },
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
      items: [club, dayPlans, extraSessions, programs, events, progression, report, groups, transfer, dictionary, { href: "/admin/achievements", label: t.achievements, short: "Osiągnięcia", icon: "achievements" }, archive],
    },
    { title: "Komunikacja", items: [inbox] },
    { title: "Konto", items: [{ href: "/account", label: "Konto", short: "Konto", icon: "settings" }] },
  ],
};

/** Pozycje dolnej nawigacji na telefonie (reszta trafia do arkusza „Więcej"). */
/** Główne pozycje (makiety 01–02): maks. 6 z „Więcej", reszta w arkuszu/sekcji Więcej. */
export const bottomHrefs: Record<Mode, string[]> = {
  coach: ["/dashboard", "/athletes", "/plans", "/events", "/ranking"],
  athlete: ["/today", "/records", "/events", "/account"],
  admin: ["/admin", "/admin/users", "/events", "/ranking", "/admin/settings"],
};

export const ease = "ease-[cubic-bezier(.2,0,0,1)]";

export function isActive(pathname: string, href: string) {
  return pathname === href || (href !== "/admin" && pathname.startsWith(`${href}/`));
}

export function UnreadBadge({ unread, className = "" }: { unread: number; className?: string }) {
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

export function SidebarLink({ item, pathname, unread }: { item: NavItem; pathname: string; unread: number }) {
  const active = isActive(pathname, item.href);
  return (
    <Link
      href={item.href}
      aria-current={active ? "page" : undefined}
      aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
      className={`flex min-h-[52px] items-center gap-3.5 rounded-full px-4.5 text-[15px] transition-colors duration-200 ${ease} ${
        active
          ? "bg-[var(--accent-container)] font-bold text-[var(--on-accent-container)]"
          : "font-semibold text-mute hover:bg-ink hover:text-paper active:bg-raised"
      }`}
    >
      <Icon name={item.icon} />
      <span className="min-w-0 flex-1 truncate">{item.label}</span>
      {item.badge ? (
        <UnreadBadge unread={unread} className={active ? "bg-accent text-on-accent" : ""} />
      ) : null}
    </Link>
  );
}

export function RailLink({ item, pathname, unread }: { item: NavItem; pathname: string; unread: number }) {
  const active = isActive(pathname, item.href);
  return (
    <Link
      href={item.href}
      aria-current={active ? "page" : undefined}
      aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
      className={`flex min-h-16 w-[72px] flex-col items-center justify-center gap-1.5 rounded-2xl px-1 py-1.5 text-[11px] leading-tight transition-colors duration-200 ${ease} ${
        active ? "font-bold text-paper" : "font-semibold text-mute hover:text-paper"
      }`}
    >
      <span
        className={`relative grid h-9 w-16 place-items-center rounded-full transition-colors duration-200 ${ease} ${
          active ? "bg-[var(--accent-container)] text-[var(--on-accent-container)]" : ""
        }`}
      >
        <Icon name={item.icon} />
        {item.badge ? <UnreadBadge unread={unread} className="absolute -top-1.5 -right-1" /> : null}
      </span>
      <span className="max-w-full truncate">{item.short}</span>
    </Link>
  );
}

type PaletteHit = { id: string; slug?: string | null; name: string; date?: string };

export type PaletteResult = { exercises: PaletteHit[]; athletes: PaletteHit[]; plans: PaletteHit[]; logs?: PaletteHit[]; events?: PaletteHit[] };

export type PaletteEntry = { href: string; label: string; hint: string; icon: string };
