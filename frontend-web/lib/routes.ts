import type { Mode } from "./types";

/**
 * Jedna tabela trasa × tryb: z niej wynika strażnik (guard), nawigacja
 * boczna/dolna i paleta ⌘K. Dodanie trasy = jeden wiersz tutaj; link
 * warunkowy sprawdzamy przez pathAllowed, żeby nie pokazywać martwych
 * odnośników w trybie, który i tak odbiłby się od guarda.
 */
export type RouteNav = { section: string; order: number };

export type RouteEntry = {
  href: string;
  label: string;
  short: string;
  icon: string;
  badge?: boolean;
  /** Tryby, które mogą otworzyć trasę (guard). */
  modes: Mode[];
  /** Obecność w nawigacji per tryb (brak = trasa tylko z linków/karty). */
  nav?: Partial<Record<Mode, RouteNav>>;
  /** Kolejność w dolnej nawigacji telefonu per tryb. */
  bottom?: Partial<Record<Mode, number>>;
};

const ALL: Mode[] = ["athlete", "coach", "admin"];
const STAFF: Mode[] = ["coach", "admin"];
const n = (section: string, order: number): RouteNav => ({ section, order });

export const ROUTES: RouteEntry[] = [
  { href: "/dashboard", label: "Dziś", short: "Dziś", icon: "dashboard", modes: ["coach"],
    nav: { coach: n("Trening", 1) }, bottom: { coach: 1 } },
  { href: "/today", label: "Dziś", short: "Dziś", icon: "today", modes: ["athlete"],
    nav: { athlete: n("Trening", 1) }, bottom: { athlete: 1 } },
  { href: "/athletes", label: "Zawodnicy", short: "Zawodnicy", icon: "athletes", modes: STAFF,
    nav: { coach: n("Trening", 2), admin: n("Trening", 2) }, bottom: { coach: 2 } },
  { href: "/plans", label: "Plany", short: "Plany", icon: "today", modes: STAFF,
    nav: { coach: n("Trening", 3), admin: n("Trening", 5) }, bottom: { coach: 3 } },
  { href: "/extra-sessions", label: "Treningi dodatkowe", short: "Dodatkowe", icon: "today", modes: STAFF,
    nav: { coach: n("Trening", 4), admin: n("Trening", 6) } },
  { href: "/programs", label: "Programy", short: "Programy", icon: "progress", modes: STAFF,
    nav: { coach: n("Trening", 5), admin: n("Trening", 7) } },
  { href: "/events", label: "Zawody i wydarzenia", short: "Zawody", icon: "events", modes: ALL,
    nav: { coach: n("Trening", 6), athlete: n("Trening", 5), admin: n("Trening", 8) },
    bottom: { coach: 4, athlete: 3, admin: 3 } },
  { href: "/progression", label: "Automatyczna progresja", short: "Progresja", icon: "ranking", modes: STAFF,
    nav: { coach: n("Trening", 7), admin: n("Trening", 9) } },
  { href: "/report", label: "Raport miesięczny", short: "Raport", icon: "progress", modes: ALL,
    nav: { coach: n("Trening", 8), athlete: n("Trening", 6), admin: n("Trening", 10) } },
  { href: "/attendance", label: "Obecność", short: "Obecność", icon: "attendance", modes: ALL,
    nav: { athlete: n("Trening", 2), coach: n("Klub", 2), admin: n("Trening", 3) } },
  { href: "/records", label: "Rekordy", short: "Rekordy", icon: "records", modes: ALL,
    nav: { athlete: n("Trening", 3) }, bottom: { athlete: 2 } },
  { href: "/achievements", label: "Osiągnięcia", short: "Osiągnięcia", icon: "achievements", modes: ["athlete"],
    nav: { athlete: n("Trening", 4) } },
  { href: "/notifications", label: "Skrzynka", short: "Skrzynka", icon: "inbox", badge: true, modes: ALL,
    nav: { coach: n("Komunikacja", 1), athlete: n("Komunikacja", 1), admin: n("Komunikacja", 1) } },
  { href: "/ranking", label: "Ranking", short: "Ranking", icon: "ranking", modes: ALL,
    nav: { coach: n("Komunikacja", 2), athlete: n("Klub", 3), admin: n("Trening", 4) },
    bottom: { coach: 5, admin: 4 } },
  { href: "/club", label: "Panel klubu", short: "Klub", icon: "athletes", modes: ALL,
    nav: { coach: n("Klub", 1), admin: n("Trening", 1) } },
  { href: "/groups", label: "Grupy", short: "Grupy", icon: "athletes", modes: STAFF,
    nav: { coach: n("Klub", 3), admin: n("Trening", 11) } },
  { href: "/transfer", label: "Import i eksport", short: "Import", icon: "plans", modes: STAFF,
    nav: { coach: n("Klub", 4), admin: n("Trening", 12) } },
  { href: "/dictionary", label: "Słownik ćwiczeń", short: "Słownik", icon: "dictionary", modes: STAFF,
    nav: { coach: n("Klub", 5), admin: n("Trening", 13) } },
  { href: "/archive", label: "Archiwum", short: "Archiwum", icon: "history", modes: STAFF,
    nav: { coach: n("Klub", 6), admin: n("Trening", 15) } },
  { href: "/history", label: "Historia", short: "Historia", icon: "history", modes: ALL,
    nav: { athlete: n("Klub", 1) } },
  { href: "/progress", label: "Statystyki i starty", short: "Statystyki", icon: "progress", modes: ALL,
    nav: { athlete: n("Klub", 2) } },
  { href: "/search", label: "Szukaj", short: "Szukaj", icon: "search", modes: ALL },
  { href: "/admin", label: "Platforma", short: "Platforma", icon: "admin", modes: ["admin"],
    nav: { admin: n("Platforma", 1) }, bottom: { admin: 1 } },
  { href: "/admin/users", label: "Konta", short: "Konta", icon: "users", modes: ["admin"],
    nav: { admin: n("Platforma", 2) }, bottom: { admin: 2 } },
  { href: "/admin/settings", label: "Ustawienia", short: "Ustawienia", icon: "settings", modes: ["admin"],
    nav: { admin: n("Platforma", 3) }, bottom: { admin: 5 } },
  { href: "/admin/audit", label: "Audyt", short: "Audyt", icon: "audit", modes: ["admin"],
    nav: { admin: n("Platforma", 4) } },
  { href: "/admin/dev", label: "Dev tools", short: "Dev tools", icon: "dev", modes: ["admin"],
    nav: { admin: n("Platforma", 5) } },
  { href: "/admin/achievements", label: "Osiągnięcia", short: "Osiągnięcia", icon: "achievements", modes: ["admin"],
    nav: { admin: n("Trening", 14) } },
  { href: "/account", label: "Profil", short: "Profil", icon: "settings", modes: ALL,
    nav: { coach: n("Profil", 1), athlete: n("Profil", 1), admin: n("Profil", 1) },
    bottom: { athlete: 4 } },
];

export function homePath(mode: Mode) {
  if (mode === "athlete") return "/today";
  if (mode === "admin") return "/admin";
  return "/dashboard";
}

function matches(pathname: string, href: string) {
  return pathname === href || pathname.startsWith(`${href}/`);
}

/** Wpis tabeli dla ścieżki (najdłuższy prefiks, np. /admin/users przed /admin). */
export function routeFor(pathname: string): RouteEntry | null {
  let best: RouteEntry | null = null;
  for (const route of ROUTES) {
    if (matches(pathname, route.href) && (!best || route.href.length > best.href.length)) {
      best = route;
    }
  }
  return best;
}

/** Czy bieżący tryb może otworzyć ścieżkę panelu. */
export function pathAllowed(mode: Mode, pathname: string) {
  const route = routeFor(pathname.split("?")[0]);
  return route != null && route.modes.includes(mode);
}

export function guardPath(mode: Mode, pathname: string) {
  return pathAllowed(mode, pathname) ? pathname : homePath(mode);
}

export type NavItem = {
  href: string;
  label: string;
  short: string;
  icon: string;
  badge?: boolean;
};

export type NavSection = { title: string; items: NavItem[] };

const SECTION_ORDER: Record<Mode, string[]> = {
  coach: ["Trening", "Komunikacja", "Klub", "Profil"],
  athlete: ["Trening", "Komunikacja", "Klub", "Profil"],
  admin: ["Platforma", "Trening", "Komunikacja", "Profil"],
};

/** Sekcje nawigacji trybu prosto z tabeli tras. */
export function navSections(mode: Mode): NavSection[] {
  const bySection = new Map<string, { order: number; item: NavItem }[]>();
  for (const route of ROUTES) {
    const nav = route.nav?.[mode];
    if (!nav || !route.modes.includes(mode)) continue;
    const list = bySection.get(nav.section) ?? [];
    list.push({
      order: nav.order,
      item: { href: route.href, label: route.label, short: route.short, icon: route.icon, badge: route.badge },
    });
    bySection.set(nav.section, list);
  }
  return SECTION_ORDER[mode]
    .filter((title) => bySection.has(title))
    .map((title) => ({
      title,
      items: (bySection.get(title) ?? []).sort((a, b) => a.order - b.order).map((row) => row.item),
    }));
}

/** Pozycje dolnej nawigacji telefonu (reszta trafia do arkusza „Więcej"). */
export function bottomItems(mode: Mode): NavItem[] {
  return ROUTES.filter((route) => route.bottom?.[mode] != null && route.modes.includes(mode))
    .sort((a, b) => (a.bottom?.[mode] ?? 0) - (b.bottom?.[mode] ?? 0))
    .map((route) => ({
      href: route.href, label: route.label, short: route.short, icon: route.icon, badge: route.badge,
    }));
}
