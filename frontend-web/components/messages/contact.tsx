"use client";

import { useEffect, useState } from "react";
import { Button, Card, Field, Icon, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { api, readView } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Athlete, Group } from "@/lib/types";
import { pushNote, CardHeading, isoPlus } from "./kinds";
import type { MessageResult } from "./kinds";

/** Karta kontaktu zawodnika z trenerem (jak w aplikacji zawodnika). */
export function CoachContactCard() {
  const feedback = useFeedback();
  const [message, setMessage] = useState("");
  const [day, setDay] = useState<"today" | "tomorrow">("today");
  const [busy, setBusy] = useState<string | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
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
      setModalOpen(false);
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się wysłać zgłoszenia.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card className="rounded-[24px] p-4 sm:p-6">
      <div className="flex flex-wrap items-center gap-4">
        <div className="min-w-0 flex-1">
          <CardHeading
            icon="message"
            title="Kontakt z trenerem"
            hint="Prośba o plan, pytanie albo zgłoszenie obecności — trafi do skrzynki trenera i jako push w aplikacji trenera."
          />
        </div>
        <Button onClick={() => setModalOpen(true)}>
          <Icon name="message" />
          Napisz do trenera
        </Button>
      </div>
      <Modal
        open={modalOpen}
        onClose={() => { if (!busy) setModalOpen(false); }}
        icon="message"
        title="Kontakt z trenerem"
        hint="Zgłoszenie trafi do skrzynki trenera i jako powiadomienie push w aplikacji trenera."
      >
      {readOnly ? (
        <p className="mt-4 rounded-2xl border border-line bg-raised px-3.5 py-2.5 text-sm text-mute">
          Podgląd jako zawodnik jest tylko do odczytu — wysyłanie zgłoszeń jest wyłączone.
        </p>
      ) : null}
      <div className="mt-5 grid gap-4">
        <Field label="Wiadomość (opcjonalnie)">
          <textarea
            className={`${fieldClass} min-h-20 rounded-2xl px-3.5 py-3 leading-relaxed`}
            value={message}
            maxLength={500}
            onChange={(event) => setMessage(event.target.value)}
            placeholder="Np. Czy mogę przesunąć trening na piątek?"
            disabled={readOnly}
          />
        </Field>
        <div
          className="grid grid-cols-2 gap-1 rounded-2xl border border-line bg-ink p-1 sm:max-w-xs"
          role="group"
          aria-label="Dzień obecności"
        >
          {(
            [
              ["today", "Dziś"],
              ["tomorrow", "Jutro"],
            ] as const
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              aria-pressed={day === key}
              disabled={readOnly}
              onClick={() => setDay(key)}
              className={`min-h-11 rounded-xl text-sm font-bold transition-all duration-200 disabled:opacity-50 ${
                day === key
                  ? "bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]"
                  : "text-mute hover:bg-raised hover:text-paper"
              }`}
            >
              {label}
            </button>
          ))}
        </div>
        <div className="grid gap-2.5 sm:grid-cols-2">
          <Button disabled={readOnly || busy != null} onClick={() => void send("plan-request", { note: message || null }, "Prośba o plan")}>
            <Icon name="plans" />
            {busy === "plan-request" ? "Wysyłanie…" : "Poproś o plan"}
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null || !message.trim()}
            onClick={() => void send("question", { body: message }, "Pytanie")}
          >
            <Icon name="question" />
            {busy === "question" ? "Wysyłanie…" : "Zadaj pytanie"}
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null}
            onClick={() =>
              void send("presence", { present: true, date: isoPlus(day === "today" ? 0 : 1), note: message || null }, "Potwierdzenie obecności")
            }
          >
            <Icon name="check" />
            Będę na treningu
          </Button>
          <Button
            tone="line"
            disabled={readOnly || busy != null}
            onClick={() =>
              void send("presence", { present: false, date: isoPlus(day === "today" ? 0 : 1), note: message || null }, "Informacja o nieobecności")
            }
          >
            <Icon name="close" />
            Nie będzie mnie
          </Button>
        </div>
        <p className="text-xs text-faint">
          Limity dzienne: prośba o plan 1, obecność 3, pytania 5.
        </p>
      </div>
      </Modal>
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
  const [openPanel, setOpenPanel] = useState<"reminder" | "announcement" | null>(null);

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
      setOpenPanel(null);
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
      setOpenPanel(null);
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się wysłać ogłoszenia.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card className="rounded-[24px] p-4 sm:p-6">
        <CardHeading
          icon="bell"
          title="Przypomnienie do zawodnika lub grupy"
          hint="Trafi tylko do wybranych osób — skrzynka i push w aplikacji zawodnika."
        />
        <Button className="mt-5" onClick={() => setOpenPanel("reminder")}>
          <Icon name="send" />
          Wyślij przypomnienie
        </Button>
      </Card>
      <Card className="rounded-[24px] p-4 sm:p-6">
        <CardHeading
          icon="megaphone"
          title="Ogłoszenie do wszystkich zawodników"
          hint={`Odbiorcy: ${announcementRecipients} zawodników. Każdy dostaje własną kopię w skrzynce.`}
        />
        <Button className="mt-5" onClick={() => setOpenPanel("announcement")}>
          <Icon name="megaphone" />
          Wyślij ogłoszenie
        </Button>
      </Card>
      <Modal
        open={openPanel === "reminder"}
        onClose={() => { if (!busy) setOpenPanel(null); }}
        icon="bell"
        title="Przypomnienie do zawodnika lub grupy"
        hint="Trafi tylko do wybranych osób — skrzynka i push w aplikacji zawodnika."
      >
        <div className="grid gap-4">
          <Field label="Odbiorca">
            <select className={`${fieldClass} rounded-2xl px-3.5`} value={target} onChange={(event) => setTarget(event.target.value)}>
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
              className={`${fieldClass} min-h-20 rounded-2xl px-3.5 py-3 leading-relaxed`}
              value={reminderText}
              maxLength={500}
              onChange={(event) => setReminderText(event.target.value)}
              placeholder="Np. Pamiętaj o pasie na dzisiejszy trening."
            />
          </Field>
          <Button disabled={!target || !reminderText.trim() || busy != null} onClick={() => void sendReminder()}>
            <Icon name="send" />
            {busy === "reminder" ? "Wysyłanie…" : "Wyślij przypomnienie"}
          </Button>
          {!target ? <p className="text-xs text-faint">Najpierw wybierz odbiorcę, potem wpisz treść.</p> : null}
        </div>
      </Modal>
      <Modal
        open={openPanel === "announcement"}
        onClose={() => { if (!busy) setOpenPanel(null); }}
        icon="megaphone"
        title="Ogłoszenie do wszystkich zawodników"
        hint={`Odbiorcy: ${announcementRecipients} zawodników. Każdy dostaje własną kopię w skrzynce.`}
      >
        <div className="grid gap-4">
          <Field label="Treść ogłoszenia">
            <textarea
              className={`${fieldClass} min-h-20 rounded-2xl px-3.5 py-3 leading-relaxed`}
              value={announcementText}
              maxLength={500}
              onChange={(event) => setAnnouncementText(event.target.value)}
              placeholder="Np. W piątek trening godzinę wcześniej."
            />
          </Field>
          <Button disabled={!announcementText.trim() || announcementRecipients === 0 || busy != null} onClick={() => void sendAnnouncement()}>
            <Icon name="megaphone" />
            {busy === "announcement" ? "Wysyłanie…" : `Wyślij ogłoszenie (${announcementRecipients})`}
          </Button>
        </div>
      </Modal>
    </div>
  );
}
