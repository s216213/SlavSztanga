"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useMemo, useState } from "react";
import { Banner, Button, Card, Empty, GroupedList, PageTitle, Pending, Segmented } from "@/components/ui";
import { api } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { SportEvent } from "@/lib/types";
import { EVENT_KINDS, EVENT_KIND_COLORS, dayKey, dayTitle, EventCard } from "./shared";
import { emptyForm, EventEditor } from "./editor";

export function EventsScreen() {
  const { mode } = useSession();
  const router = useRouter();
  const [events, setEvents] = useState<SportEvent[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [showEditor, setShowEditor] = useState(false);
  const [editorDay, setEditorDay] = useState<string | null>(null);
  const [selectedDay, setSelectedDay] = useState<string | null>(null);
  const [tab, setTab] = useState<"upcoming" | "calendar" | "past">("upcoming");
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
      <Segmented
        label="Widok zawodów"
        value={tab}
        onChange={setTab}
        options={[
          { key: "upcoming", label: `Nadchodzące (${upcoming.length})` },
          { key: "calendar", label: "Kalendarz" },
          { key: "past", label: `Minione (${past.length})` },
        ]}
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
              starts_at: editorDay ?? "",
            }}
            onSaved={(event) => router.push(`/events/${event.id}`)}
          />
        </Card>
      ) : null}

      {tab === "calendar" ? (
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
      ) : null}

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

      {tab === "upcoming" ? (
      <section className="flex flex-col gap-3" aria-label="Nadchodzące wydarzenia">
        {upcoming.length === 0 ? (
          <Empty
            icon="calendar"
            title="Brak nadchodzących wydarzeń"
            text={staff ? "Dodaj zawody, zgrupowanie albo badania i zgłoś zawodników." : "Gdy trener opublikuje zawody, pojawią się tutaj i dostaniesz powiadomienie."}
            action={staff ? "Dodaj wydarzenie" : undefined}
            onAction={staff ? () => setShowEditor(true) : undefined}
          />
        ) : (
          <GroupedList>{upcoming.map((event) => <EventCard key={event.id} event={event} />)}</GroupedList>
        )}
      </section>
      ) : null}

      {tab === "past" ? (
        <section className="flex flex-col gap-3" aria-label="Minione wydarzenia i wyniki">
          {past.length === 0 ? (
            <Empty icon="trophy" title="Brak minionych wydarzeń" text="Wyniki pojawią się tu po pierwszych zawodach." action="Zobacz nadchodzące" onAction={() => setTab("upcoming")} />
          ) : (
            <GroupedList>{past.map((event) => <EventCard key={event.id} event={event} />)}</GroupedList>
          )}
        </section>
      ) : null}
    </div>
  );
}
