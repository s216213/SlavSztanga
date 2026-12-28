"use client";

import { FormEvent, useEffect, useState } from "react";
import { PremiumDatePicker } from "@/components/date-picker";
import { Button, Field, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { Athlete, Group, SportEvent } from "@/lib/types";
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
  /** Wybrani odbiorcy przy visibility="selected" (widzą wydarzenie przed zgłoszeniem). */
  audience_athlete_ids: string[];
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
  audience_athlete_ids: [],
};

export function formFrom(event: SportEvent): EventForm {
  return {
    name: event.name,
    kind: event.kind,
    starts_at:
      event.kind === "competition"
        ? toLocalInput(event.starts_at).slice(0, 10)
        : toLocalInput(event.starts_at),
    ends_at:
      event.kind === "competition"
        ? toLocalInput(event.ends_at).slice(0, 10)
        : toLocalInput(event.ends_at),
    location: event.location,
    organizer: event.organizer,
    description: event.description,
    url: event.url ?? "",
    registration_deadline: toLocalInput(event.registration_deadline),
    categories: event.categories,
    status: event.status,
    visibility: event.visibility,
    group_id: event.group_id ?? "",
    // Prefill z detailu (GET /events/{id} zwraca audience tylko staffowi);
    // event z listy audience nie ma — wtedy edytor dociąga detail przy otwarciu.
    audience_athlete_ids: event.audience?.map((member) => member.athlete_id) ?? [],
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
  const [athletes, setAthletes] = useState<Athlete[] | null>(null);
  const [athleteQuery, setAthleteQuery] = useState("");
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);
  // Lista zawodników dopiero, gdy widoczność = wybrani (jak w detail.tsx).
  useEffect(() => {
    if (form.visibility !== "selected" || athletes != null) return;
    api<Athlete[]>("/athletes").then((rows) => setAthletes(rows.filter((row) => !row.hidden))).catch(() => setAthletes([]));
  }, [form.visibility, athletes]);
  // Edycja eventu bez audience (np. z listy): dociągnij detail i uzupełnij
  // wybranych, o ile użytkownik jeszcze nic nie zaznaczył/odznaczył ręcznie.
  useEffect(() => {
    if (!eventId || initial.visibility !== "selected" || initial.audience_athlete_ids.length > 0) return;
    let cancelled = false;
    api<SportEvent>(`/events/${eventId}`)
      .then((detail) => {
        if (cancelled || !detail.audience?.length) return;
        const ids = detail.audience.map((member) => member.athlete_id);
        setForm((current) =>
          current.audience_athlete_ids.length === 0
            ? { ...current, audience_athlete_ids: ids }
            : current,
        );
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
    // Tylko przy otwarciu edycji.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [eventId]);
  const set =
    (key: Exclude<keyof EventForm, "audience_athlete_ids">) =>
    (event: { target: { value: string } }) =>
      setForm((current) => ({ ...current, [key]: event.target.value }));
  const audienceMissing = form.visibility === "selected" && form.audience_athlete_ids.length === 0;
  const visibleAthletes = (athletes ?? []).filter((athlete) =>
    athlete.display_name.toLocaleLowerCase("pl").includes(athleteQuery.trim().toLocaleLowerCase("pl")),
  );

  async function submit(formEvent: FormEvent) {
    formEvent.preventDefault();
    if (audienceMissing) {
      feedback.toast("Wybierz co najmniej jednego zawodnika — inaczej nikt nie zobaczy wydarzenia.");
      return;
    }
    setBusy(true);
    try {
      const payload = {
        name: form.name,
        kind: form.kind,
        // Zawody całodniowe: sama data, bez godzin i końca.
        starts_at:
          form.kind === "competition"
            ? form.starts_at.slice(0, 10)
            : fromLocalInput(form.starts_at),
        ends_at:
          form.kind === "competition"
            ? form.ends_at.slice(0, 10) || null
            : fromLocalInput(form.ends_at),
        location: form.location,
        organizer: form.organizer,
        description: form.description,
        url: form.url,
        registration_deadline: fromLocalInput(form.registration_deadline),
        categories: form.categories,
        status: form.status,
        visibility: form.visibility,
        group_id: form.visibility === "group" && form.group_id ? form.group_id : null,
        ...(form.visibility === "selected"
          ? { audience_athlete_ids: form.audience_athlete_ids }
          : {}),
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
        <select
          className={fieldClass}
          value={form.kind}
          onChange={(e) =>
            setForm((current) => ({
              ...current,
              kind: e.target.value,
              starts_at:
                e.target.value === "competition"
                  ? current.starts_at.slice(0, 10)
                  : current.starts_at.length === 10
                    ? `${current.starts_at}T10:00`
                    : current.starts_at,
              ends_at:
                e.target.value === "competition"
                  ? current.ends_at.slice(0, 10)
                  : current.ends_at.length === 10
                    ? `${current.ends_at}T18:00`
                    : current.ends_at,
            }))
          }
        >
          {Object.entries(EVENT_KINDS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
      </Field>
      {form.kind === "competition" ? (
        <>
          <Field label="Data zawodów od" hint="Zawody całodniowe, mogą być kilkudniowe. Ważenie i wyjazd względem pierwszego dnia.">
            <PremiumDatePicker value={form.starts_at.slice(0, 10)} onChange={(value) => setForm((current) => ({ ...current, starts_at: value }))} />
          </Field>
          <Field label="Data zawodów do (opcjonalnie)">
            <PremiumDatePicker value={form.ends_at.slice(0, 10)} min={form.starts_at.slice(0, 10)} onChange={(value) => setForm((current) => ({ ...current, ends_at: value }))} />
          </Field>
        </>
      ) : (
        <>
          <Field label="Data i godzina">
            <input className={fieldClass} type="datetime-local" value={form.starts_at} onChange={set("starts_at")} required />
          </Field>
          <Field label="Koniec (opcjonalnie)">
            <input className={fieldClass} type="datetime-local" value={form.ends_at} onChange={set("ends_at")} />
          </Field>
        </>
      )}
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
        <input className={fieldClass} value={form.categories} onChange={set("categories")} maxLength={500} placeholder="Np. U20 M 65/70 kg, U17 K 57 kg" />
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
          <option value="selected">Tylko wybrani zawodnicy</option>
        </select>
      </Field>
      {form.visibility === "selected" ? (
        <div className="sm:col-span-2">
          <Field
            label={`Wybrani zawodnicy (${form.audience_athlete_ids.length})`}
            hint="Tylko oni zobaczą wydarzenie przed zgłoszeniem. Wybierz co najmniej jednego."
          >
            <input
              className={fieldClass}
              value={athleteQuery}
              onChange={(e) => setAthleteQuery(e.target.value)}
              placeholder="Szukaj zawodnika…"
              aria-label="Szukaj zawodnika"
            />
          </Field>
          <div className="mt-2 grid max-h-64 gap-2 overflow-y-auto pr-1 sm:grid-cols-2">
            {athletes == null ? (
              <p className="text-sm text-mute">Ładowanie zawodników…</p>
            ) : visibleAthletes.length === 0 ? (
              <p className="text-sm text-mute">
                {athletes.length === 0 ? "Brak zawodników do wyboru." : "Nikt nie pasuje do wyszukiwania."}
              </p>
            ) : (
              visibleAthletes.map((athlete) => {
                const checked = form.audience_athlete_ids.includes(athlete.user_id);
                return (
                  <label
                    key={athlete.user_id}
                    className={`flex min-h-12 items-center gap-3 rounded-xl border px-3 py-2 ${checked ? "border-accent bg-raised" : "border-line bg-card"}`}
                  >
                    <input
                      type="checkbox"
                      checked={checked}
                      onChange={(e) =>
                        setForm((current) => ({
                          ...current,
                          audience_athlete_ids: e.target.checked
                            ? [...current.audience_athlete_ids, athlete.user_id]
                            : current.audience_athlete_ids.filter((id) => id !== athlete.user_id),
                        }))
                      }
                    />
                    <span className="min-w-0">
                      <span className="block truncate font-medium">{athlete.display_name}</span>
                      <span className="block text-xs text-faint">
                        {athlete.weight_category ? `kat. ${athlete.weight_category}` : "bez kategorii"}
                        {athlete.group_name ? ` · ${athlete.group_name}` : ""}
                      </span>
                    </span>
                  </label>
                );
              })
            )}
          </div>
          {audienceMissing ? (
            <p className="mt-2 text-sm font-semibold text-danger">Wybierz co najmniej jednego zawodnika.</p>
          ) : null}
        </div>
      ) : null}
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
        <Button type="submit" disabled={busy || audienceMissing}>
          {busy ? "Zapisywanie…" : eventId ? "Zapisz zmiany" : "Dodaj wydarzenie"}
        </Button>
        <p className="mt-2 text-xs text-faint">
          Opublikowanie, odwołanie i zmiana terminu/miejsca wysyłają powiadomienia personalne tylko do odbiorców wydarzenia.
        </p>
      </div>
    </form>
  );
}
