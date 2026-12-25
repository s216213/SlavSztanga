"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { StartPlanPanel } from "@/components/stage2";
import { EventWeighIns } from "@/components/performance/weigh-in";
import { api, readView } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { useSession } from "@/lib/session";
import type { Athlete, EventEntry, SportEvent } from "@/lib/types";
import { EVENT_KINDS, EVENT_STATUSES, ENTRY_STATUSES, parseDecimal, when, countdown, statusTone } from "./shared";
import { formFrom, EventEditor } from "./editor";

function EntryResultForm({
  eventId,
  entry,
  onSaved,
}: {
  eventId: string;
  entry: EventEntry;
  onSaved: () => void;
}) {
  const feedback = useFeedback();
  const [open, setOpen] = useState(false);
  const [status, setStatus] = useState(entry.status);
  const [category, setCategory] = useState(entry.weight_category ?? "");
  const [declaredSnatch, setDeclaredSnatch] = useState(entry.declared_snatch_kg?.toString().replace(".", ",") ?? "");
  const [declaredCj, setDeclaredCj] = useState(entry.declared_clean_and_jerk_kg?.toString().replace(".", ",") ?? "");
  const [bodyWeight, setBodyWeight] = useState(entry.body_weight_kg?.toString().replace(".", ",") ?? "");
  const [snatch, setSnatch] = useState(entry.snatch_kg?.toString().replace(".", ",") ?? "");
  const [cj, setCj] = useState(entry.clean_and_jerk_kg?.toString().replace(".", ",") ?? "");
  const [place, setPlace] = useState(entry.place?.toString() ?? "");
  const [busy, setBusy] = useState(false);

  async function save() {
    setBusy(true);
    try {
      await api(`/events/${eventId}/entries/${entry.athlete_id}`, {
        method: "PATCH",
        body: JSON.stringify({
          status,
          weight_category: category,
          declared_snatch_kg: declaredSnatch ? parseDecimal(declaredSnatch) : null,
          declared_clean_and_jerk_kg: declaredCj ? parseDecimal(declaredCj) : null,
          body_weight_kg: bodyWeight ? parseDecimal(bodyWeight) : null,
          snatch_kg: snatch ? parseDecimal(snatch) : null,
          clean_and_jerk_kg: cj ? parseDecimal(cj) : null,
          place: place ? Number(place) : null,
        }),
      });
      feedback.toast("Zapisano start zawodnika. Wynik trafił też do jego skrzynki.");
      setOpen(false);
      onSaved();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać startu.");
    } finally {
      setBusy(false);
    }
  }

  if (!open) {
    return (
      <Button tone="line" onClick={() => setOpen(true)}>
        Edytuj start / wynik
      </Button>
    );
  }
  return (
    <div className="mt-3 grid gap-3 rounded-2xl border border-line bg-raised p-3 sm:grid-cols-3">
      <Field label="Status startu">
        <select className={fieldClass} value={status} onChange={(e) => setStatus(e.target.value)}>
          {Object.entries(ENTRY_STATUSES).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </Field>
      <Field label="Kategoria startowa">
        <input className={fieldClass} value={category} onChange={(e) => setCategory(e.target.value)} placeholder="Np. 65" />
      </Field>
      <Field label="Miejsce">
        <input className={fieldClass} inputMode="numeric" value={place} onChange={(e) => setPlace(e.target.value)} />
      </Field>
      <Field label="Deklarowane rwanie (kg)">
        <input className={fieldClass} inputMode="decimal" value={declaredSnatch} onChange={(e) => setDeclaredSnatch(e.target.value)} />
      </Field>
      <Field label="Deklarowany podrzut (kg)">
        <input className={fieldClass} inputMode="decimal" value={declaredCj} onChange={(e) => setDeclaredCj(e.target.value)} />
      </Field>
      <Field label="Masa na ważeniu (kg)">
        <input className={fieldClass} inputMode="decimal" value={bodyWeight} onChange={(e) => setBodyWeight(e.target.value)} />
      </Field>
      <Field label="Rwanie — wynik (kg)">
        <input className={fieldClass} inputMode="decimal" value={snatch} onChange={(e) => setSnatch(e.target.value)} />
      </Field>
      <Field label="Podrzut — wynik (kg)">
        <input className={fieldClass} inputMode="decimal" value={cj} onChange={(e) => setCj(e.target.value)} />
      </Field>
      <div className="flex items-end gap-2">
        <Button disabled={busy} onClick={() => void save()}>
          {busy ? "Zapisywanie…" : "Zapisz"}
        </Button>
        <Button tone="ghost" onClick={() => setOpen(false)}>
          Anuluj
        </Button>
      </div>
    </div>
  );
}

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
  const manage = Boolean(event.can_manage);
  const enteredIds = new Set(entries.map((entry) => entry.athlete_id));
  const left = countdown(event.starts_at);
  const results = entries.filter((entry) => entry.total_kg != null);

  async function addSelected() {
    setBusy("add");
    try {
      await api(`/events/${id}/entries`, {
        method: "POST",
        body: JSON.stringify({ athlete_ids: [...selected], status: "registered" }),
      });
      feedback.toast(`Zgłoszono ${selected.size} zawodników. Dostali powiadomienie personalne.`);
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

  async function removeEntry(entry: EventEntry) {
    const ok = await feedback.confirm(`Usunąć zgłoszenie: ${entry.display_name}?`);
    if (!ok) return;
    try {
      await api(`/events/${id}/entries/${entry.athlete_id}`, { method: "DELETE" });
      feedback.toast("Usunięto zgłoszenie.");
      load();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć zgłoszenia.");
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
    const blob = new Blob([`\ufeff${header}\n${lines.join("\n")}`], { type: "text/csv;charset=utf-8" });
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
        hint={`${EVENT_KINDS[event.kind] ?? event.kind} · ${when(event.starts_at)}${left && event.status === "published" ? ` · ${left}` : ""}`}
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
                : "Tylko zgłoszeni"}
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
            <Button tone="line" disabled={entries.length === 0} onClick={exportCsv}>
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

      {manage ? (
        <Card>
          <h2 className="text-lg font-semibold">Zgłoś zawodników</h2>
          <p className="mt-1 text-sm text-mute">Wybrani dostaną powiadomienie personalne i będą mogli potwierdzić udział.</p>
          <div className="mt-3 grid gap-2 sm:grid-cols-2">
            {athletes.map((athlete) => {
              const entered = enteredIds.has(athlete.user_id);
              const checked = selected.has(athlete.user_id);
              return (
                <label
                  key={athlete.user_id}
                  className={`flex min-h-11 items-center gap-3 rounded-xl border px-3 py-2 ${checked ? "border-accent bg-raised" : "border-line"}`}
                >
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={entered}
                    onChange={(e) =>
                      setSelected((current) => {
                        const next = new Set(current);
                        if (e.target.checked) next.add(athlete.user_id);
                        else next.delete(athlete.user_id);
                        return next;
                      })
                    }
                  />
                  <span className="min-w-0">
                    <span className="block truncate font-medium">{athlete.display_name}</span>
                    <span className="block text-xs text-faint">
                      {athlete.weight_category ? `kat. ${athlete.weight_category}` : "bez kategorii"}
                      {athlete.group_name ? ` · ${athlete.group_name}` : ""}
                      {entered ? " · już zgłoszony" : ""}
                    </span>
                  </span>
                </label>
              );
            })}
          </div>
          <div className="mt-3">
            <Button disabled={selected.size === 0 || busy != null} onClick={() => void addSelected()}>
              {busy === "add" ? "Zgłaszanie…" : `Zgłoś wybranych (${selected.size})`}
            </Button>
          </div>
        </Card>
      ) : null}

      {event.kind === "competition" ? <EventWeighIns eventId={id} entries={entries} /> : null}
      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-semibold">
          {results.length > 0 ? "Starty i wyniki" : "Zgłoszeni zawodnicy"}
        </h2>
        {entries.length === 0 ? (
          <Empty
            title="Brak zgłoszeń"
            text={manage ? "Zgłoś zawodników powyżej — dostaną powiadomienie i potwierdzą udział." : "Nikt jeszcze nie został zgłoszony na to wydarzenie."}
          />
        ) : (
          entries.map((entry) => (
            <Card key={entry.athlete_id}>
              <div className="flex flex-wrap items-center gap-2">
                {entry.place ? <span className="text-lg font-black text-accent-text">#{entry.place}</span> : null}
                <p className="font-semibold">{entry.display_name}</p>
                <Badge tone={statusTone(entry.status)}>{ENTRY_STATUSES[entry.status] ?? entry.status}</Badge>
                {entry.weight_category || entry.weight_category_profile ? (
                  <Badge>kat. {entry.weight_category ?? entry.weight_category_profile}</Badge>
                ) : null}
              </div>
              <p className="mt-2 text-sm text-mute">
                {entry.declared_snatch_kg || entry.declared_clean_and_jerk_kg
                  ? `Deklaracje: rwanie ${entry.declared_snatch_kg ? `${formatKg(entry.declared_snatch_kg)} kg` : "—"}, podrzut ${entry.declared_clean_and_jerk_kg ? `${formatKg(entry.declared_clean_and_jerk_kg)} kg` : "—"}. `
                  : ""}
                {entry.body_weight_kg ? `Masa na ważeniu: ${formatKg(entry.body_weight_kg)} kg. ` : ""}
                {entry.total_kg != null
                  ? `Wynik: rwanie ${formatKg(entry.snatch_kg ?? 0)} kg + podrzut ${formatKg(entry.clean_and_jerk_kg ?? 0)} kg = dwubój ${formatKg(entry.total_kg)} kg${entry.sinclair ? ` · Sinclair ${entry.sinclair.toFixed(2)}` : ""}.`
                  : "Wynik jeszcze nie wpisany."}
              </p>
              {manage ? (
                <div className="mt-3 flex flex-wrap gap-2">
                  <EntryResultForm eventId={id} entry={entry} onSaved={load} />
                  <Button tone="ghost" onClick={() => void removeEntry(entry)}>
                    Usuń zgłoszenie
                  </Button>
                </div>
              ) : null}
              {event.kind === "competition" && (manage || entry.athlete_id === user?.id) ? (
                <StartPlanPanel eventId={id} athleteId={entry.athlete_id} canManage={manage} />
              ) : null}
            </Card>
          ))
        )}
      </section>
    </div>
  );
}
