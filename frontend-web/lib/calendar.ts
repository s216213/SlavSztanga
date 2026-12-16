/** Siatka kalendarza miesiąca i tygodnie — wspólne dla zawodów i obecności. */

export type CalendarDay = {
  /** Klucz dnia RRRR-MM-DD. */
  key: string;
  dayOfMonth: number;
  inMonth: boolean;
};

function keyOf(year: number, month: number, day: number): string {
  return `${year}-${String(month + 1).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
}

/** 42 dni siatki miesiąca (tydzień od poniedziałku), dni spoza miesiąca oznaczone. */
export function monthGrid(year: number, month: number): CalendarDay[] {
  const first = new Date(year, month, 1);
  const startOffset = (first.getDay() + 6) % 7;
  return Array.from({ length: 42 }, (_, index) => {
    const date = new Date(year, month, 1 - startOffset + index);
    return {
      key: keyOf(date.getFullYear(), date.getMonth(), date.getDate()),
      dayOfMonth: date.getDate(),
      inMonth: date.getMonth() === month,
    };
  });
}

/** Poniedziałek tygodnia dla daty RRRR-MM-DD. */
export function mondayOf(iso: string): string {
  const [year, month, day] = iso.split("-").map(Number);
  const date = new Date(year, (month ?? 1) - 1, day ?? 1);
  const diff = date.getDay() === 0 ? -6 : 1 - date.getDay();
  date.setDate(date.getDate() + diff);
  return keyOf(date.getFullYear(), date.getMonth(), date.getDate());
}

/** Etykieta tygodnia: „14–20 grudnia 2026”. */
export function weekLabel(mondayIso: string): string {
  const [year, month, day] = mondayIso.split("-").map(Number);
  const start = new Date(year, (month ?? 1) - 1, day ?? 1);
  const end = new Date(year, (month ?? 1) - 1, (day ?? 1) + 6);
  const startLabel = start.toLocaleDateString("pl-PL", { day: "numeric", month: "long" });
  const endLabel = end.toLocaleDateString("pl-PL", {
    day: "numeric",
    month: "long",
    year: "numeric",
  });
  return start.getMonth() === end.getMonth()
    ? `${start.getDate()}–${endLabel}`
    : `${startLabel} – ${endLabel}`;
}
