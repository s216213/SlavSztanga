import type { Mode } from "./types";

function homePath(mode: Mode) {
  if (mode === "athlete") return "/today";
  if (mode === "admin") return "/admin";
  return "/dashboard";
}

const SHARED = ["/notifications", "/search", "/account", "/events", "/report", "/club"];

const ATHLETE = [
  "/today",
  "/attendance",
  "/records",
  "/achievements",
  "/history",
  "/progress",
  "/ranking",
  ...SHARED,
];

const COACH = [
  "/dashboard",
  "/athletes",
  "/history",
  "/records",
  "/progress",
  "/plans",
  "/extra-sessions",
  "/programs",
  "/progression",
  "/ranking",
  "/attendance",
  "/groups",
  "/transfer",
  "/dictionary",
  "/archive",
  ...SHARED,
];

const ADMIN = [
  "/admin",
  "/history",
  "/records",
  "/progress",
  "/plans",
  "/extra-sessions",
  "/programs",
  "/progression",
  "/groups",
  "/transfer",
  "/dictionary",
  "/archive",
  ...SHARED,
];

const BY_MODE: Record<Mode, string[]> = {
  athlete: ATHLETE,
  coach: COACH,
  admin: ADMIN,
};

function matches(pathname: string, href: string) {
  return pathname === href || pathname.startsWith(`${href}/`);
}

/** Czy bieżący tryb może otworzyć ścieżkę panelu. */
export function pathAllowed(mode: Mode, pathname: string) {
  if (pathname === "/readiness" || pathname.startsWith("/readiness/")) return false;
  return BY_MODE[mode].some((href) => matches(pathname, href));
}

export function guardPath(mode: Mode, pathname: string) {
  return pathAllowed(mode, pathname) ? pathname : homePath(mode);
}
