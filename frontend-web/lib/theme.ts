export type ThemePref = "light" | "dark" | "system";

export function readThemePref(): ThemePref {
  const value = localStorage.getItem("slavsztanga.theme");
  return value === "dark" || value === "system" ? value : "light";
}

export function resolvedTheme(pref: ThemePref): "light" | "dark" {
  if (pref !== "system") return pref;
  return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
}

export function applyTheme(pref: ThemePref) {
  localStorage.setItem("slavsztanga.theme", pref);
  document.documentElement.dataset.theme = resolvedTheme(pref);
}
