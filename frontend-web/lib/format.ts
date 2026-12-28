export function adjustKg(current: number, steps: number, stepKg = 2.5) {
  const next = Math.round((current + steps * stepKg) * 100) / 100;
  return next < 0 ? 0 : next;
}

export function formatKg(value: number | null | undefined) {
  if (value == null || Number.isNaN(value)) return "—";
  return Number.isInteger(value) ? `${value}` : value.toFixed(1);
}

export function isoDate(date: Date) {
  const y = date.getFullYear();
  const m = `${date.getMonth() + 1}`.padStart(2, "0");
  const d = `${date.getDate()}`.padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function shiftDate(iso: string, days: number) {
  const [y, m, d] = iso.split("-").map(Number);
  const date = new Date(y, (m ?? 1) - 1, d ?? 1);
  date.setDate(date.getDate() + days);
  return isoDate(date);
}

export function todayIso() {
  return isoDate(new Date());
}

export function weekdayPl(iso: string) {
  const [y, m, d] = iso.split("-").map(Number);
  return new Date(y, (m ?? 1) - 1, d ?? 1).toLocaleDateString("pl-PL", {
    weekday: "long",
    day: "numeric",
    month: "long",
  });
}

/** Błąd daty z przyszłości (rekord/masa nie mogą być „na zapas"). */
export function futureDateError(iso: string, label = "Data"): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return `${label}: podaj datę w formacie RRRR-MM-DD.`;
  if (iso > todayIso()) return `${label} nie może być z przyszłości.`;
  return null;
}
