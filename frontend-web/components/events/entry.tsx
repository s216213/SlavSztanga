"use client";

/**
 * Zgłoszony zawodnik na liście „Kto jedzie": minimalistyczny wiersz,
 * a szczegóły startu (deklaracje, wynik, edycja, cofanie zgłoszenia
 * i plan startu) w wyskakującym okienku po kliknięciu wiersza.
 */

import { useState } from "react";
import { Badge, Button, Field, fieldClass } from "@/components/ui";
import { Modal } from "@/components/modal";
import { useFeedback } from "@/components/feedback";
import { StartPlanPanel } from "@/components/stage2";
import { api } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { categoriesFor } from "@/lib/numbers";
import type { EventEntry, SportEvent } from "@/lib/types";
import { ENTRY_STATUSES, parseDecimal, statusTone } from "./shared";
import { EntryWithdrawalActions } from "./withdrawal";

function EntryResultForm({
  eventId,
  eventYear,
  entry,
  onSaved,
}: {
  eventId: string;
  eventYear: number;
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
      <Field label="Kategoria startowa" hint="PZPC 2026">
        <select className={fieldClass} value={category} onChange={(e) => setCategory(e.target.value)}>
          <option value="">—</option>
          {category && !categoriesFor(entry.sex ?? "male", entry.birth_date, eventYear).includes(category) ? (
            <option value={category}>{category} kg (stara kategoria)</option>
          ) : null}
          {categoriesFor(entry.sex ?? "male", entry.birth_date, eventYear).map((item) => (
            <option key={item} value={item}>{item} kg</option>
          ))}
        </select>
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

function entrySummary(entry: EventEntry): string {
  if (entry.total_kg != null) return `dwubój ${formatKg(entry.total_kg)} kg`;
  if (entry.declared_snatch_kg || entry.declared_clean_and_jerk_kg) {
    return `deklaracje ${entry.declared_snatch_kg ? formatKg(entry.declared_snatch_kg) : "—"} / ${entry.declared_clean_and_jerk_kg ? formatKg(entry.declared_clean_and_jerk_kg) : "—"} kg`;
  }
  return "bez deklaracji";
}

/** Zwarty wiersz listy startujących; klik otwiera okienko szczegółów. */
export function EntryRow({ entry, onOpen }: { entry: EventEntry; onOpen: () => void }) {
  const category = entry.weight_category ?? entry.weight_category_profile;
  return (
    <button
      type="button"
      onClick={onOpen}
      aria-label={`Szczegóły startu: ${entry.display_name}`}
      className="flex min-h-14 w-full items-center gap-3 px-4 py-3 text-left transition hover:bg-raised/70 focus-visible:outline-2 focus-visible:outline-accent"
    >
      {entry.place ? <span className="shrink-0 font-black text-accent-text">#{entry.place}</span> : null}
      <span className="min-w-0 flex-1">
        <span className="block truncate font-semibold">{entry.display_name}</span>
        <span className="block truncate text-xs text-faint">
          {category ? `kat. ${category} · ` : ""}
          {entrySummary(entry)}
          {entry.withdrawal_requested_at ? " · prośba o cofnięcie" : ""}
        </span>
      </span>
      <Badge tone={statusTone(entry.status)}>{ENTRY_STATUSES[entry.status] ?? entry.status}</Badge>
      <span aria-hidden className="shrink-0 text-mute">›</span>
    </button>
  );
}

/** Okienko szczegółów zgłoszonego zawodnika wraz z planem startu. */
export function EntryDetailModal({
  event,
  entry,
  manage,
  own,
  readOnly,
  onClose,
  onChanged,
}: {
  event: SportEvent;
  entry: EventEntry;
  manage: boolean;
  own: boolean;
  readOnly: boolean;
  onClose: () => void;
  onChanged: () => void;
}) {
  const category = entry.weight_category ?? entry.weight_category_profile;
  return (
    <Modal
      open
      onClose={onClose}
      title={entry.display_name}
      hint={`${ENTRY_STATUSES[entry.status] ?? entry.status}${category ? ` · kategoria ${category}` : ""}${entry.place ? ` · miejsce #${entry.place}` : ""}`}
      icon="events"
      wide
    >
      <div className="grid gap-4">
        <p className="text-sm text-mute">
          {entry.declared_snatch_kg || entry.declared_clean_and_jerk_kg
            ? `Deklaracje: rwanie ${entry.declared_snatch_kg ? `${formatKg(entry.declared_snatch_kg)} kg` : "—"}, podrzut ${entry.declared_clean_and_jerk_kg ? `${formatKg(entry.declared_clean_and_jerk_kg)} kg` : "—"}. `
            : "Brak deklaracji. "}
          {entry.body_weight_kg ? `Masa na ważeniu: ${formatKg(entry.body_weight_kg)} kg. ` : ""}
          {entry.total_kg != null
            ? `Wynik: rwanie ${formatKg(entry.snatch_kg ?? 0)} kg + podrzut ${formatKg(entry.clean_and_jerk_kg ?? 0)} kg = dwubój ${formatKg(entry.total_kg)} kg${entry.sinclair ? ` · Sinclair ${entry.sinclair.toFixed(2)}` : ""}.`
            : "Wynik jeszcze nie wpisany."}
        </p>
        {manage ? (
          <div className="flex flex-wrap gap-2">
            <EntryResultForm
              eventId={event.id}
              eventYear={Number(event.starts_at.slice(0, 4))}
              entry={entry}
              onSaved={onChanged}
            />
          </div>
        ) : null}
        <EntryWithdrawalActions
          eventId={event.id}
          entry={entry}
          manage={manage}
          own={own}
          myEntryStatus={event.my_entry_status}
          readOnly={readOnly}
          onChanged={onChanged}
        />
        {event.kind === "competition" && (manage || own) ? (
          <StartPlanPanel eventId={event.id} athleteId={entry.athlete_id} canManage={manage} startsAt={event.starts_at} />
        ) : null}
      </div>
    </Modal>
  );
}
