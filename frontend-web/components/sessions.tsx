"use client";

// Etap A (web): wybór miejsca/typu/godziny sesji, badge miejsca,
// potwierdzenia sesji pozaklubowych, kalendarz sesji kolorami miejsca
// z filtrami oraz frekwencja/objętość wg miejsca treningu.

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { PremiumDatePicker } from "@/components/date-picker";
import { Badge, Button, Card, Field, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { mondayOf, weekLabel } from "@/lib/calendar";
import {
  LOCATION_LABELS,
  LOCATION_TYPES,
  SESSION_TYPE_LABELS,
  SESSION_TYPES,
  confirmationLabel,
  filterSessions,
  locationColor,
  locationLabel,
  sessionBadge,
  type SessionMeta,
} from "@/lib/sessions";
import type { Athlete, LocationStats, SessionRow } from "@/lib/types";

export type SessionFieldsValue = {
  location_type: string;
  location_name: string;
  session_type: string;
  starts_at_time: string;
};

export const defaultSessionFields: SessionFieldsValue = {
  location_type: "club",
  location_name: "",
  session_type: "club",
  starts_at_time: "",
};

export function sessionFieldsBody(value: SessionFieldsValue) {
  return {
    location_type: value.location_type,
    location_name: value.location_name.trim(),
    session_type: value.session_type,
    starts_at_time: value.starts_at_time || null,
  };
}

/** Wybór miejsca treningu, typu sesji i godziny rozpoczęcia. */
export function SessionFieldsPicker({
  value,
  onChange,
  compact = false,
}: {
  value: SessionFieldsValue;
  onChange: (next: SessionFieldsValue) => void;
  compact?: boolean;
}) {
  return (
    <div className={`grid gap-3 ${compact ? "sm:grid-cols-2" : "sm:grid-cols-4"}`}>
      <Field label="Miejsce treningu">
        <select
          className={fieldClass}
          value={value.location_type}
          onChange={(e) => {
            const location_type = e.target.value;
            onChange({
              ...value,
              location_type,
              session_type:
                location_type === "club"
                  ? value.session_type === "additional"
                    ? "club"
                    : value.session_type
                  : value.session_type === "club"
                    ? "additional"
                    : value.session_type,
            });
          }}
        >
          {LOCATION_TYPES.map((type) => (
            <option key={type} value={type}>
              {LOCATION_LABELS[type]}
            </option>
          ))}
        </select>
      </Field>
      <Field label={value.location_type === "other" ? "Nazwa miejsca (wymagana)" : "Nazwa miejsca"}>
        <input
          className={fieldClass}
          value={value.location_name}
          maxLength={80}
          placeholder={
            value.location_type === "public_gym"
              ? "np. FitPark"
              : value.location_type === "club"
                ? "np. CKS Slavia"
                : "Nazwa miejsca"
          }
          onChange={(e) => onChange({ ...value, location_name: e.target.value })}
        />
      </Field>
      <Field label="Typ sesji">
        <select
          className={fieldClass}
          value={value.session_type}
          onChange={(e) => onChange({ ...value, session_type: e.target.value })}
        >
          {SESSION_TYPES.map((type) => (
            <option key={type} value={type}>
              {SESSION_TYPE_LABELS[type]}
            </option>
          ))}
        </select>
      </Field>
      <Field label="Godzina rozpoczęcia">
        <input
          className={fieldClass}
          type="time"
          value={value.starts_at_time}
          onChange={(e) => onChange({ ...value, starts_at_time: e.target.value })}
        />
      </Field>
    </div>
  );
}

/** Kolorowy badge miejsca/godziny sesji (kolor wg miejsca treningu). */
export function SessionBadge({ meta }: { meta: SessionMeta }) {
  const color = locationColor(meta.location_type);
  const confirmation = confirmationLabel(meta.confirmation_status);
  return (
    <span className="inline-flex flex-wrap items-center gap-1.5">
      <span
        className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-semibold ${color.chip}`}
      >
        <span
          aria-hidden
          className="h-2 w-2 rounded-full"
          style={{ backgroundColor: color.dot }}
        />
        {sessionBadge(meta)}
      </span>
      {confirmation ? <Badge tone="warn">{confirmation}</Badge> : null}
    </span>
  );
}

/** Trener: sesje pozaklubowe zawodników czekające na potwierdzenie. */
export function PendingSessionsCard() {
  const feedback = useFeedback();
  const [rows, setRows] = useState<SessionRow[] | null>(null);
  const [busy, setBusy] = useState<string | null>(null);

  function reload() {
    return api<{ sessions: SessionRow[] }>("/sessions/pending")
      .then((data) => setRows(data.sessions))
      .catch(() => setRows([]));
  }

  useEffect(() => {
    let live = true;
    api<{ sessions: SessionRow[] }>("/sessions/pending")
      .then((data) => {
        if (live) setRows(data.sessions);
      })
      .catch(() => {
        if (live) setRows([]);
      });
    return () => {
      live = false;
    };
  }, []);

  async function decide(row: SessionRow, status: "confirmed" | "rejected") {
    setBusy(row.assignment_id);
    try {
      await api(`/assignments/${row.assignment_id}/confirm`, {
        method: "PATCH",
        body: JSON.stringify({ status }),
      });
      feedback.toast(
        status === "confirmed"
          ? `Potwierdzono sesję: ${row.display_name} · ${row.date}`
          : `Odrzucono sesję: ${row.display_name} · ${row.date}`,
      );
      await reload();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać decyzji.");
    } finally {
      setBusy(null);
    }
  }

  if (!rows || rows.length === 0) return null;
  return (
    <Card>
      <h2 className="text-xl font-semibold">Sesje pozaklubowe do potwierdzenia ({rows.length})</h2>
      <p className="mt-1 text-sm text-mute">
        Własne treningi zawodników poza klubem. Potwierdzenie albo odrzucenie wysyła zawodnikowi
        powiadomienie.
      </p>
      <div className="mt-4 grid gap-3">
        {rows.map((row) => (
          <div
            key={row.assignment_id}
            className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-line bg-raised p-4"
          >
            <div className="min-w-0">
              <p className="font-semibold">
                {row.display_name} · {row.plan_name}
              </p>
              <p className="text-sm text-mute">
                {weekdayPl(row.date)} {row.date}
              </p>
              <div className="mt-1.5">
                <SessionBadge meta={row} />
              </div>
            </div>
            <div className="flex gap-2">
              <Button disabled={busy != null} onClick={() => void decide(row, "confirmed")}>
                Potwierdź
              </Button>
              <Button tone="danger" disabled={busy != null} onClick={() => void decide(row, "rejected")}>
                Odrzuć
              </Button>
            </div>
          </div>
        ))}
      </div>
    </Card>
  );
}

/** Frekwencja i objętość osobno dla każdego miejsca (3× klub + 3× siłownia). */
export function LocationStatsCard({ athletes }: { athletes?: Athlete[] }) {
  const [athleteId, setAthleteId] = useState("");
  const [rows, setRows] = useState<LocationStats[] | null>(null);
  const [from, setFrom] = useState(() => shiftDate(todayIso(), -83));
  const [to, setTo] = useState(todayIso());

  useEffect(() => {
    let live = true;
    const query = new URLSearchParams({ from, to });
    if (athleteId) query.set("athlete_id", athleteId);
    api<{ by_location: LocationStats[] }>(`/stats/by-location?${query}`)
      .then((data) => {
        if (live) setRows(data.by_location);
      })
      .catch(() => {
        if (live) setRows([]);
      });
    return () => {
      live = false;
    };
  }, [athleteId, from, to]);

  const active = (rows ?? []).filter(
    (row) => row.planned_sessions > 0 || row.log_entries > 0 || row.attendance_marked > 0,
  );
  if (rows != null && active.length === 0 && !athletes) return null;
  return (
    <Card>
      <h2 className="text-xl font-semibold">Frekwencja i objętość wg miejsca</h2>
      <p className="mt-1 text-sm text-mute">
        Osobno klub, siłownia publiczna, dom i inne miejsca — zaplanowane sesje, wykonanie,
        obecność i objętość w kg z dziennika.
      </p>
      <div className="mt-4 grid gap-3 sm:grid-cols-3">
        {athletes ? (
          <Field label="Zawodnik">
            <select
              className={fieldClass}
              value={athleteId}
              onChange={(e) => setAthleteId(e.target.value)}
            >
              <option value="">Wszyscy moi zawodnicy</option>
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                </option>
              ))}
            </select>
          </Field>
        ) : null}
        <Field label="Od">
          <PremiumDatePicker value={from} onChange={setFrom} />
        </Field>
        <Field label="Do">
          <PremiumDatePicker value={to} onChange={setTo} />
        </Field>
      </div>
      {rows == null ? (
        <p className="mt-4 text-sm text-mute">Ładowanie statystyk…</p>
      ) : active.length === 0 ? (
        <p className="mt-4 text-sm text-mute">
          Brak sesji w wybranym zakresie. Przypisz plan z miejscem treningu albo dodaj własny
          trening, a statystyki pojawią się tutaj.
        </p>
      ) : (
        <div className="mt-4 grid gap-3 sm:grid-cols-2">
          {active.map((row) => {
            const color = locationColor(row.location_type);
            return (
              <div key={row.location_type} className="rounded-2xl border border-line bg-raised p-4">
                <p className="flex items-center gap-2 font-semibold">
                  <span
                    aria-hidden
                    className="h-2.5 w-2.5 rounded-full"
                    style={{ backgroundColor: color.dot }}
                  />
                  {row.location_label}
                </p>
                <dl className="mt-3 grid grid-cols-2 gap-2 text-sm">
                  <div>
                    <dt className="text-faint">Sesje wykonane</dt>
                    <dd className="text-lg font-semibold">
                      {row.completed_sessions}/{row.planned_sessions}
                      <span className="ml-1 text-sm text-mute">({row.completion_percent}%)</span>
                    </dd>
                  </div>
                  <div>
                    <dt className="text-faint">Obecność</dt>
                    <dd className="text-lg font-semibold">
                      {row.attendance_marked > 0
                        ? `${row.attendance_present}/${row.attendance_marked} (${row.attendance_percent}%)`
                        : "—"}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-faint">Objętość</dt>
                    <dd className="text-lg font-semibold">
                      {row.volume_kg.toLocaleString("pl-PL")} kg
                    </dd>
                  </div>
                  <div>
                    <dt className="text-faint">Wpisy / powtórzenia</dt>
                    <dd className="text-lg font-semibold">
                      {row.log_entries} / {row.total_reps}
                    </dd>
                  </div>
                </dl>
              </div>
            );
          })}
        </div>
      )}
    </Card>
  );
}

/** Kalendarz tygodnia sesji: kolory miejsca, filtry miejsca i typu. */
export function SessionsCalendarCard({ athletes }: { athletes?: Athlete[] }) {
  const [weekStart, setWeekStart] = useState(() => mondayOf(todayIso()));
  const [athleteId, setAthleteId] = useState("");
  const [locationFilter, setLocationFilter] = useState("");
  const [typeFilter, setTypeFilter] = useState("");
  const [rows, setRows] = useState<SessionRow[] | null>(null);

  useEffect(() => {
    let live = true;
    const query = new URLSearchParams({
      from: weekStart,
      to: shiftDate(weekStart, 6),
    });
    if (athleteId) query.set("athlete_id", athleteId);
    api<{ sessions: SessionRow[] }>(`/sessions?${query}`)
      .then((data) => {
        if (live) setRows(data.sessions);
      })
      .catch(() => {
        if (live) setRows([]);
      });
    return () => {
      live = false;
    };
  }, [weekStart, athleteId]);

  const visible = filterSessions((rows ?? []).filter((row) => row.source !== "athlete"), locationFilter, typeFilter);
  const days = Array.from({ length: 7 }, (_, index) => shiftDate(weekStart, index));
  return (
    <Card className="min-w-0 overflow-hidden">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold">Kalendarz sesji — {weekLabel(weekStart)}</h2>
          <p className="mt-1 text-sm text-mute">
            Kolor oznacza miejsce treningu: czerwień klub, błękit siłownia publiczna, bursztyn dom,
            fiolet inne miejsce.
          </p>
        </div>
        <div className="flex gap-2">
          <Button tone="line" onClick={() => setWeekStart(shiftDate(weekStart, -7))}>
            ← Tydzień
          </Button>
          <Button tone="line" onClick={() => setWeekStart(mondayOf(todayIso()))}>
            Ten tydzień
          </Button>
          <Button tone="line" onClick={() => setWeekStart(shiftDate(weekStart, 7))}>
            Tydzień →
          </Button>
        </div>
      </div>
      <div className="mt-4 grid gap-3 sm:grid-cols-3">
        {athletes ? (
          <Field label="Zawodnik">
            <select
              className={fieldClass}
              value={athleteId}
              onChange={(e) => setAthleteId(e.target.value)}
            >
              <option value="">Wszyscy moi zawodnicy</option>
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                </option>
              ))}
            </select>
          </Field>
        ) : null}
        <Field label="Miejsce">
          <select
            className={fieldClass}
            value={locationFilter}
            onChange={(e) => setLocationFilter(e.target.value)}
          >
            <option value="">Wszystkie miejsca</option>
            {LOCATION_TYPES.map((type) => (
              <option key={type} value={type}>
                {LOCATION_LABELS[type]}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Typ sesji">
          <select
            className={fieldClass}
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
          >
            <option value="">Wszystkie typy</option>
            {SESSION_TYPES.map((type) => (
              <option key={type} value={type}>
                {SESSION_TYPE_LABELS[type]}
              </option>
            ))}
          </select>
        </Field>
      </div>
      <div className="mt-4 grid min-w-0 grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4 xl:grid-cols-7">
        {days.map((date) => {
          const daySessions = visible.filter((row) => row.date.slice(0, 10) === date);
          const isToday = date === todayIso();
          return (
            <div
              key={date}
              className={`min-h-28 min-w-0 overflow-hidden rounded-2xl border p-2.5 ${isToday ? "border-accent bg-raised" : "border-line"}`}
            >
              <p className="text-xs font-semibold tracking-wide text-faint uppercase">
                {weekdayPl(date)} {date.slice(8, 10)}.{date.slice(5, 7)}
              </p>
              <div className="mt-2 grid min-w-0 gap-1.5">
                {daySessions.length === 0 ? (
                  <p className="text-xs text-faint">Brak zajęć</p>
                ) : (
                  daySessions.map((row) => {
                    const color = locationColor(row.location_type);
                    return (
                      <div
                        key={row.assignment_id}
                        className="min-w-0 overflow-hidden rounded-xl border border-line bg-card p-2"
                        style={{ borderLeft: `4px solid ${color.dot}` }}
                      >
                        <p className="truncate text-xs font-semibold" title={row.plan_name}>{row.plan_name}</p>
                        <p className="truncate text-[11px] text-mute" title={row.display_name}>{row.display_name}</p>
                        <p className="text-[11px] break-words text-mute">
                          {locationLabel(row.location_type)}
                          {row.starts_at_time ? ` · ${row.starts_at_time}` : ""}
                          {row.has_log ? " · wykonana" : ""}
                          {row.confirmation_status === "pending" ? " · do potwierdzenia" : ""}
                        </p>
                      </div>
                    );
                  })
                )}
              </div>
            </div>
          );
        })}
      </div>
    </Card>
  );
}
