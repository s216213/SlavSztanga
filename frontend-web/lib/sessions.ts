// Etap A: miejsce treningu i typ sesji — etykiety PL, kolory kalendarza
// i czysta logika filtrów (testowana w sessions.test.ts).

export const LOCATION_TYPES = ["club", "public_gym", "home", "other"] as const;
export type LocationType = (typeof LOCATION_TYPES)[number];

export const SESSION_TYPES = ["club", "additional", "own", "recovery"] as const;
export type SessionType = (typeof SESSION_TYPES)[number];

export const LOCATION_LABELS: Record<LocationType, string> = {
  club: "Klub",
  public_gym: "Siłownia publiczna",
  home: "Dom",
  other: "Inne miejsce",
};

export const SESSION_TYPE_LABELS: Record<SessionType, string> = {
  club: "Sesja klubowa",
  additional: "Sesja dodatkowa",
  own: "Trening własny",
  recovery: "Regeneracja",
};

// Kolory miejsca w kalendarzu (web: ciemny motyw + limonka; pozostałe
// miejsca mają własne, rozróżnialne akcenty).
export const LOCATION_COLORS: Record<LocationType, { dot: string; chip: string }> = {
  club: { dot: "#a3e635", chip: "border-lime-400/50 bg-lime-400/10 text-lime-200" },
  public_gym: { dot: "#38bdf8", chip: "border-sky-400/50 bg-sky-400/10 text-sky-200" },
  home: { dot: "#fbbf24", chip: "border-amber-400/50 bg-amber-400/10 text-amber-200" },
  other: { dot: "#c084fc", chip: "border-purple-400/50 bg-purple-400/10 text-purple-200" },
};

export type SessionMeta = {
  location_type?: string | null;
  location_name?: string | null;
  session_type?: string | null;
  starts_at_time?: string | null;
  confirmation_status?: string | null;
};

export function locationLabel(locationType?: string | null): string {
  return LOCATION_LABELS[(locationType ?? "club") as LocationType] ?? "Klub";
}

export function sessionTypeLabel(sessionType?: string | null): string {
  return SESSION_TYPE_LABELS[(sessionType ?? "club") as SessionType] ?? "Sesja klubowa";
}

export function locationColor(locationType?: string | null) {
  return LOCATION_COLORS[(locationType ?? "club") as LocationType] ?? LOCATION_COLORS.club;
}

/** Badge sesji: „Siłownia publiczna · FitPark · 19:30". */
export function sessionBadge(meta: SessionMeta): string {
  const parts = [locationLabel(meta.location_type)];
  if (meta.location_name) parts.push(meta.location_name);
  if (meta.starts_at_time) parts.push(meta.starts_at_time);
  return parts.join(" · ");
}

export function confirmationLabel(status?: string | null): string | null {
  if (status === "pending") return "Czeka na potwierdzenie trenera";
  if (status === "rejected") return "Odrzucona przez trenera";
  return null;
}

/** Filtr kalendarza/listy sesji po miejscu i typie (pusty = wszystko). */
export function filterSessions<T extends SessionMeta>(
  sessions: T[],
  locationType: string,
  sessionType: string,
): T[] {
  return sessions.filter(
    (session) =>
      (!locationType || (session.location_type ?? "club") === locationType) &&
      (!sessionType || (session.session_type ?? "club") === sessionType),
  );
}

/** Daty zastosowania szablonu na N tygodni (podgląd po stronie klienta). */
export function templatePreviewDates(
  weekStartIso: string,
  weeks: number,
  weekdays: number[],
): { week: number; date: string; weekday: number }[] {
  const out: { week: number; date: string; weekday: number }[] = [];
  const start = new Date(`${weekStartIso}T00:00:00Z`);
  if (Number.isNaN(start.getTime())) return out;
  const clampedWeeks = Math.min(16, Math.max(1, Math.trunc(weeks) || 1));
  for (let week = 0; week < clampedWeeks; week += 1) {
    for (const weekday of weekdays) {
      const date = new Date(start);
      date.setUTCDate(date.getUTCDate() + week * 7 + (weekday - 1));
      out.push({ week: week + 1, date: date.toISOString().slice(0, 10), weekday });
    }
  }
  return out;
}
