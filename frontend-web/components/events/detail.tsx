"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { Badge, Banner, Button, Card, Empty, PageTitle, Pending } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { EventWeighIns } from "@/components/performance/weigh-in";
import { api, readView } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Athlete, ExternalParticipant, SportEvent } from "@/lib/types";
import { EVENT_KINDS, EVENT_STATUSES, ENTRY_STATUSES, when, eventWhen, eventCountdown, statusTone } from "./shared";
import { DepartureCard } from "./departure";
import { formFrom, EventEditor } from "./editor";
import { ExternalParticipantRow, ExternalParticipantModal } from "./external";
import { EntryDetailModal, EntryRow } from "./entry";

export function EventDetailScreen({ id }: { id: string }) {
  const { mode, user } = useSession();
  const router = useRouter();
  const feedback = useFeedback();
  const [event, setEvent] = useState<SportEvent | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState<string | null>(null);
  /** null = modal zamknięty, "new" = dodawanie, obiekt = edycja osoby bez konta. */
  const [externalEditing, setExternalEditing] = useState<ExternalParticipant | "new" | null>(null);
  /** Id zawodnika, którego szczegóły startu pokazuje okienko; null = zamknięte. */
  const [openEntryId, setOpenEntryId] = useState<string | null>(null);
  const readOnly = readView() != null;
  const staff = mode !== "athlete";

  const load = useCallback(() => {
    api<SportEvent>(`/events/${id}`)
      .then(setEvent)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : "Nie znaleziono wydarzenia."));
  }, [id]);
  useEffect(load, [load]);
  useEffect(() => {
    if (staff) api<Athlete[]>("/athletes").then(setAthletes).catch(() => setAthletes([]));
  }, [staff]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!event) return <Pending />;
  const entries = event.entries ?? [];
  const externals = event.external_participants ?? [];
  const audience = event.audience ?? [];
  const manage = Boolean(event.can_manage);
  const enteredIds = new Set(entries.map((entry) => entry.athlete_id));
  // Już zgłoszonych nie da się zaznaczyć ani wysłać ponownie (też gdy
  // zaznaczenie zostało sprzed odświeżenia listy jadących).
  const selectedIds = [...selected].filter((athleteId) => !enteredIds.has(athleteId));
  const left = eventCountdown(event);
  const results = entries.filter((entry) => entry.total_kg != null);
  // Świeże dane z listy: po odświeżeniu okienko pokazuje aktualny stan,
  // a po cofnięciu zgłoszenia samo się zamyka.
  const openEntry = entries.find((entry) => entry.athlete_id === openEntryId) ?? null;

  async function addSelected() {
    setBusy("add");
    try {
      await api(`/events/${id}/entries`, {
        method: "POST",
        body: JSON.stringify({ athlete_ids: selectedIds, status: "registered" }),
      });
      feedback.toast(`Zgłoszono ${selectedIds.length} zawodników. Dostali powiadomienie personalne.`);
      setSelected(new Set());
      load();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zgłosić zawodników.");
    } finally {
      setBusy(null);
    }
  }

  async function confirm(present: boolean) {
    setBusy(present ? "yes" : "no");
    try {
      await api(`/events/${id}/confirm`, {
        method: "POST",
        body: JSON.stringify({ present }),
      });
      feedback.toast(present ? "Udział potwierdzony. Trener dostał powiadomienie." : "Oznaczono brak udziału. Trener dostał powiadomienie.");
      load();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać potwierdzenia.");
    } finally {
      setBusy(null);
    }
  }

  async function archive() {
    const ok = await feedback.confirm(
      "Odwołać i zarchiwizować wydarzenie? Odbiorcy dostaną powiadomienie o odwołaniu.",
    );
    if (!ok) return;
    try {
      await api(`/events/${id}`, { method: "DELETE" });
      feedback.toast("Wydarzenie odwołane i zarchiwizowane.");
      router.push("/events");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się odwołać wydarzenia.");
    }
  }

  function exportCsv() {
    const header = "Zawodnik;Kategoria;Status;Deklarowane rwanie;Deklarowany podrzut;Masa;Rwanie;Podrzut;Dwubój;Sinclair;Miejsce";
    const lines = entries.map((entry) =>
      [
        entry.display_name,
        entry.weight_category ?? entry.weight_category_profile ?? "",
        ENTRY_STATUSES[entry.status] ?? entry.status,
        entry.declared_snatch_kg ?? "",
        entry.declared_clean_and_jerk_kg ?? "",
        entry.body_weight_kg ?? "",
        entry.snatch_kg ?? "",
        entry.clean_and_jerk_kg ?? "",
        entry.total_kg ?? "",
        entry.sinclair ?? "",
        entry.place ?? "",
      ].join(";"),
    );
    const externalLines = externals.map((participant) =>
      [
        participant.display_name,
        participant.weight_category ?? "",
        participant.group_label ? `bez konta · ${participant.group_label}` : "bez konta",
        "", "", "", "", "", "", "", "",
      ].join(";"),
    );
    const blob = new Blob(
      [`\ufeff${header}\n${[...lines, ...externalLines].join("\n")}`],
      { type: "text/csv;charset=utf-8" },
    );
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `lista-startowa-${event?.name.replaceAll(" ", "-") ?? "zawody"}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="flex flex-col gap-5">
      <PageTitle
        title={event.name}
        hint={`${EVENT_KINDS[event.kind] ?? event.kind} · ${eventWhen(event)}${left && event.status === "published" ? ` · ${left}` : ""}`}
        action={
          <Link href="/events" className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold">
            ← Kalendarz
          </Link>
        }
      />
      <Card>
        <div className="flex flex-wrap gap-2">
          <Badge tone={statusTone(event.status)}>{EVENT_STATUSES[event.status] ?? event.status}</Badge>
          <Badge tone="info">
            {event.visibility === "all"
              ? "Wszyscy zawodnicy trenera"
              : event.visibility === "group"
                ? `Grupa: ${event.group_name ?? ""}`
                : "Tylko wybrani zawodnicy"}
          </Badge>
          {event.my_entry_status ? (
            <Badge tone={statusTone(event.my_entry_status)}>
              Mój start: {ENTRY_STATUSES[event.my_entry_status] ?? event.my_entry_status}
            </Badge>
          ) : null}
        </div>
        <dl className="mt-4 grid gap-2 text-sm sm:grid-cols-2">
          <div><dt className="text-faint">Miejsce</dt><dd className="font-medium">{event.location || "Do ustalenia"}</dd></div>
          <div><dt className="text-faint">Organizator</dt><dd className="font-medium">{event.organizer || "—"}</dd></div>
          <div><dt className="text-faint">Termin zgłoszeń</dt><dd className="font-medium">{event.registration_deadline ? when(event.registration_deadline) : "—"}</dd></div>
          <div><dt className="text-faint">Kategorie</dt><dd className="font-medium">{event.categories || "—"}</dd></div>
          <div><dt className="text-faint">Trener</dt><dd className="font-medium">{event.coach_name}</dd></div>
          <div><dt className="text-faint">Zgłoszeni / potwierdzeni</dt><dd className="font-medium">{event.entries_count} / {event.confirmed_count}</dd></div>
        </dl>
        {event.visibility === "selected" && event.audience ? (
          <div className="mt-3 rounded-2xl border border-line bg-raised p-3">
            <p className="text-sm font-semibold">
              Wybrani odbiorcy ({audience.length})
              <span className="font-normal text-mute"> — widzą wydarzenie przed zgłoszeniem</span>
            </p>
            {audience.length === 0 ? (
              <p className="mt-1 text-sm text-mute">Nikt nie został wybrany — edytuj wydarzenie i zaznacz zawodników.</p>
            ) : (
              <div className="mt-2 flex flex-wrap gap-1.5">
                {audience.map((member) => (
                  <Badge key={member.athlete_id}>{member.display_name}</Badge>
                ))}
              </div>
            )}
          </div>
        ) : null}
        {event.description ? <p className="mt-3 whitespace-pre-wrap text-mute">{event.description}</p> : null}
        {event.url ? (
          <a href={event.url} target="_blank" rel="noreferrer" className="mt-3 inline-flex min-h-11 items-center text-sm font-semibold text-accent-text">
            Strona wydarzenia ↗
          </a>
        ) : null}

        {!manage && event.status === "published" ? (
          <div className="mt-4 flex flex-wrap gap-2">
            <Button disabled={readOnly || busy != null} onClick={() => void confirm(true)}>
              {busy === "yes" ? "Zapisywanie…" : "Będę — potwierdzam udział"}
            </Button>
            <Button tone="line" disabled={readOnly || busy != null} onClick={() => void confirm(false)}>
              Nie będzie mnie
            </Button>
            {readOnly ? <p className="text-xs text-faint">Podgląd jako zawodnik jest tylko do odczytu.</p> : null}
          </div>
        ) : null}

        {manage ? (
          <div className="mt-4 flex flex-wrap gap-2">
            <Button tone="line" onClick={() => setEditing((value) => !value)}>
              {editing ? "Ukryj edycję" : "Edytuj wydarzenie"}
            </Button>
            <Button tone="line" disabled={entries.length === 0 && externals.length === 0} onClick={exportCsv}>
              Eksport listy startowej (CSV)
            </Button>
            <Button tone="danger" onClick={() => void archive()}>
              Odwołaj i archiwizuj
            </Button>
          </div>
        ) : null}
        {manage && editing ? (
          <div className="mt-4">
            <EventEditor
              initial={formFrom(event)}
              eventId={event.id}
              onSaved={() => {
                setEditing(false);
                load();
              }}
            />
          </div>
        ) : null}
      </Card>

      <DepartureCard key={event.departure_at ?? "brak"} event={event} manage={manage} onSaved={load} />

      {manage ? (
        <Card>
          <h2 className="text-lg font-semibold">Zgłoś zawodników</h2>
          <p className="mt-1 text-sm text-mute">Wybrani dostaną powiadomienie personalne i będą mogli potwierdzić udział.</p>
          <div className="mt-3 grid gap-2 sm:grid-cols-2">
            {athletes.map((athlete) => {
              const entered = enteredIds.has(athlete.user_id);
              const checked = !entered && selected.has(athlete.user_id);
              return (
                <label
                  key={athlete.user_id}
                  className={`flex min-h-11 items-center gap-3 rounded-xl border px-3 py-2 ${checked ? "border-accent bg-raised" : "border-line"} ${entered ? "cursor-not-allowed opacity-60" : ""}`}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={entered}
                    onChange={(e) => {
                      if (entered) return;
                      setSelected((current) => {
                        const next = new Set(current);
                        if (e.target.checked) next.add(athlete.user_id);
                        else next.delete(athlete.user_id);
                        return next;
                      });
                    }}
                  />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-medium">{athlete.display_name}</span>
                    <span className="block text-xs text-faint">
                      {athlete.weight_category ? `kat. ${athlete.weight_category}` : "bez kategorii"}
                      {athlete.group_name ? ` · ${athlete.group_name}` : ""}
                    </span>
                  </span>
                  {entered ? <Badge tone="good">zgłoszony</Badge> : null}
                </label>
              );
            })}
          </div>
          <div className="mt-3">
            <Button disabled={selectedIds.length === 0 || busy != null} onClick={() => void addSelected()}>
              {busy === "add" ? "Zgłaszanie…" : `Zgłoś wybranych (${selectedIds.length})`}
            </Button>
          </div>
        </Card>
      ) : null}

      {event.kind === "competition" ? <EventWeighIns eventId={id} entries={entries} /> : null}
      <section className="flex flex-col gap-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-lg font-semibold">
            Kto jedzie
            {results.length > 0 ? <span className="font-normal text-mute"> · starty i wyniki</span> : null}
          </h2>
          {manage ? (
            <Button tone="line" onClick={() => setExternalEditing("new")}>
              + Osoba bez konta
            </Button>
          ) : null}
        </div>
        {entries.length === 0 && externals.length === 0 ? (
          <Empty
            title="Nikt jeszcze nie jedzie"
            icon="events"
            text={manage ? "Zgłoś zawodników powyżej albo dodaj osobę bez konta." : "Nikt jeszcze nie został zgłoszony na to wydarzenie."}
            action={manage ? "Dodaj osobę bez konta" : "Wróć do zawodów"}
            onAction={manage ? () => setExternalEditing("new") : undefined}
            href={manage ? undefined : "/events"}
          />
        ) : (
          <section className="app-card overflow-hidden rounded-2xl border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] shadow-[0_16px_40px_-28px_rgba(0,0,0,0.7)]">
            <div className="divide-y divide-line">
              {entries.map((entry) => (
                <EntryRow key={entry.athlete_id} entry={entry} onOpen={() => setOpenEntryId(entry.athlete_id)} />
              ))}
              {externals.map((participant) => (
                <ExternalParticipantRow
                  key={participant.id}
                  eventId={id}
                  participant={participant}
                  manage={manage}
                  onEdit={setExternalEditing}
                  onChanged={load}
                />
              ))}
            </div>
          </section>
        )}
      </section>

      {openEntry ? (
        <EntryDetailModal
          key={openEntry.athlete_id}
          event={event}
          entry={openEntry}
          manage={manage}
          own={openEntry.athlete_id === user?.id}
          readOnly={readOnly}
          onClose={() => setOpenEntryId(null)}
          onChanged={load}
        />
      ) : null}

      {manage && externalEditing ? (
        <ExternalParticipantModal
          key={externalEditing === "new" ? "new" : externalEditing.id}
          eventId={id}
          participant={externalEditing === "new" ? null : externalEditing}
          onClose={() => setExternalEditing(null)}
          onSaved={load}
        />
      ) : null}
    </div>
  );
}
