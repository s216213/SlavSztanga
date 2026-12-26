"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { TrainingScheduleCard } from "@/components/training-schedule";
import { PremiumDatePicker } from "@/components/date-picker";
import { Badge, Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { useFeedback } from "@/components/feedback";
import { shiftDate, todayIso } from "@/lib/format";
import { monthGrid } from "@/lib/calendar";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import { useFlags } from "@/lib/flags-context";

type Mark = {
  athlete_id: string;
  slug?: string | null;
  display_name: string;
  present: boolean | null;
  /** Nieobecność utworzona automatycznie z harmonogramu treningów. */
  auto?: boolean;
  late?: boolean;
  excused?: boolean;
  note?: string;
  training_day?: boolean;
  has_plan?: boolean;
};

type AttendanceStatus = "present" | "late" | "absent" | "excused" | "unmarked";

function statusOf(mark: Mark): AttendanceStatus | null {
  if (mark.present == null) return null;
  if (mark.present && mark.late) return "late";
  if (mark.present) return "present";
  if (mark.excused) return "excused";
  return "absent";
}

type AttendanceMarkRow = {
  date: string;
  present: boolean;
  auto?: boolean;
  late: boolean;
  excused: boolean;
  note?: string;
};

type AttendanceSummary = {
  total: number;
  present: number;
  absent: number;
  late: number;
  excused: number;
  rate_percent: number;
  streak: number;
  last_present: string | null;
};

/**
 * Kalendarz obecności zawodnika: siatka miesiąca, seria i statystyki.
 * Bez athleteId czyta /attendance/me (własna obecność), z athleteId —
 * obecność zawodnika w karcie trenera.
 */
export function AthleteAttendanceCalendar({ athleteId }: { athleteId?: string }) {
  const [marks, setMarks] = useState<AttendanceMarkRow[] | null>(null);
  const [summary, setSummary] = useState<AttendanceSummary | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [month, setMonth] = useState(() => {
    const now = new Date();
    return { year: now.getFullYear(), month: now.getMonth() };
  });

  useEffect(() => {
    let live = true;
    const url = athleteId ? `/attendance?athlete_id=${athleteId}` : "/attendance/me";
    api<{ marks: AttendanceMarkRow[]; summary: AttendanceSummary }>(url)
      .then((data) => {
        if (!live) return;
        setMarks(data.marks);
        setSummary(data.summary);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [athleteId]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!marks || !summary) return <Pending />;

  const byDay = new Map(marks.map((mark) => [mark.date.slice(0, 10), mark]));
  const monthLabel = new Date(month.year, month.month, 1).toLocaleDateString("pl-PL", {
    month: "long",
    year: "numeric",
  });
  const today = todayIso();

  function markMeta(mark: AttendanceMarkRow | undefined) {
    if (!mark) return null;
    if (mark.present && mark.late) return { label: "Spóźnienie", className: "bg-warn/25 text-warn border-warn/40" };
    if (mark.present) return { label: "Obecny", className: "bg-good/20 text-good border-good/40" };
    if (mark.excused) return { label: "Usprawiedliwiony", className: "bg-info/20 text-info border-info/40" };
    return {
      label: mark.auto ? "Nieobecny · auto" : "Nieobecny",
      className: "bg-danger/20 text-danger border-danger/40",
    };
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Frekwencja</p>
          <p className="mt-1 text-3xl font-black text-accent-text">{summary.rate_percent.toFixed(0)}%</p>
          <p className="text-sm text-mute">
            {summary.present}/{summary.total} treningów
          </p>
        </Card>
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Seria obecności</p>
          <p className="mt-1 text-3xl font-black">{summary.streak}</p>
          <p className="text-sm text-mute">
            {summary.last_present ? `Ostatnio obecny: ${summary.last_present}` : "Brak obecności w historii"}
          </p>
        </Card>
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Spóźnienia</p>
          <p className="mt-1 text-3xl font-black">{summary.late}</p>
          <p className="text-sm text-mute">z {summary.present} obecności</p>
        </Card>
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Nieobecności</p>
          <p className="mt-1 text-3xl font-black">{summary.absent}</p>
          <p className="text-sm text-mute">usprawiedliwione: {summary.excused}</p>
        </Card>
      </div>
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
                const now = new Date();
                setMonth({ year: now.getFullYear(), month: now.getMonth() });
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
        {marks.length === 0 ? (
          <Empty
            className="mt-4"
            title="Brak oznaczeń obecności"
            text={
              athleteId
                ? "Trener nie oznaczył jeszcze obecności tego zawodnika. Oznacz ją w zakładce Obecność."
                : "Trener nie oznaczył jeszcze Twojej obecności. Pojawi się tutaj po pierwszym treningu."
            }
            href={athleteId ? "/attendance" : "/today"}
            action={athleteId ? "Oznacz obecność" : "Przejdź do treningu"}
          />
        ) : (
          <div className="mt-3 grid grid-cols-7 gap-1 text-center text-xs text-faint">
            {["Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"].map((day) => (
              <span key={day} className="py-1 font-semibold">
                {day}
              </span>
            ))}
            {monthGrid(month.year, month.month).map((day) => {
              const mark = byDay.get(day.key);
              const meta = markMeta(mark);
              const isToday = day.key === today;
              return (
                <div
                  key={day.key}
                  title={meta ? `${day.key}: ${meta.label}${mark?.note ? ` — ${mark.note}` : ""}` : day.key}
                  className={`min-h-14 rounded-xl border p-1 text-left ${meta ? meta.className : "border-line"} ${isToday ? "ring-2 ring-accent/60" : ""} ${day.inMonth ? "" : "opacity-40"}`}
                >
                  <span className={`text-xs font-semibold ${isToday ? "text-accent-text" : ""}`}>
                    {day.dayOfMonth}
                  </span>
                  {meta ? (
                    <span className="mt-0.5 block truncate text-[11px] font-semibold">{meta.label}</span>
                  ) : null}
                </div>
              );
            })}
          </div>
        )}
        <div className="mt-3 flex flex-wrap gap-2">
          <Badge tone="good">Obecny</Badge>
          <Badge tone="warn">Spóźnienie</Badge>
          <Badge tone="danger">Nieobecny</Badge>
          <Badge tone="info">Usprawiedliwiony</Badge>
          <Badge tone="warn">auto = nieobecność z harmonogramu</Badge>
        </div>
      </Card>
    </div>
  );
}

export function AttendanceScreen() {
  const session = useSession();
  if (session.mode === "athlete") {
    return (
      <div className="flex flex-col gap-4">
        <PageTitle
          title={t.attendance}
          hint="Twój kalendarz obecności: seria, frekwencja i oznaczenia trenera."
        />
        <AthleteAttendanceCalendar />
      </div>
    );
  }
  return <CoachAttendanceScreen />;
}

function CoachAttendanceScreen() {
  const { flags } = useFlags();
  const feedback = useFeedback();
  const [date, setDate] = useState(todayIso());
  const [marks, setMarks] = useState<Mark[] | null>(null);
  const [week, setWeek] = useState<{ present: number; total: number } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    api<{ marks: Mark[] }>(`/attendance?date=${date}`)
      .then((data) => {
        if (live) setMarks(data.marks);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [date]);

  useEffect(() => {
    let live = true;
    const days = [0, -1, -2, -3, -4, -5, -6].map((offset) => shiftDate(todayIso(), offset));
    Promise.all(days.map((day) => api<{ marks: Mark[] }>(`/attendance?date=${day}`)))
      .then((rows) => {
        if (!live) return;
        const all = rows.flatMap((row) => row.marks).filter((mark) => mark.present != null);
        setWeek({
          present: all.filter((mark) => mark.present).length,
          total: all.length,
        });
      })
      .catch(() => {
        if (live) setWeek(null);
      });
    return () => {
      live = false;
    };
  }, [date]);

  function setStatus(id: string, status: AttendanceStatus) {
    setMarks(
      (rows) =>
        rows?.map((row) => {
          if (row.athlete_id !== id) return row;
          if (status === "unmarked") return { ...row, present: null, late: false, excused: false, auto: false };
          if (status === "present") return { ...row, present: true, late: false, excused: false, auto: false };
          if (status === "late") return { ...row, present: true, late: true, excused: false, auto: false };
          if (status === "excused") return { ...row, present: false, late: false, excused: true, auto: false };
          return { ...row, present: false, late: false, excused: false, auto: false };
        }) ?? null,
    );
  }

  async function save() {
    if (!marks) return;
    setError(null);
    try {
      await api("/attendance", {
        method: "PUT",
        body: JSON.stringify({
          date,
          marks: marks
            .map((mark) => ({
              athlete_id: mark.athlete_id,
              present: mark.present,
              late: Boolean(mark.late),
              excused: Boolean(mark.excused),
              note: mark.note ?? "",
            })),
        }),
      });
      setInfo(t.saved);
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  const counts = {
    present: marks?.filter((mark) => statusOf(mark) === "present").length ?? 0,
    late: marks?.filter((mark) => statusOf(mark) === "late").length ?? 0,
    absent: marks?.filter((mark) => statusOf(mark) === "absent").length ?? 0,
    excused: marks?.filter((mark) => statusOf(mark) === "excused").length ?? 0,
    unmarked: marks?.filter((mark) => statusOf(mark) === null).length ?? 0,
  };

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.attendance} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label={t.date}>
        <PremiumDatePicker
          value={date}
          onChange={(value) => {
            setDate(value);
            setMarks(null);
            setInfo(null);
          }}
        />
      </Field>
      {week && week.total > 0 ? (
        <p className="text-sm text-mute">
          Zespół, ostatnie 7 dni: {week.present}/{week.total} obecności
          ({Math.round((week.present / week.total) * 100)}%).
        </p>
      ) : null}
      {marks && marks.length > 0 ? (
        <Button
          tone="line"
          onClick={() =>
            setMarks((rows) =>
              rows?.map((row) => ({ ...row, present: true, late: false, excused: false, auto: false })) ?? null,
            )
          }
        >
          Wszyscy obecni
        </Button>
      ) : null}
      {marks ? (
        <div className="flex flex-wrap gap-2">
          <Badge tone="good">{t.present}: {counts.present}</Badge>
          <Badge tone="warn">{t.late}: {counts.late}</Badge>
          <Badge tone="danger">{t.absent}: {counts.absent}</Badge>
          <Badge tone="info">{t.excused}: {counts.excused}</Badge>
          <Badge>Nieoznaczona: {counts.unmarked}</Badge>
          {marks.some((mark) => mark.auto && statusOf(mark) === "absent") ? (
            <Badge tone="warn">
              auto: {marks.filter((mark) => mark.auto && statusOf(mark) === "absent").length}
            </Badge>
          ) : null}
        </div>
      ) : (
        <Pending />
      )}
      {marks?.length === 0 ? <Empty title={t.noTraining} text="Na ten dzień nie ma zawodników do odhaczenia. Sprawdź inną datę albo przypisz plan." href="/plans" action="Przejdź do planów" /> : null}
      <div className="grid gap-3 lg:grid-cols-2">
      {marks?.map((mark) => {
        const status = statusOf(mark);
        return (
          <Card key={mark.athlete_id}>
            <div className="mb-3 flex flex-wrap items-center gap-2">
              <Initials name={mark.display_name} />
              <div className="min-w-0 flex-1">
                <p className="flex flex-wrap items-center gap-2 text-lg font-semibold">
                  <Link href={athleteHref(mark.slug, mark.athlete_id)} className="underline-offset-2 hover:underline">
                    {mark.display_name}
                  </Link>
                  {mark.auto && status === "absent" ? <Badge tone="warn">auto</Badge> : null}
                </p>
                {mark.auto && status === "absent" ? (
                  <p className="text-sm text-mute">
                    Nieobecność automatyczna z harmonogramu — zmień status poniżej, jeśli zawodnik był.
                  </p>
                ) : mark.present == null ? (
                  <p className="text-sm text-mute">{mark.training_day === false && mark.has_plan !== true ? "Nieoznaczona — nie było treningu" : "Nieoznaczona"}</p>
                ) : null}
              </div>
            </div>
            <div className="grid grid-cols-2 gap-2 sm:flex sm:flex-wrap">
              <Button tone={status === "present" ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "present")}>
                {t.present}
              </Button>
              <Button tone={status === "late" ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "late")}>
                {t.late}
              </Button>
              <Button tone={status === "absent" ? "danger" : "line"} onClick={() => setStatus(mark.athlete_id, "absent")}>
                {t.absent}
              </Button>
              <Button tone={status === "excused" ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "excused")}>
                {t.excused}
              </Button>
              <Button tone={status === null ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "unmarked")}>
                Nieoznaczona
              </Button>
            </div>
          </Card>
        );
      })}
      </div>
      <Button onClick={() => void save()}>{t.save}</Button>
      {flags.auto_absence ? <TrainingScheduleCard /> : null}
    </div>
  );
}
