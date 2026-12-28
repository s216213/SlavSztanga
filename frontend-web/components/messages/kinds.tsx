"use client";

import { Icon } from "@/components/ui";
import { pathAllowed } from "@/lib/routes";
import type { Mode, Note, NoteAudience } from "@/lib/types";

export type MessageResult = {
  recipients: number;
  skipped?: number;
  self_coach?: boolean;
  push_devices?: number;
  push_accepted?: number;
  push_error?: string | null;
};

export type SentRow = {
  id: string;
  entity_id: string | null;
  details: { kind?: string; recipients?: number; skipped?: number };
  created_at: string;
};

export function pushNote(result: MessageResult): string {
  if ((result.push_accepted ?? 0) > 0) return "Powiadomienie push dostarczono do aplikacji.";
  if (result.push_error) return `Zapisano w skrzynce, ale push nie wyszedł (${result.push_error}).`;
  if ((result.push_devices ?? 0) === 0) return "Zapisano w skrzynce — odbiorca nie ma zarejestrowanej aplikacji do pushy.";
  return "Zapisano w skrzynce powiadomień.";
}

export const KIND_LABELS: Record<string, string> = {
  plan_request: "Prośba o plan",
  presence: "Obecność",
  auto_absence: "Automatyczna nieobecność",
  question: "Pytanie do trenera",
  reminder: "Przypomnienie od trenera",
  announcement: "Ogłoszenie",
  plan: "Nowy plan",
  plan_tomorrow: "Plan na jutro",
  comment: "Komentarz trenera",
  achievement: "Osiągnięcie",
  club_record: "Rekord klubu",
  weekly_summary: "Podsumowanie tygodnia",
  session_confirmation: "Potwierdzenie sesji",
  alert: "Alert",
  start_plan: "Plan startu",
  progression: "Progresja",
  program: "Program treningowy",
  test: "Test powiadomień",
  event_new: "Nowe zawody / wydarzenie",
  event_entry: "Zgłoszenie na zawody",
  event_confirmation: "Potwierdzenie udziału",
  event_changed: "Zmiana wydarzenia",
  event_cancelled: "Odwołane wydarzenie",
  event_deadline: "Termin zgłoszeń",
  event_soon: "Zawody niedługo",
  event_result: "Wynik zawodów",
  event_departure: "Wyjazd na zawody",
};

type KindVisual = { icon: string; tile: string; chip: string };

const ACCENT: Omit<KindVisual, "icon"> = {
  tile: "border-accent/40 bg-accent/15 text-accent-text shadow-[var(--shadow-accent)]",
  chip: "border-accent/40 bg-accent/10 text-accent-text",
};

const GOOD: Omit<KindVisual, "icon"> = {
  tile: "border-good/30 bg-good/15 text-good",
  chip: "border-good/30 bg-good/10 text-good",
};

const INFO: Omit<KindVisual, "icon"> = {
  tile: "border-info/30 bg-info/15 text-info",
  chip: "border-info/30 bg-info/10 text-info",
};

const WARN: Omit<KindVisual, "icon"> = {
  tile: "border-warn/30 bg-warn/15 text-warn",
  chip: "border-warn/30 bg-warn/10 text-warn",
};

const DANGER: Omit<KindVisual, "icon"> = {
  tile: "border-danger/30 bg-danger/15 text-danger",
  chip: "border-danger/30 bg-danger/10 text-danger",
};

const NEUTRAL: Omit<KindVisual, "icon"> = {
  tile: "border-line bg-raised text-mute",
  chip: "border-line bg-raised text-mute",
};

/** Ikona + kolor per typ powiadomienia (nieznany typ = neutralny dzwonek). */
export const KIND_VISUALS: Record<string, KindVisual> = {
  plan: { icon: "plans", ...ACCENT },
  plan_tomorrow: { icon: "today", ...ACCENT },
  plan_request: { icon: "plans", ...ACCENT },
  program: { icon: "plans", ...ACCENT },
  progression: { icon: "progress", ...ACCENT },
  start_plan: { icon: "flag", ...ACCENT },
  presence: { icon: "attendance", ...GOOD },
  auto_absence: { icon: "attendance", ...WARN },
  session_confirmation: { icon: "check", ...GOOD },
  event_confirmation: { icon: "check", ...GOOD },
  event_result: { icon: "events", ...GOOD },
  event_departure: { icon: "events", ...ACCENT },
  question: { icon: "question", ...INFO },
  comment: { icon: "message", ...INFO },
  reminder: { icon: "bell", ...INFO },
  weekly_summary: { icon: "ranking", ...INFO },
  event_new: { icon: "events", ...INFO },
  event_entry: { icon: "events", ...INFO },
  event_changed: { icon: "events", ...WARN },
  event_soon: { icon: "events", ...WARN },
  event_deadline: { icon: "alert", ...WARN },
  announcement: { icon: "megaphone", ...WARN },
  achievement: { icon: "achievements", ...WARN },
  club_record: { icon: "records", ...WARN },
  alert: { icon: "alert", ...DANGER },
  event_cancelled: { icon: "close", ...DANGER },
  test: { icon: "notifications", ...NEUTRAL },
};

export function kindVisual(kind: string): KindVisual {
  return KIND_VISUALS[kind] ?? { icon: "notifications", ...NEUTRAL };
}

/**
 * Cel powiadomienia zależny od trybu: link, którego guard by odbił
 * (np. /today dla trenera, /plans dla zawodnika), zamieniamy na
 * skrzynkę zamiast martwego odnośnika.
 */
export function noteHref(note: Note, mode: Mode = "athlete"): string {
  const candidate = (() => {
    if (note.deep_link) return note.deep_link;
    if (note.kind === "plan" || note.kind === "plan_tomorrow" || note.kind === "reminder" || note.kind === "test") return "/today";
    if (note.kind === "auto_absence" || note.kind === "presence") return "/attendance";
    if (note.kind === "comment") return "/history";
    if (note.kind === "achievement") return "/achievements";
    if (note.kind === "plan_request") return "/plans";
    return "/notifications";
  })();
  return pathAllowed(mode, candidate) ? candidate : "/notifications";
}

/** Kafelek z ikoną typu powiadomienia; nieprzeczytane mają czerwoną kropkę. */
export function NoteKindIcon({ kind, unread = false }: { kind: string; unread?: boolean }) {
  const visual = kindVisual(kind);
  return (
    <span
      aria-hidden
      className={`relative grid h-11 w-11 shrink-0 place-items-center rounded-2xl border sm:h-12 sm:w-12 ${visual.tile} ${
        unread ? "" : "opacity-60 saturate-50"
      }`}
    >
      <Icon name={visual.icon} />
      {unread ? (
        <span className="absolute -top-1 -right-1 h-2.5 w-2.5 rounded-full bg-accent ring-2 ring-card" />
      ) : null}
    </span>
  );
}

export function NoteKindBadge({ kind }: { kind: string }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-1 text-[11px] font-bold tracking-wide uppercase ${kindVisual(kind).chip}`}
    >
      {KIND_LABELS[kind] ?? kind}
    </span>
  );
}

/** Badge roli odbiorcy: Trener = czerwień, Zawodnik = neutralny z kropką. */
export function AudienceBadge({ audience }: { audience: NoteAudience }) {
  const coach = audience === "coach";
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-bold tracking-wide uppercase ${
        coach
          ? "border-accent/50 bg-accent/10 text-accent-text"
          : "border-line bg-raised text-mute"
      }`}
    >
      <span aria-hidden className={`h-1.5 w-1.5 rounded-full ${coach ? "bg-accent" : "bg-info"}`} />
      {coach ? "Trener" : "Zawodnik"}
    </span>
  );
}

export function CardHeading({
  icon,
  title,
  hint,
}: {
  icon: string;
  title: string;
  hint: string;
}) {
  return (
    <div className="flex items-start gap-3">
      <span
        aria-hidden
        className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text shadow-[var(--shadow-accent)]"
      >
        <Icon name={icon} />
      </span>
      <div className="min-w-0">
        <h2 className="text-lg leading-tight font-bold tracking-[-0.01em]">{title}</h2>
        <p className="mt-1 text-sm leading-relaxed text-mute">{hint}</p>
      </div>
    </div>
  );
}

export function isoPlus(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().slice(0, 10);
}
