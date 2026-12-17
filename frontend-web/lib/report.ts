/**
 * Raport miesięczny (pozycja 8) — czysta logika weba: lista miesięcy do
 * wyboru i polskie etykiety. Dane i PDF liczy backend.
 */

const MONTH_NAMES = [
  "styczeń",
  "luty",
  "marzec",
  "kwiecień",
  "maj",
  "czerwiec",
  "lipiec",
  "sierpień",
  "wrzesień",
  "październik",
  "listopad",
  "grudzień",
] as const;

export function monthKey(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
}

export function monthLabel(key: string): string {
  const [year, month] = key.split("-").map(Number);
  const name = MONTH_NAMES[month - 1] ?? "miesiąc";
  return `${name} ${year}`;
}

/** Ostatnie `count` miesięcy (bieżący pierwszy) jako opcje wyboru. */
export function monthOptions(count = 12, now = new Date()): { key: string; label: string }[] {
  const options: { key: string; label: string }[] = [];
  for (let i = 0; i < count; i += 1) {
    const date = new Date(now.getFullYear(), now.getMonth() - i, 1);
    const key = monthKey(date);
    options.push({ key, label: monthLabel(key) });
  }
  return options;
}

export function deltaLabel(value: number | null | undefined, suffix: string): string {
  if (value == null) return "—";
  if (Math.abs(value) < 0.005) return `bez zmian${suffix}`;
  const formatted = Math.abs(value).toLocaleString("pl-PL", { maximumFractionDigits: 2 });
  return `${value > 0 ? "+" : "−"}${formatted}${suffix} w miesiącu`;
}

export function percentLabel(value: number | null | undefined): string {
  if (value == null) return "—";
  return `${Math.round(value * 100)}%`;
}
