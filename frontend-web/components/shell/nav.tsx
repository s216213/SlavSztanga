"use client";

import Link from "next/link";
import { Icon } from "@/components/ui";
import { bottomItems, navSections, type NavItem, type NavSection } from "@/lib/routes";
import type { Mode } from "@/lib/types";

export type { NavItem, NavSection };

/** Nawigacja wynika z jednej tabeli tras (lib/routes.ts) — tu tylko wygląd. */
export const sections: Record<Mode, NavSection[]> = {
  coach: navSections("coach"),
  athlete: navSections("athlete"),
  admin: navSections("admin"),
};

export const bottomHrefs: Record<Mode, string[]> = {
  coach: bottomItems("coach").map((item) => item.href),
  athlete: bottomItems("athlete").map((item) => item.href),
  admin: bottomItems("admin").map((item) => item.href),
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

type PaletteHit = { id: string; slug?: string | null; name: string; date?: string; hidden?: boolean };

export type PaletteResult = { exercises: PaletteHit[]; athletes: PaletteHit[]; plans: PaletteHit[]; logs?: PaletteHit[]; events?: PaletteHit[] };

export type PaletteEntry = { href: string; label: string; hint: string; icon: string };
