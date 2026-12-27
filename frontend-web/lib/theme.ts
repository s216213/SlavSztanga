export type ThemePref = "light" | "dark" | "system";
export type AccentPref = "red" | "lime" | "blue" | "violet";

export const ACCENTS: { key: AccentPref; label: string; color: string }[] = [
  { key: "red", label: "Czerwień", color: "#c62828" },
  { key: "lime", label: "Limonka", color: "#65a30d" },
  { key: "blue", label: "Błękit", color: "#2563eb" },
  { key: "violet", label: "Fiolet", color: "#7c3aed" },
];

export function readThemePref(): ThemePref {
  const value = localStorage.getItem("slavsztanga.theme");
  return value === "dark" || value === "system" ? value : "light";
}

export function readAccentPref(): AccentPref {
  const value = localStorage.getItem("slavsztanga.accent");
  return ACCENTS.some((accent) => accent.key === value) ? (value as AccentPref) : "red";
}

export function resolvedTheme(pref: ThemePref): "light" | "dark" {
  if (pref !== "system") return pref;
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

export function applyTheme(pref: ThemePref) {
  localStorage.setItem("slavsztanga.theme", pref);
  document.documentElement.dataset.theme = resolvedTheme(pref);
}

export function applyAccent(pref: AccentPref) {
  localStorage.setItem("slavsztanga.accent", pref);
  document.documentElement.dataset.accent = pref;
}
