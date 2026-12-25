"use client";

/**
 * Uczestnicy wydarzenia bez konta w platformie (np. zawodnicy z innego klubu
 * jadący z ekipą): minimalistyczny wiersz na liście „Kto jedzie", szczegóły
 * w okienku po kliknięciu + modal dodawania/edycji dla staffu.
 * Usuwanie z potwierdzeniem, też tylko staff.
 */

import { FormEvent, useState } from "react";
import { Badge, Button, Field, fieldClass } from "@/components/ui";
import { Modal } from "@/components/modal";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { ExternalParticipant } from "@/lib/types";

export function ExternalParticipantRow({
  eventId,
  participant,
  manage,
  onEdit,
  onChanged,
}: {
  eventId: string;
  participant: ExternalParticipant;
  manage: boolean;
  onEdit: (participant: ExternalParticipant) => void;
  onChanged: () => void;
}) {
  const feedback = useFeedback();
  const [busy, setBusy] = useState(false);
  const [open, setOpen] = useState(false);

  async function remove() {
    const ok = await feedback.confirm(`Usunąć z listy jadących: ${participant.display_name}?`);
    if (!ok) return;
    setBusy(true);
    try {
      await api(`/events/${eventId}/external-participants/${participant.id}`, { method: "DELETE" });
      feedback.toast("Usunięto osobę bez konta z listy jadących.");
      onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć osoby.");
    } finally {
      setBusy(false);
    }
  }

  const meta = [
    participant.group_label,
    participant.weight_category ? `kat. ${participant.weight_category}` : null,
  ]
    .filter(Boolean)
    .join(" · ");
  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label={`Szczegóły uczestnika bez konta: ${participant.display_name}`}
        className="flex min-h-14 w-full items-center gap-3 px-4 py-3 text-left transition hover:bg-raised/70 focus-visible:outline-2 focus-visible:outline-accent"
      >
        <span className="min-w-0 flex-1">
          <span className="block truncate font-semibold">{participant.display_name}</span>
          {meta ? <span className="block truncate text-xs text-faint">{meta}</span> : null}
        </span>
        <Badge tone="info">bez konta</Badge>
        <span aria-hidden className="shrink-0 text-mute">›</span>
      </button>
      {open ? (
        <Modal
          open
          onClose={() => setOpen(false)}
          title={participant.display_name}
          hint={meta || "Uczestnik bez konta w platformie"}
          icon="events"
        >
          <div className="grid gap-4">
            <p className="text-sm whitespace-pre-wrap text-mute">
              {participant.note || "Brak notatki."}
            </p>
            {manage ? (
              <div className="flex flex-wrap gap-2">
                <Button
                  tone="line"
                  onClick={() => {
                    setOpen(false);
                    onEdit(participant);
                  }}
                >
                  Edytuj
                </Button>
                <Button tone="ghost" disabled={busy} onClick={() => void remove()}>
                  {busy ? "Usuwanie…" : "Usuń z listy"}
                </Button>
              </div>
            ) : null}
          </div>
        </Modal>
      ) : null}
    </>
  );
}

export function ExternalParticipantModal({
  eventId,
  participant,
  onClose,
  onSaved,
}: {
  eventId: string;
  /** null = dodawanie nowej osoby. */
  participant: ExternalParticipant | null;
  onClose: () => void;
  onSaved: () => void;
}) {
  const feedback = useFeedback();
  const [displayName, setDisplayName] = useState(participant?.display_name ?? "");
  const [groupLabel, setGroupLabel] = useState(participant?.group_label ?? "");
  const [weightCategory, setWeightCategory] = useState(participant?.weight_category ?? "");
  const [note, setNote] = useState(participant?.note ?? "");
  const [busy, setBusy] = useState(false);

  async function submit(formEvent: FormEvent) {
    formEvent.preventDefault();
    setBusy(true);
    try {
      const payload = {
        display_name: displayName.trim(),
        group_label: groupLabel.trim() || null,
        weight_category: weightCategory.trim() || null,
        note: note.trim() || null,
      };
      if (participant) {
        await api(`/events/${eventId}/external-participants/${participant.id}`, {
          method: "PATCH",
          body: JSON.stringify(payload),
        });
        feedback.toast("Zapisano osobę bez konta.");
      } else {
        await api(`/events/${eventId}/external-participants`, {
          method: "POST",
          body: JSON.stringify(payload),
        });
        feedback.toast("Dodano osobę bez konta do listy jadących.");
      }
      onSaved();
      onClose();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać osoby.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      open
      onClose={onClose}
      title={participant ? "Edytuj osobę bez konta" : "Dodaj osobę bez konta"}
      hint="Pojawi się na liście „Kto jedzie” obok zgłoszonych zawodników."
      icon="events"
    >
      <form onSubmit={submit} className="grid gap-3">
        <Field label="Imię i nazwisko">
          <input
            className={fieldClass}
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            required
            maxLength={120}
            placeholder="Np. Jan Kowalski"
          />
        </Field>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Grupa / klub (opcjonalnie)">
            <input
              className={fieldClass}
              value={groupLabel}
              onChange={(e) => setGroupLabel(e.target.value)}
              maxLength={120}
              placeholder="Np. gość z innego klubu"
            />
          </Field>
          <Field label="Kategoria wagowa (opcjonalnie)">
            <input
              className={fieldClass}
              value={weightCategory}
              onChange={(e) => setWeightCategory(e.target.value)}
              maxLength={40}
              placeholder="Np. 71 kg"
            />
          </Field>
        </div>
        <Field label="Notatka (opcjonalnie)">
          <textarea
            className={`${fieldClass} min-h-20`}
            value={note}
            onChange={(e) => setNote(e.target.value)}
            maxLength={500}
          />
        </Field>
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={busy || !displayName.trim()}>
            {busy ? "Zapisywanie…" : participant ? "Zapisz zmiany" : "Dodaj do listy"}
          </Button>
          <Button tone="ghost" onClick={onClose}>
            Anuluj
          </Button>
        </div>
      </form>
    </Modal>
  );
}
