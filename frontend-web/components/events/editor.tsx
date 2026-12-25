"use client";

import { FormEvent, useEffect, useState } from "react";
import { Button, Field, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { Group, SportEvent } from "@/lib/types";
import { EVENT_KINDS, EVENT_STATUSES, toLocalInput, fromLocalInput } from "./shared";

type EventForm = {
  name: string;
  kind: string;
  starts_at: string;
  ends_at: string;
  location: string;
  organizer: string;
  description: string;
  url: string;
  registration_deadline: string;
  categories: string;
  status: string;
  visibility: string;
  group_id: string;
};

export const emptyForm: EventForm = {
  name: "",
  kind: "competition",
  starts_at: "",
  ends_at: "",
  location: "",
  organizer: "",
  description: "",
  url: "",
  registration_deadline: "",
  categories: "",
  status: "published",
  visibility: "all",
  group_id: "",
};

export function formFrom(event: SportEvent): EventForm {
  return {
    name: event.name,
    kind: event.kind,
    starts_at: toLocalInput(event.starts_at),
    ends_at: toLocalInput(event.ends_at),
    location: event.location,
    organizer: event.organizer,
    description: event.description,
    url: event.url ?? "",
    registration_deadline: toLocalInput(event.registration_deadline),
    categories: event.categories,
    status: event.status,
    visibility: event.visibility,
    group_id: event.group_id ?? "",
  };
}

export function EventEditor({
  initial,
  eventId,
  onSaved,
}: {
  initial: EventForm;
  eventId?: string;
  onSaved: (event: SportEvent) => void;
}) {
  const feedback = useFeedback();
  const [form, setForm] = useState<EventForm>(initial);
  const [groups, setGroups] = useState<Group[]>([]);
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);
  const set = (key: keyof EventForm) => (event: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [key]: event.target.value }));

  async function submit(formEvent: FormEvent) {
    formEvent.preventDefault();
    setBusy(true);
    try {
      const payload = {
        name: form.name,
        kind: form.kind,
        starts_at: fromLocalInput(form.starts_at),
        ends_at: fromLocalInput(form.ends_at),
        location: form.location,
        organizer: form.organizer,
        description: form.description,
        url: form.url,
        registration_deadline: fromLocalInput(form.registration_deadline),
        categories: form.categories,
        status: form.status,
        visibility: form.visibility,
        group_id: form.visibility === "group" && form.group_id ? form.group_id : null,
      };
      const result = eventId
        ? await api<{ event: SportEvent; notified: number }>(`/events/${eventId}`, {
            method: "PATCH",
            body: JSON.stringify(payload),
          })
        : await api<{ event: SportEvent; notified: number }>("/events", {
            method: "POST",
            body: JSON.stringify(payload),
          });
      feedback.toast(
        result.notified > 0
          ? `Zapisano. Powiadomiono ${result.notified} zawodników (skrzynka + push).`
          : "Zapisano wydarzenie.",
      );
      onSaved(result.event);
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać wydarzenia.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="grid gap-3 sm:grid-cols-2">
      <Field label="Nazwa">
        <input className={fieldClass} value={form.name} onChange={set("name")} required maxLength={160} placeholder="Np. Mistrzostwa Śląska U20" />
      </Field>
      <Field label="Typ">
        <select className={fieldClass} value={form.kind} onChange={set("kind")}>
          {Object.entries(EVENT_KINDS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </Field>
      <Field label="Data i godzina">
        <input className={fieldClass} type="datetime-local" value={form.starts_at} onChange={set("starts_at")} required />
      </Field>
      <Field label="Koniec (opcjonalnie)">
        <input className={fieldClass} type="datetime-local" value={form.ends_at} onChange={set("ends_at")} />
      </Field>
      <Field label="Miejsce">
        <input className={fieldClass} value={form.location} onChange={set("location")} maxLength={200} />
      </Field>
      <Field label="Organizator">
        <input className={fieldClass} value={form.organizer} onChange={set("organizer")} maxLength={200} />
      </Field>
      <Field label="Termin zgłoszeń">
        <input className={fieldClass} type="datetime-local" value={form.registration_deadline} onChange={set("registration_deadline")} />
      </Field>
      <Field label="Kategorie wagowe / wiekowe">
        <input className={fieldClass} value={form.categories} onChange={set("categories")} maxLength={500} placeholder="Np. U20 M 65/71 kg, U17 K 59 kg" />
      </Field>
      <Field label="Link (https)">
        <input className={fieldClass} value={form.url} onChange={set("url")} placeholder="https://…" />
      </Field>
      <Field label="Status">
        <select className={fieldClass} value={form.status} onChange={set("status")}>
          {Object.entries(EVENT_STATUSES).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </Field>
      <Field label="Widoczność">
        <select className={fieldClass} value={form.visibility} onChange={set("visibility")}>
          <option value="all">Wszyscy moi zawodnicy</option>
          <option value="group">Wybrana grupa</option>
          <option value="selected">Tylko zgłoszeni zawodnicy</option>
        </select>
      </Field>
      {form.visibility === "group" ? (
        <Field label="Grupa">
          <select className={fieldClass} value={form.group_id} onChange={set("group_id")} required>
            <option value="">Wybierz grupę…</option>
            {groups.map((group) => (
              <option key={group.id} value={group.id}>{group.name}</option>
            ))}
          </select>
        </Field>
      ) : null}
      <div className="sm:col-span-2">
        <Field label="Opis">
          <textarea className={`${fieldClass} min-h-24`} value={form.description} onChange={set("description")} maxLength={4000} />
        </Field>
      </div>
      <div className="sm:col-span-2">
        <Button type="submit" disabled={busy}>
          {busy ? "Zapisywanie…" : eventId ? "Zapisz zmiany" : "Dodaj wydarzenie"}
        </Button>
        <p className="mt-2 text-xs text-faint">
          Opublikowanie, odwołanie i zmiana terminu/miejsca wysyłają powiadomienia personalne tylko do odbiorców wydarzenia.
        </p>
      </div>
    </form>
  );
}
