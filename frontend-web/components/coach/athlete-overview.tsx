"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AnimatedNumber, AttendanceHeatmap, Medal } from "@/components/premium";
import { LineChart } from "@/components/charts";
import { Badge, Banner, Card, Icon } from "@/components/ui";
import { api } from "@/lib/api";
import { useFlags } from "@/lib/flags-context";
import { formatKg } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import type { RecordsView, WorkoutLog } from "@/lib/types";
import { AthleteAttendanceCalendar } from "./attendance";

type AthleteForm = {
  current: { snatch: number | null; clean_and_jerk: number | null; total: number | null; body_weight_kg: number | null; sinclair: number | null };
  trend: { month: string; total: number | null; sinclair: number | null }[];
  recent_prs: { lift: string; weight_kg: number; achieved_on: string }[];
  attendance: {
    summary: { total: number; present: number; rate_percent: number; streak: number };
    heatmap: { date: string; present: boolean; late: boolean; excused: boolean }[];
  };
};

function AthleteFormCard({ id }: { id: string }) {
  const [form, setForm] = useState<AthleteForm | null>(null);
  useEffect(() => {
    api<AthleteForm>(`/athletes/${id}/form`).then(setForm).catch(() => setForm(null));
  }, [id]);
  if (!form) return null;
  const trendPoints = form.trend
    .filter((point) => point.total != null)
    .map((point) => ({ x: point.month, y: point.total as number }));
  return (
    <Card className="rounded-[24px] p-4 sm:p-6 lg:col-span-2">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Forma · {t.sinclair}</p>
          <p className="text-5xl font-black tracking-tight text-accent-text">
            <AnimatedNumber value={form.current.sinclair} decimals={1} />
          </p>
          <p className="mt-1 text-sm text-mute">
            Dwubój {formatKg(form.current.total)} kg · rwanie {formatKg(form.current.snatch)} · podrzut {formatKg(form.current.clean_and_jerk)}
            {form.current.body_weight_kg ? ` · masa ${formatKg(form.current.body_weight_kg)} kg` : ""}
          </p>
        </div>
        <div className="text-right">
          <p className="text-2xl font-black">{form.attendance.summary.rate_percent.toFixed(0)}%</p>
          <p className="text-xs text-mute">frekwencja ({form.attendance.summary.present}/{form.attendance.summary.total}) · seria {form.attendance.summary.streak}</p>
        </div>
      </div>
      <div className="mt-4 grid gap-5 lg:grid-cols-2">
        <LineChart points={trendPoints} label="Trend dwuboju — 6 miesięcy" />
        <div>
          <p className="mb-2 font-semibold">Frekwencja — 26 tygodni</p>
          <AttendanceHeatmap marks={form.attendance.heatmap} />
        </div>
      </div>
      {form.recent_prs.length ? (
        <div className="mt-4">
          <p className="mb-2 font-semibold">Ostatnie rekordy</p>
          <ul className="flex flex-wrap gap-2">
            {form.recent_prs.map((pr, index) => (
              <li key={`${pr.lift}-${pr.achieved_on}-${index}`} className="flex items-center gap-2 rounded-xl border border-line px-3 py-2 text-sm">
                <Medal place={index + 1} />
                <span className="font-semibold">{lifts[pr.lift as keyof typeof lifts] ?? pr.lift}</span>
                <span>{formatKg(pr.weight_kg)} kg</span>
                <span className="text-faint">{pr.achieved_on}</span>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </Card>
  );
}

export function AthleteOverview({ id, records }: { id: string; records: RecordsView | null }) {
  const { flags } = useFlags();
  const [preview, setPreview] = useState<{
    today: { plan: string | null; exercises: string[]; visible: boolean };
    tomorrow: { plan: string | null; exercises: string[]; visible: boolean };
  } | null>(null);
  const [logs, setLogs] = useState<WorkoutLog[]>([]);
  const [present, setPresent] = useState<number | null>(null);
  const [marks, setMarks] = useState<number | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    api<{ today: { plan: string | null; exercises: string[]; visible: boolean }; tomorrow: { plan: string | null; exercises: string[]; visible: boolean } }>(
      `/athletes/${id}/plan-preview`,
    )
      .then(setPreview)
      .catch((err: unknown) => setLoadError(err instanceof Error ? err.message : t.error));
    api<WorkoutLog[]>(`/logs?athlete_id=${id}`)
      .then(setLogs)
      .catch((err: unknown) => setLoadError(err instanceof Error ? err.message : t.error));
    api<{ marks: { present: boolean }[] }>(`/attendance?athlete_id=${id}`)
      .then((data) => {
        setMarks(data.marks.length);
        setPresent(data.marks.filter((mark) => mark.present).length);
      })
      .catch(() => {
        setMarks(null);
        setPresent(null);
      });
  }, [id]);

  const comment = logs.find((log) => log.comments && log.comments.length > 0)?.comments?.at(-1);

  return (
    <div className="grid gap-3 lg:grid-cols-2">
      <AthleteFormCard id={id} />
      {loadError ? (
        <div className="lg:col-span-2">
          <Banner kind="error">Nie udało się wczytać podglądu: {loadError}</Banner>
        </div>
      ) : null}
      <Card className="rounded-[24px] border-accent/25 p-4 sm:p-5">
        <p className="flex items-center gap-2 text-xs font-black tracking-[0.18em] text-accent-text uppercase">
          <Icon name="today" /> Dziś
        </p>
        <p className="mt-1 font-semibold">{preview?.today.plan ?? "Brak planu"}</p>
        <p className="text-sm text-mute">{preview?.today.exercises.join(" · ") || "Zawodnik nie zobaczy tu ćwiczeń."}</p>
      </Card>
      <Card className="rounded-[24px] p-4 sm:p-5">
        <p className="flex items-center gap-2 text-xs font-black tracking-[0.18em] text-mute uppercase">
          <Icon name="today" /> Jutro
        </p>
        <p className="mt-1 font-semibold">{preview?.tomorrow.plan ?? "Brak planu"}</p>
        <p className="text-sm text-mute">
          {preview?.tomorrow.visible ? "Widoczne" : `Ukryte do ${flags.plan_tomorrow_hour}:00`}
          {preview?.tomorrow.exercises.length ? ` · ${preview.tomorrow.exercises.join(" · ")}` : ""}
        </p>
      </Card>
      <Card className="rounded-[24px] p-4 sm:p-5">
        <p className="flex items-center gap-2 text-xs font-black tracking-[0.18em] text-mute uppercase">
          <Icon name="records" /> {t.sinclair}
        </p>
        <p className="mt-1 text-3xl font-black">{formatKg(records?.current.sinclair)}</p>
        <p className="text-sm text-mute">
          {lifts.snatch}: {formatKg(records?.current.snatch)} kg · {lifts.clean_and_jerk}:{" "}
          {formatKg(records?.current.clean_and_jerk)} kg · {lifts.total}: {formatKg(records?.current.total)} kg
        </p>
        <p className="text-sm text-mute">
          {t.bodyWeight}: {formatKg(records?.current.body_weight_kg)} kg
        </p>
      </Card>
      <Card className="rounded-[24px] p-4 sm:p-5">
        <p className="flex items-center gap-2 text-xs font-black tracking-[0.18em] text-mute uppercase">
          <Icon name="attendance" /> {t.attendance}
        </p>
        <p className="mt-1 text-3xl font-black">{present == null || marks == null ? "—" : `${present}/${marks}`}</p>
        <p className="text-sm text-mute">{comment ? `Ostatni komentarz: ${comment.body}` : "Brak komentarza trenera."}</p>
      </Card>
      <Card className="rounded-[24px] p-4 sm:p-5 lg:col-span-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="flex items-center gap-2 font-bold">
            <span className="text-accent-text"><Icon name="history" /></span>
            Ostatnie treningi
          </h3>
          <Link
            href={`/history?athlete=${id}`}
            className="inline-flex min-h-11 items-center gap-1.5 text-sm font-bold text-accent-text hover:underline"
          >
            Pełna historia <Icon name="arrowRight" />
          </Link>
        </div>
        {logs.length === 0 ? (
          <p className="mt-2 text-sm text-mute">Brak wpisów treningowych w dzienniku.</p>
        ) : (
          <ul className="mt-3 divide-y divide-line/70 overflow-hidden rounded-2xl border border-line bg-ink/40">
            {logs.slice(0, 5).map((log) => (
              <li key={log.id}>
                <Link
                  href={`/history/${log.id}`}
                  className="flex flex-wrap items-center gap-x-3 gap-y-1 px-3.5 py-3 transition hover:bg-raised/60"
                >
                  <span className="font-bold tabular-nums">{log.date}</span>
                  <span className="min-w-0 flex-1 truncate text-sm text-mute">
                    {log.title || log.notes || "Trening"}
                  </span>
                  {log.wellbeing ? <Badge tone="info">Samopoczucie {log.wellbeing}/5</Badge> : null}
                  <span className="text-xs text-faint">{log.sets.length} serii</span>
                  <span aria-hidden className="text-faint"><Icon name="arrowRight" /></span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </Card>
      <div className="lg:col-span-2">
        <h3 className="mb-3 text-lg font-bold tracking-[-0.01em]">Kalendarz obecności zawodnika</h3>
        <AthleteAttendanceCalendar athleteId={id} />
      </div>
    </div>
  );
}
