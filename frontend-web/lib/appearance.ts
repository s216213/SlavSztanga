/** Wygląd 2.0: motyw jasny/ciemny/systemowy + dynamiczny rozmiar czcionki. */

export type ThemePreference = "light" | "dark" | "system";
export type FontScale = "s" | "m" | "l" | "xl";

export const THEME_KEY = "slavsztanga.theme";
export const FONT_SCALE_KEY = "slavsztanga.font-scale";
export const APPEARANCE_EVENT = "slavsztanga-appearance";

export const themeOptions: { key: ThemePreference; label: string; hint: string }[] = [
  { key: "light", label: "Jasny", hint: "Zawsze jasne tło" },
  { key: "dark", label: "Ciemny", hint: "Zawsze ciemne tło" },
  { key: "system", label: "Systemowy", hint: "Jak w systemie" },
];

export const fontScaleOptions: { key: FontScale; label: string; factor: number }[] = [
  { key: "s", label: "Mała", factor: 0.9 },
  { key: "m", label: "Standardowa", factor: 1 },
  { key: "l", label: "Duża", factor: 1.125 },
  { key: "xl", label: "Bardzo duża", factor: 1.25 },
];

export function parseTheme(value: string | null | undefined): ThemePreference {
  return value === "light" || value === "system" ? value : "dark";
}

export function parseFontScale(value: string | null | undefined): FontScale {
  return value === "s" || value === "l" || value === "xl" ? value : "m";
}

/** Następny motyw przy przełączaniu w nagłówku: ciemny → jasny → systemowy. */
export function nextTheme(current: ThemePreference): ThemePreference {
  return current === "dark" ? "light" : current === "light" ? "system" : "dark";
}

export function themeLabel(theme: ThemePreference): string {
  return themeOptions.find((option) => option.key === theme)?.label ?? "Ciemny";
}

export function readAppearance(): { theme: ThemePreference; fontScale: FontScale } {
  if (typeof window === "undefined") return { theme: "dark", fontScale: "m" };
  try {
    return {
      theme: parseTheme(localStorage.getItem(THEME_KEY)),
      fontScale: parseFontScale(localStorage.getItem(FONT_SCALE_KEY)),
    };
  } catch {
    return { theme: "dark", fontScale: "m" };
  }
}

export function applyAppearance(theme: ThemePreference, fontScale: FontScale) {
  if (typeof document === "undefined") return;
  document.documentElement.dataset.theme = theme;
  document.documentElement.dataset.fontScale = fontScale;
}

export function saveAppearance(theme: ThemePreference, fontScale: FontScale) {
  applyAppearance(theme, fontScale);
  try {
    localStorage.setItem(THEME_KEY, theme);
    localStorage.setItem(FONT_SCALE_KEY, fontScale);
  } catch {
    /* tryb prywatny — wygląd działa do końca sesji */
  }
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent(APPEARANCE_EVENT, { detail: { theme, fontScale } }));
  }
}

export function onboardingKey(userId: string): string {
  return `slavsztanga.onboarding.v2.${userId}`;
}
