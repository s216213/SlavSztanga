"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Button, Card, Field, Icon, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api, readView } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Athlete, Group, Note } from "@/lib/types";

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
  wellbeing: "Samopoczucie",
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
  readiness_alert: "Alert gotowości",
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
};

export function noteHref(note: Note): string {
  if (note.deep_link) return note.deep_link;
  if (note.kind === "plan" || note.kind === "plan_tomorrow" || note.kind === "reminder" || note.kind === "test") return "/today";
  if (note.kind === "comment") return "/history";
  if (note.kind === "achievement") return "/achievements";
  if (note.kind === "plan_request") return "/plans";
  return "/notifications";
}

function isoPlus(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().slice(0, 10);
}

/** Karta kontaktu zawodnika z trenerem (jak w aplikacji zawodnika). */
export function CoachContactCard() {
  const feedback = useFeedback();
  const [message, setMessage] = useState("");
  const [day, setDay] = useState<"today" | "tomorrow">("today");
  const [busy, setBusy] = useState<string | null>(null);
  const readOnly = readView() != null;

  async function send(kind: string, payload: Record<string, unknown>, label: string) {
    setBusy(kind);
    try {
      const result = await api<MessageResult>(`/messages/${kind}`, {
        method: "POST",
        body: JSON.stringify(payload),
      });
      const selfNote = result.self_coach ? " Jesteś własnym trenerem — zgłoszenie trafiło do Twojej skrzynki trenera." : "";
      feedback.toast(`${label} wysłane. ${pushNote(result)}${selfNote}`);
      setMessage("");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się wysłać zgłoszenia.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card>
      <div className="flex items-center gap-2">
        <span className="text-accent-text"><Icon name="notifications" /></span>
        <h2 className="text-lg font-semibold">Kontakt z trenerem</h2>
      </div>
      <p className="mt-1 text-sm text-mute">
        Zgłoszenie trafi do skrzynki trenera i jako powiadomienie push w aplikacji trenera.
      </p>
      {readOnly ? (
        <p className="mt-3 rounded-xl border border-line bg-raised px-3 py-2 text-sm text-mute">
          Podgląd jako zawodnik jest tylko do odczytu — wysyłanie zgłoszeń jest wyłączone.
        </p>
      ) : null}
      <div className="mt-4 grid gap-3">
        <Field label="Wiadomość (opcjonalnie)">
          <textarea
            className={`${fieldClass} min-h-20`}
            value={message}
            maxLength={500}
            onChange={(event) => setMessage(event.target.value)}
            placeholder="Np. Boli mnie bark przy rwaniu…"
            disabled={readOnly}
          />
        </Field>
        <div className="flex flex-wrap gap-2" role="group" aria-label="Dzień obecności">
          <Button tone={day === "today" ? "accent" : "line"} disabled={readOnly} onClick={() => setDay("today")}>
            Dziś
          </Button>
          <Button tone={day === "tomorrow" ? "accent" : "line"} disabled={readOnly} onClick={() => setDay("tomorrow")}>
            Jutro
          </Button>
        </div>
        <div className="grid gap-2 sm:grid-cols-2">
          <Button disabled={readOnly || busy != null} onClick={() => void send("plan-request", { note: message || null }, "Prośba o plan")}>
            {busy === "plan-request" ? "Wysyłanie…" : "Poproś o plan"}
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null}
            onClick={() =>
              void send("presence", { present: true, date: isoPlus(day === "today" ? 0 : 1), note: message || null }, "Potwierdzenie obecności")
            }
          >
            Będę na treningu
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null}
            onClick={() =>
              void send("presence", { present: false, date: isoPlus(day === "today" ? 0 : 1), note: message || null }, "Informacja o nieobecności")
            }
          >
            Nie będzie mnie
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null}
            onClick={() => void send("wellbeing", { note: message || "Zgłaszam ból lub zmęczenie." }, "Zgłoszenie samopoczucia")}
          >
            Ból / zmęczenie
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null || !message.trim()}
            onClick={() => void send("question", { body: message }, "Pytanie")}
          >
            Zadaj pytanie
          </Button>
        </div>
        <p className="text-xs text-faint">
          Limity dzienne: prośba o plan 1, obecność 3, samopoczucie 3, pytania 5.
        </p>
      </div>
    </Card>
  );
}

/** Panel wysyłki trenera: przypomnienie do zawodnika/grupy + ogłoszenie. */
export function CoachSendPanel() {
  const feedback = useFeedback();
  const { mode } = useSession();
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [target, setTarget] = useState<string>("");
  const [reminderText, setReminderText] = useState("");
  const [announcementText, setAnnouncementText] = useState("");
  const [busy, setBusy] = useState<string | null>(null);

  useEffect(() => {
    api<Athlete[]>("/athletes").then(setAthletes).catch(() => setAthletes([]));
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);

  if (mode === "athlete") return null;

  const announcementRecipients = athletes.length;

  async function sendReminder() {
    if (!target || !reminderText.trim()) return;
    setBusy("reminder");
    try {
      const payload = target.startsWith("group:")
        ? { group_id: target.slice(6), body: reminderText }
        : { athlete_id: target, body: reminderText };
      const result = await api<MessageResult>("/messages/reminder", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      const skipped = result.skipped ? ` Pominięto ${result.skipped} (ta sama treść w ostatnich 2 godzinach).` : "";
      feedback.toast(`Przypomnienie wysłane do ${result.recipients} zawodników. ${pushNote(result)}${skipped}`);
      setReminderText("");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się wysłać przypomnienia.");
    } finally {
      setBusy(null);
    }
  }

  async function sendAnnouncement() {
    if (!announcementText.trim()) return;
    const ok = await feedback.confirm(
      `Wysłać ogłoszenie do ${announcementRecipients} zawodników? Każdy dostanie je w skrzynce i jako push w aplikacji zawodnika.`,
    );
    if (!ok) return;
    setBusy("announcement");
    try {
      const result = await api<MessageResult>("/messages/announcement", {
        method: "POST",
        body: JSON.stringify({ title: "Ogłoszenie trenera", body: announcementText }),
      });
      feedback.toast(`Ogłoszenie wysłane do ${result.recipients} zawodników. ${pushNote(result)}`);
      setAnnouncementText("");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się wysłać ogłoszenia.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card>
        <h2 className="text-lg font-semibold">Przypomnienie do zawodnika lub grupy</h2>
        <p className="mt-1 text-sm text-mute">Trafi tylko do wybranych osób — skrzynka i push w aplikacji zawodnika.</p>
        <div className="mt-4 grid gap-3">
          <Field label="Odbiorca">
            <select className={fieldClass} value={target} onChange={(event) => setTarget(event.target.value)}>
              <option value="">Wybierz zawodnika albo grupę…</option>
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                  {athlete.group_name ? ` · ${athlete.group_name}` : ""}
                </option>
              ))}
              {groups.map((group) => (
                <option key={group.id} value={`group:${group.id}`}>
                  Grupa: {group.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Treść przypomnienia">
            <textarea
              className={`${fieldClass} min-h-20`}
              value={reminderText}
              maxLength={500}
              onChange={(event) => setReminderText(event.target.value)}
              placeholder="Np. Pamiętaj o pasie na dzisiejszy trening."
            />
          </Field>
          <Button disabled={!target || !reminderText.trim() || busy != null} onClick={() => void sendReminder()}>
            {busy === "reminder" ? "Wysyłanie…" : "Wyślij przypomnienie"}
          </Button>
          {!target ? <p className="text-xs text-faint">Najpierw wybierz odbiorcę, potem wpisz treść.</p> : null}
        </div>
      </Card>
      <Card>
        <h2 className="text-lg font-semibold">Ogłoszenie do wszystkich zawodników</h2>
        <p className="mt-1 text-sm text-mute">
          Odbiorcy: <strong className="text-paper">{announcementRecipients}</strong> zawodników. Każdy dostaje własną kopię w skrzynce.
        </p>
        <div className="mt-4 grid gap-3">
          <Field label="Treść ogłoszenia">
            <textarea
              className={`${fieldClass} min-h-20`}
              value={announcementText}
              maxLength={500}
              onChange={(event) => setAnnouncementText(event.target.value)}
              placeholder="Np. W piątek trening godzinę wcześniej."
            />
          </Field>
          <Button disabled={!announcementText.trim() || announcementRecipients === 0 || busy != null} onClick={() => void sendAnnouncement()}>
            {busy === "announcement" ? "Wysyłanie…" : `Wyślij ogłoszenie (${announcementRecipients})`}
          </Button>
        </div>
      </Card>
    </div>
  );
}

/** Historia wysyłek trenera (bez treści — tylko metadane z audytu). */
export function SentHistory() {
  const { mode } = useSession();
  const [rows, setRows] = useState<SentRow[] | null>(null);
  useEffect(() => {
    if (mode === "athlete") return;
    api<{ sent: SentRow[] }>("/messages/sent").then((data) => setRows(data.sent)).catch(() => setRows([]));
  }, [mode]);
  if (mode === "athlete") return null;
  const labels: Record<string, string> = {
    reminder: "Przypomnienie",
    announcement: "Ogłoszenie",
    plan_request: "Prośba o plan (własna)",
    presence: "Zgłoszenie obecności (własne)",
    wellbeing: "Zgłoszenie samopoczucia (własne)",
    question: "Pytanie (własne)",
  };
  return (
    <Card>
      <h2 className="text-lg font-semibold">Historia wysyłek</h2>
      {rows == null ? (
        <p className="mt-2 text-sm text-mute">Ładowanie…</p>
      ) : rows.length === 0 ? (
        <p className="mt-2 text-sm text-mute">Brak wysyłek. Wyślij przypomnienie albo ogłoszenie powyżej.</p>
      ) : (
        <ul className="mt-3 grid gap-2">
          {rows.slice(0, 20).map((row) => (
            <li key={row.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line bg-raised px-3 py-2">
              <span className="font-medium">{labels[row.details.kind ?? ""] ?? row.details.kind ?? "Wiadomość"}{row.details.recipients != null ? ` · odbiorców: ${row.details.recipients}` : ""}</span>
              <span className="text-xs text-faint">
                {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}
              </span>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

/** Akcje przy zgłoszeniu zawodnika w skrzynce trenera. */
export function NoteActions({ note }: { note: Note }) {
  const athleteId = note.entity_type === "athlete" ? note.entity_id : null;
  if (note.kind === "plan_request") {
    return (
      <div className="mt-3 flex flex-wrap gap-2">
        <Link
          href="/plans"
          className="inline-flex min-h-11 items-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent"
        >
          Przypisz plan
        </Link>
        {athleteId ? (
          <Link
            href={`/athletes/${athleteId}`}
            className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold"
          >
            Karta zawodnika
          </Link>
        ) : null}
      </div>
    );
  }
  if (["presence", "wellbeing", "question"].includes(note.kind) && athleteId) {
    return (
      <div className="mt-3 flex flex-wrap gap-2">
        <Link
          href={`/athletes/${athleteId}`}
          className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold"
        >
          Karta zawodnika
        </Link>
        <Link href="/notifications" className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold">
          Odpowiedz przypomnieniem
        </Link>
      </div>
    );
  }
  return null;
}

export function NoteKindBadge({ kind }: { kind: string }) {
  const tone =
    kind === "plan_request"
      ? "bg-accent text-on-accent"
      : kind === "wellbeing"
        ? "bg-red-500/20 text-red-300"
        : "bg-raised text-mute";
  return (
    <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${tone}`}>
      {KIND_LABELS[kind] ?? kind}
    </span>
  );
}

