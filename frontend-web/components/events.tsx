"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useCallback, useEffect, useMemo, useState } from "react";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { StartPlanPanel } from "@/components/stage2";
import { api, readView } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { useSession } from "@/lib/session";
import type { Athlete, EventEntry, Group, SportEvent } from "@/lib/types";

export const EVENT_KINDS: Record<string, string> = {
  competition: "Zawody",
  camp: "Zgrupowanie",
  medical: "Badania",
  other: "Wydarzenie",
};

export const EVENT_STATUSES: Record<string, string> = {
  draft: "Szkic",
  published: "Opublikowane",
  cancelled: "Odwołane",
  finished: "Zakończone",
};

export const ENTRY_STATUSES: Record<string, string> = {
  invited: "Zaproszony",
  confirmed: "Potwierdzony",
  declined: "Odrzucony",
  registered: "Zgłoszony",
  withdrawn: "Wycofany",
};

function parseDecimal(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
}

function when(iso: string): string {
  return new Date(iso).toLocaleString("pl-PL", {
    timeZone: "Europe/Warsaw",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function countdown(iso: string): string | null {
  const ms = new Date(iso).getTime() - Date.now();
  if (ms < 0) return null;
  const days = Math.floor(ms / 86_400_000);
  if (days > 1) return `za ${days} dni`;
  if (days === 1) return "jutro";
  const hours = Math.floor(ms / 3_600_000);
  return hours >= 1 ? `za ${hours} godz.` : "dziś";
}

export const EVENT_KIND_COLORS: Record<string, string> = {
  competition: "#d4f542",
  camp: "#2dd4bf",
  medical: "#60a5fa",
  other: "#fbbf24",
};

const warsawDay = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Europe/Warsaw",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

/** Klucz dnia RRRR-MM-DD w strefie Europe/Warsaw. */
function dayKey(date: Date): string {
  return warsawDay.format(date);
}

function dayTitle(key: string): string {
  const [year, month, day] = key.split("-").map(Number);
  const label = new Date(year, month - 1, day).toLocaleDateString("pl-PL", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  });
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function statusTone(status: string): "good" | "warn" | "danger" | "info" | "neutral" {
  if (status === "published" || status === "confirmed" || status === "registered") return "good";
  if (status === "cancelled" || status === "declined" || status === "withdrawn") return "danger";
  if (status === "draft" || status === "invited") return "warn";
  return "neutral";
}

function toLocalInput(iso: string | null): string {
  if (!iso) return "";
  const date = new Date(iso);
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function fromLocalInput(value: string): string | null {
  if (!value) return null;
  return new Date(value).toISOString();
}

function EventCard({ event }: { event: SportEvent }) {
  const left = countdown(event.starts_at);
  return (
    <Link
      href={`/events/${event.id}`}
      className="block rounded-2xl border border-line bg-card p-4 transition hover:border-accent/60 sm:p-5"
    >
      <div className="flex flex-wrap items-center gap-2">
        <Badge tone="info">{EVENT_KINDS[event.kind] ?? event.kind}</Badge>
        <Badge tone={statusTone(event.status)}>{EVENT_STATUSES[event.status] ?? event.status}</Badge>
        {event.my_entry_status ? (
          <Badge tone={statusTone(event.my_entry_status)}>
            Mój start: {ENTRY_STATUSES[event.my_entry_status] ?? event.my_entry_status}
          </Badge>
        ) : null}
        {left && event.status === "published" ? (
          <span className="ml-auto text-sm font-semibold text-accent-text">{left}</span>
        ) : null}
      </div>
      <p className="mt-2 text-lg font-bold">{event.name}</p>
      <p className="text-sm text-mute">
        {when(event.starts_at)}
        {event.location ? ` · ${event.location}` : ""}
        {event.organizer ? ` · ${event.organizer}` : ""}
      </p>
      {event.registration_deadline ? (
        <p className="mt-1 text-xs text-faint">Zgłoszenia do {when(event.registration_deadline)}</p>
      ) : null}
      <p className="mt-2 text-xs text-faint">
        Zgłoszonych: {event.entries_count} · potwierdzonych: {event.confirmed_count}
        {event.categories ? ` · ${event.categories}` : ""}
      </p>
    </Link>
  );
}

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

const emptyForm: EventForm = {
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

function formFrom(event: SportEvent): EventForm {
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

function EventEditor({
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

export function EventsScreen() {
  const { mode } = useSession();
  const router = useRouter();
  const [events, setEvents] = useState<SportEvent[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showEditor, setShowEditor] = useState(false);
  const [editorDay, setEditorDay] = useState<string | null>(null);
  const [selectedDay, setSelectedDay] = useState<string | null>(null);
  const [renderedAt] = useState(() => Date.now());
  const [month, setMonth] = useState(() => {
    const now = new Date();
    return { year: now.getFullYear(), month: now.getMonth() };
  });
  const staff = mode !== "athlete";

  const load = useCallback(() => {
    api<{ events: SportEvent[] }>("/events")
      .then((data) => setEvents(data.events))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : "Błąd ładowania zawodów."));
  }, []);
  useEffect(load, [load]);

  const eventsByDay = useMemo(() => {
    const map = new Map<string, SportEvent[]>();
    for (const event of events ?? []) {
      const key = dayKey(new Date(event.starts_at));
      map.set(key, [...(map.get(key) ?? []), event]);
    }
    for (const dayEvents of map.values()) {
      dayEvents.sort((a, b) => a.starts_at.localeCompare(b.starts_at));
    }
    return map;
  }, [events]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!events) return <Pending />;

  const now = renderedAt;
  const upcoming = events.filter((event) => new Date(event.starts_at).getTime() >= now - 86_400_000);
  const past = events.filter((event) => new Date(event.starts_at).getTime() < now - 86_400_000).reverse();
  const firstDay = new Date(month.year, month.month, 1);
  const startOffset = (firstDay.getDay() + 6) % 7;
  const monthLabel = firstDay.toLocaleDateString("pl-PL", { month: "long", year: "numeric" });
  const todayKey = dayKey(new Date(now));
  const gridDays = Array.from({ length: 42 }, (_, index) => {
    const date = new Date(month.year, month.month, 1 - startOffset + index);
    const key = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
    return { date, key, inMonth: date.getMonth() === month.month };
  });
  const selectedEvents = selectedDay ? (eventsByDay.get(selectedDay) ?? []) : [];

  function openEditorForDay(key: string) {
    setSelectedDay(null);
    setEditorDay(key);
    setShowEditor(true);
  }

  return (
    <div className="flex flex-col gap-5">
      <PageTitle
        title="Zawody i wydarzenia"
        hint={staff ? "Kalendarz startów Twoich zawodników: kliknij dzień, aby dodać wydarzenie." : "Twoje zawody i wydarzenia — kliknij dzień, aby zobaczyć szczegóły i potwierdzić udział."}
        action={
          staff ? (
            <Button
              onClick={() => {
                setEditorDay(null);
                setShowEditor((value) => !value);
              }}
            >
              {showEditor ? "Ukryj formularz" : "Nowe wydarzenie"}
            </Button>
          ) : undefined
        }
      />
      {staff && showEditor ? (
        <Card>
          <h2 className="mb-3 text-lg font-semibold">
            Nowe wydarzenie{editorDay ? ` — ${dayTitle(editorDay)}` : ""}
          </h2>
          <EventEditor
            key={editorDay ?? "bez-daty"}
            initial={{
              ...emptyForm,
              starts_at: editorDay ? `${editorDay}T10:00` : "",
            }}
            onSaved={(event) => router.push(`/events/${event.id}`)}
          />
        </Card>
      ) : null}

      <Card>
        <div className="flex items-center justify-between gap-2">
          <Button
            tone="line"
            onClick={() =>
              setMonth((current) =>
                current.month === 0
                  ? { year: current.year - 1, month: 11 }
                  : { year: current.year, month: current.month - 1 },
              )
            }
          >
            ←
          </Button>
          <h2 className="text-lg font-semibold capitalize">{monthLabel}</h2>
          <div className="flex gap-2">
            <Button
              tone="ghost"
              onClick={() => {
                const today = new Date();
                setMonth({ year: today.getFullYear(), month: today.getMonth() });
              }}
            >
              Dziś
            </Button>
            <Button
              tone="line"
              onClick={() =>
                setMonth((current) =>
                  current.month === 11
                    ? { year: current.year + 1, month: 0 }
                    : { year: current.year, month: current.month + 1 },
                )
              }
            >
              →
            </Button>
          </div>
        </div>
        <div className="mt-3 grid grid-cols-7 gap-1 text-center text-xs text-faint">
          {["Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"].map((day) => (
            <span key={day} className="py-1 font-semibold">{day}</span>
          ))}
          {gridDays.map(({ date, key, inMonth }) => {
            const dayEvents = eventsByDay.get(key) ?? [];
            const isToday = key === todayKey;
            return (
              <button
                key={key}
                type="button"
                onClick={() => setSelectedDay(key)}
                aria-label={`${dayTitle(key)}${dayEvents.length ? `, wydarzeń: ${dayEvents.length}` : ", brak wydarzeń"}`}
                className={`min-h-14 rounded-xl border p-1 text-left transition hover:border-accent/60 ${isToday ? "border-accent bg-raised" : "border-line"} ${dayEvents.length ? "bg-raised" : ""} ${inMonth ? "" : "opacity-40"}`}
              >
                <span className={`text-xs font-semibold ${isToday ? "text-accent-text" : "text-mute"}`}>
                  {date.getDate()}
                </span>
                {dayEvents.slice(0, 2).map((event) => (
                  <span
                    key={event.id}
                    className="mt-0.5 block truncate rounded-md px-1 py-0.5 text-[11px] font-semibold text-black"
                    style={{ backgroundColor: EVENT_KIND_COLORS[event.kind] ?? EVENT_KIND_COLORS.other }}
                    title={event.name}
                  >
                    {event.name}
                  </span>
                ))}
                {dayEvents.length > 2 ? (
                  <span className="mt-0.5 block text-[11px] text-faint">+{dayEvents.length - 2} więcej</span>
                ) : null}
              </button>
            );
          })}
        </div>
        <div className="mt-3 flex flex-wrap gap-4 text-xs text-mute">
          {Object.entries(EVENT_KINDS).map(([kind, label]) => (
            <span key={kind} className="inline-flex items-center gap-1.5">
              <span
                className="inline-block h-2 w-2 rounded-full"
                style={{ backgroundColor: EVENT_KIND_COLORS[kind] }}
              />
              {label}
            </span>
          ))}
        </div>
      </Card>

      {selectedDay ? (
        <div
          className="fixed inset-0 z-50 grid place-items-center bg-black/60 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label={dayTitle(selectedDay)}
          onClick={() => setSelectedDay(null)}
        >
          <div
            className="max-h-[85vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-line bg-card p-5 shadow-[0_24px_60px_-24px_rgba(0,0,0,0.8)]"
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-lg font-bold">{dayTitle(selectedDay)}</h2>
                <p className="text-sm text-mute">
                  {selectedEvents.length === 0
                    ? "Brak wydarzeń tego dnia."
                    : selectedEvents.length === 1
                      ? "1 wydarzenie"
                      : `${selectedEvents.length} wydarzeń`}
                </p>
              </div>
              <Button tone="ghost" onClick={() => setSelectedDay(null)}>✕</Button>
            </div>
            <div className="mt-4 flex flex-col gap-3">
              {selectedEvents.map((event) => (
                <EventCard key={event.id} event={event} />
              ))}
              {staff ? (
                <Button onClick={() => openEditorForDay(selectedDay)}>
                  + Utwórz wydarzenie tego dnia
                </Button>
              ) : selectedEvents.length === 0 ? (
                <p className="text-sm text-mute">
                  Gdy trener opublikuje zawody na ten dzień, zobaczysz je tutaj i dostaniesz powiadomienie.
                </p>
              ) : null}
            </div>
          </div>
        </div>
      ) : null}

      <section className="flex flex-col gap-3">
        <h2 className="text-lg font-semibold">Nadchodzące</h2>
        {upcoming.length === 0 ? (
          <Empty
            title="Brak nadchodzących wydarzeń"
            text={staff ? "Dodaj zawody, zgrupowanie albo badania i zgłoś zawodników." : "Gdy trener opublikuje zawody, pojawią się tutaj i dostaniesz powiadomienie."}
            action={staff ? "Dodaj wydarzenie" : undefined}
            onAction={staff ? () => setShowEditor(true) : undefined}
          />
        ) : (
          upcoming.map((event) => <EventCard key={event.id} event={event} />)
        )}
      </section>

      {past.length > 0 ? (
        <section className="flex flex-col gap-3">
          <h2 className="text-lg font-semibold">Minione i wyniki</h2>
          {past.map((event) => (
            <EventCard key={event.id} event={event} />
          ))}
        </section>
      ) : null}
    </div>
  );
}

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
