"use client";

import Link from "next/link";
import { Badge } from "@/components/ui";
import type { SportEvent } from "@/lib/types";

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

export function parseDecimal(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
}

export function when(iso: string): string {
  return new Date(iso).toLocaleString("pl-PL", {
    timeZone: "Europe/Warsaw",
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function countdown(iso: string): string | null {
  const ms = new Date(iso).getTime() - Date.now();
  if (ms < 0) return null;
  const days = Math.floor(ms / 86_400_000);
  if (days > 1) return `za ${days} dni`;
  if (days === 1) return "jutro";
  const hours = Math.floor(ms / 3_600_000);
  return hours >= 1 ? `za ${hours} godz.` : "dziś";
}

/** Zawody są całodniowe, mogą być kilkudniowe: data od–do. Pozostałe typy z godziną. */
export function eventWhen(event: SportEvent): string {
  if (event.kind !== "competition") return when(event.starts_at);
  const format = (iso: string) =>
    new Date(iso).toLocaleDateString("pl-PL", {
      timeZone: "Europe/Warsaw",
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
    });
  const start = format(event.starts_at);
  if (event.ends_at && dayKey(new Date(event.ends_at)) > dayKey(new Date(event.starts_at))) {
    return `${start}–${format(event.ends_at)} (cały dzień)`;
  }
  return `${start} (cały dzień)`;
}

export function eventCountdown(event: SportEvent): string | null {
  if (event.kind !== "competition") return countdown(event.starts_at);
  const today = dayKey(new Date());
  const target = dayKey(new Date(event.starts_at));
  const days = Math.round(
    (new Date(`${target}T00:00:00Z`).getTime() - new Date(`${today}T00:00:00Z`).getTime()) /
      86_400_000,
  );
  if (days < 0) return null;
  if (days === 0) return "dziś";
  if (days === 1) return "jutro";
  return `za ${days} dni`;
}

export const EVENT_KIND_COLORS: Record<string, string> = {
  competition: "#d92323",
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
export function dayKey(date: Date): string {
  return warsawDay.format(date);
}

export function dayTitle(key: string): string {
  const [year, month, day] = key.split("-").map(Number);
  const label = new Date(year, month - 1, day).toLocaleDateString("pl-PL", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  });
  return label.charAt(0).toUpperCase() + label.slice(1);
}

export function statusTone(status: string): "good" | "warn" | "danger" | "info" | "neutral" {
  if (status === "published" || status === "confirmed" || status === "registered") return "good";
  if (status === "cancelled" || status === "declined" || status === "withdrawn") return "danger";
  if (status === "draft" || status === "invited") return "warn";
  return "neutral";
}

export function toLocalInput(iso: string | null): string {
  if (!iso) return "";
  const date = new Date(iso);
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function fromLocalInput(value: string): string | null {
  if (!value) return null;
  return new Date(value).toISOString();
}

export function EventCard({ event }: { event: SportEvent }) {
  const left = eventCountdown(event);
  return (
    <Link
      href={`/events/${event.id}`}
      className="block rounded-2xl border border-line bg-card p-4 transition hover:border-[var(--line-strong)] sm:p-5"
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
        {eventWhen(event)}
        {event.location ? ` · ${event.location}` : ""}
        {event.organizer ? ` · ${event.organizer}` : ""}
      </p>
      {event.departure_at ? (
        <p className="mt-1 text-sm font-semibold text-accent-text">
          Wyjazd: {when(event.departure_at)}
          {event.departure_place ? ` · ${event.departure_place}` : ""}
        </p>
      ) : null}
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
