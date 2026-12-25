/** Grupowanie i względny czas powiadomień — jak w aplikacjach mobilnych. */

const warsawDay = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Europe/Warsaw",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

const warsawTime = new Intl.DateTimeFormat("pl-PL", {
  timeZone: "Europe/Warsaw",
  hour: "2-digit",
  minute: "2-digit",
});

/** Klucz dnia RRRR-MM-DD w strefie Europe/Warsaw. */
export function warsawDayKey(date: Date): string {
  return warsawDay.format(date);
}

function shiftDayKey(key: string, days: number): string {
  const [year, month, day] = key.split("-").map(Number);
  const date = new Date(Date.UTC(year, (month ?? 1) - 1, (day ?? 1) + days));
  return date.toISOString().slice(0, 10);
}

export type NoteGroup<T> = { label: "Dziś" | "Wczoraj" | "Wcześniejsze"; notes: T[] };

export type CollapsedNote<T> = T & { group_count?: number; group_ids?: string[] };

/** Zwija kolejne osiągnięcia z tego samego dnia w jedną kartę. */
export function collapseAchievements<T extends { id: string; kind?: string; created_at: string; title?: string }>(
  notes: T[],
): CollapsedNote<T>[] {
  const out: CollapsedNote<T>[] = [];
  for (const note of notes) {
    const last = out[out.length - 1];
    if (
      note.kind === "achievement" &&
      last?.kind === "achievement" &&
      warsawDayKey(new Date(last.created_at)) === warsawDayKey(new Date(note.created_at))
    ) {
      const ids = last.group_ids ?? [last.id];
      last.group_ids = [...ids, note.id];
      last.group_count = last.group_ids.length;
      last.title = `${last.group_count} nowych osiągnięć`;
      continue;
    }
    out.push({ ...note });
  }
  return out;
}

/** Grupuje powiadomienia: Dziś / Wczoraj / Wcześniejsze (kolejność wejściowa zachowana). */
export function groupNotes<T extends { created_at: string }>(
  notes: T[],
  now: Date = new Date(),
): NoteGroup<T>[] {
  const today = warsawDayKey(now);
  const yesterday = shiftDayKey(today, -1);
  const groups: NoteGroup<T>[] = [
    { label: "Dziś", notes: [] },
    { label: "Wczoraj", notes: [] },
    { label: "Wcześniejsze", notes: [] },
  ];
  for (const note of notes) {
    const key = warsawDayKey(new Date(note.created_at));
    if (key === today) groups[0].notes.push(note);
    else if (key === yesterday) groups[1].notes.push(note);
    else groups[2].notes.push(note);
  }
  return groups.filter((group) => group.notes.length > 0);
}

/** Względny czas po polsku: „przed chwilą”, „5 min temu”, „dziś 15:44”, „wczoraj 9:05”, „12 gru, 18:20”. */
export function relativeTimePl(iso: string, now: Date = new Date()): string {
  const date = new Date(iso);
  const minutes = Math.floor((now.getTime() - date.getTime()) / 60_000);
  if (minutes < 1) return "przed chwilą";
  if (minutes < 60) return `${minutes} min temu`;
  const today = warsawDayKey(now);
  const key = warsawDayKey(date);
  const time = warsawTime.format(date);
  if (key === today) return `dziś ${time}`;
  if (key === shiftDayKey(today, -1)) return `wczoraj ${time}`;
  const label = date.toLocaleDateString("pl-PL", {
    timeZone: "Europe/Warsaw",
    day: "numeric",
    month: "short",
  });
  return `${label}, ${time}`;
}
