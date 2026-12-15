"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { LineChart } from "@/components/charts";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg, todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";
import { lifts, t } from "@/lib/i18n/pl";
import type { AchievementView, Note, Progress, RankRow, RecordsView, WorkoutLog } from "@/lib/types";

export function HistoryScreen() {
  const [logs, setLogs] = useState<WorkoutLog[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<WorkoutLog[]>("/logs")
      .then(setLogs)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!logs) return <Pending />;
  return (
    <div>
      <PageTitle title={t.history} />
      <div className="grid gap-3">
        {logs.length === 0 ? <Empty /> : null}
        {logs.map((log) => (
          <Link key={log.id} href={`/history/${log.id}`} className="rounded-2xl border border-line bg-card p-5">
            <p className="text-xl font-semibold">{log.date}</p>
            <p className="text-mute">
              {log.sets.length} serii
              {log.wellbeing ? ` · samopoczucie ${log.wellbeing}` : ""}
            </p>
          </Link>
        ))}
      </div>
    </div>
  );
}

export function LogScreen({ id }: { id: string }) {
  const [log, setLog] = useState<WorkoutLog | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<WorkoutLog>(`/logs/${id}`)
      .then(setLog)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id]);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!log) return <Pending />;
  return (
    <div>
      <PageTitle title={log.date} hint={log.notes} />
      <div className="grid gap-3">
        {log.sets.map((set) => (
          <Card key={set.id}>
            <p className="text-lg font-semibold">{set.exercise_name}</p>
            <p className="text-mute">
              {set.skipped
                ? t.skip
                : `${set.set_index}. ${set.reps} × ${formatKg(set.weight_kg)} kg${set.rpe ? ` · RPE ${set.rpe}` : ""}`}
            </p>
          </Card>
        ))}
      </div>
    </div>
  );
}

export function RecordsScreen() {
  const [data, setData] = useState<RecordsView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [kg, setKg] = useState("");
  const [lift, setLift] = useState("snatch");
  const [body, setBody] = useState("");
  const [kgError, setKgError] = useState<string | null>(null);
  const [bodyError, setBodyError] = useState<string | null>(null);
  const feedback = useFeedback();

  function reload() {
    return api<RecordsView>("/records").then(setData);
  }

  useEffect(() => {
    reload().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function addRecord(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const parsed = parseKg(kg, "Rekord", 0.5, 500);
    if ("error" in parsed) {
      setKgError(parsed.error);
      return;
    }
    setKgError(null);
    try {
      await api("/records", {
        method: "POST",
        body: JSON.stringify({ lift, weight_kg: parsed.value, achieved_on: todayIso() }),
      });
      setKg("");
      setInfo(t.saved);
      feedback.toast(t.saved);
      await reload();
    } catch (err) {
      setKgError(err instanceof Error ? err.message : t.error);
    }
  }

  async function addBody(event: FormEvent) {
    event.preventDefault();
    setError(null);
    const parsed = parseKg(body, "Masa ciała", 20, 300);
    if ("error" in parsed) {
      setBodyError(parsed.error);
      return;
    }
    setBodyError(null);
    try {
      await api("/body-weight", {
        method: "POST",
        body: JSON.stringify({ weight_kg: parsed.value, recorded_on: todayIso() }),
      });
      setBody("");
      setInfo(t.saved);
      feedback.toast(t.saved);
      await reload();
    } catch (err) {
      setBodyError(err instanceof Error ? err.message : t.error);
    }
  }

  async function removeRecord(id: string) {
    const ok = await feedback.confirm("Zarchiwizować ten rekord?");
    if (!ok) return;
    await api(`/records/${id}`, { method: "DELETE" });
    feedback.toast(t.removed, () => void api(`/records/${id}/restore`, { method: "POST" }).then(() => reload()));
    await reload();
  }

  if (!data && !error) return <Pending />;
  const current = data?.current;
  const cards = ["snatch", "clean_and_jerk", "total", "back_squat", "front_squat", "deadlift"] as const;
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.records} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <div className="grid gap-3 sm:grid-cols-3">
        {cards.map((key) => (
          <Card key={key}>
            <p className="text-xs font-semibold tracking-wide text-faint uppercase">{lifts[key]}</p>
            <p className="mt-2 text-[30px] leading-none font-black">{formatKg(current?.[key] ?? null)}</p>
          </Card>
        ))}
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.bodyWeight}</p>
          <p className="mt-2 text-[30px] leading-none font-black">{formatKg(current?.body_weight_kg)}</p>
        </Card>
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.sinclair}</p>
          <p className="mt-2 text-[30px] leading-none font-black">{formatKg(current?.sinclair)}</p>
        </Card>
      </div>
      <Card>
        <form onSubmit={addBody} className="flex flex-wrap items-end gap-3">
          <Field label={t.bodyWeight} error={bodyError}>
            <input className={fieldClass} inputMode="decimal" value={body} onChange={(e) => setBody(e.target.value)} />
          </Field>
          <Button type="submit">{t.save}</Button>
        </form>
      </Card>
      <Card>
        <form onSubmit={addRecord} className="flex flex-wrap items-end gap-3">
          <Field label={t.records}>
            <select className={fieldClass} value={lift} onChange={(e) => setLift(e.target.value)}>
              {Object.entries(lifts)
                .filter(([key]) => key !== "total")
                .map(([key, label]) => (
                  <option key={key} value={key}>
                    {label}
                  </option>
                ))}
            </select>
          </Field>
          <Field label={t.kg} error={kgError}>
            <input className={fieldClass} inputMode="decimal" value={kg} onChange={(e) => setKg(e.target.value)} />
          </Field>
          <Button type="submit">{t.add}</Button>
        </form>
      </Card>
      <div className="grid gap-2">
        {data?.history.map((row) => (
          <div key={row.id} className="flex items-center justify-between gap-3">
            <p className="text-mute">
              {row.achieved_on} · {lifts[row.lift] ?? row.lift} · {formatKg(row.weight_kg)} kg
            </p>
            {row.lift !== "total" ? (
              <Button tone="danger" onClick={() => void removeRecord(row.id)}>
                {t.archive}
              </Button>
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}

export function ProgressScreen() {
  const [data, setData] = useState<Progress | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Progress>("/progress")
      .then(setData)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!data) return <Pending />;
  const snatch = data.records.filter((row) => row.lift === "snatch").map((row) => ({ x: row.date, y: row.kg }));
  const volume = data.sessions.map((row) => ({ x: row.date, y: row.volume_kg }));
  const body = data.body_weight.map((row) => ({ x: row.date, y: row.kg }));
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.progress} />
      <Card>
        <LineChart points={snatch} label={lifts.snatch} />
      </Card>
      <Card>
        <LineChart points={volume} label="Objętość (kg)" />
      </Card>
      <Card>
        <LineChart points={body} label={t.bodyWeight} />
      </Card>
    </div>
  );
}

export function RankingScreen() {
  const [rows, setRows] = useState<RankRow[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ rows: RankRow[] }>("/ranking")
      .then((data) => setRows(data.rows))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div>
      <PageTitle title={t.ranking} hint="Według punktów Sinclaira" />
      <div className="overflow-x-auto rounded-2xl border border-line bg-card">
        <div className="grid min-w-[36rem] grid-cols-[1.6fr_1fr_1fr_1fr] gap-2 border-b border-line px-4 py-2 text-xs font-semibold tracking-wide text-faint uppercase">
          <span>Zawodnik</span>
          <span>{lifts.snatch}</span>
          <span>{lifts.clean_and_jerk}</span>
          <span>{t.total}</span>
        </div>
        {rows.length === 0 ? <Empty /> : null}
        {rows.map((row) => (
          <div key={row.athlete_id} className="grid min-w-[36rem] grid-cols-[1.6fr_1fr_1fr_1fr] gap-2 border-b border-line px-4 py-3 text-sm last:border-b-0">
            <span className="font-semibold">
              {row.rank}. {row.display_name}
            </span>
            <span>{row.snatch == null ? "brak rekordu" : `${formatKg(row.snatch)} kg`}</span>
            <span>{row.clean_and_jerk == null ? "brak rekordu" : `${formatKg(row.clean_and_jerk)} kg`}</span>
            <span className="font-bold text-accent-text">{row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AchievementsScreen({ athleteId }: { athleteId?: string }) {
  const [rows, setRows] = useState<AchievementView[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    const path = athleteId ? `/athletes/${athleteId}/achievements` : null;
    if (!path) return;
    api<{ achievements: AchievementView[] }>(path)
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [athleteId]);
  if (!athleteId) return <Empty text="Brak profilu zawodnika." />;
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div>
      <PageTitle title={t.achievements} />
      <div className="grid gap-3 sm:grid-cols-2">
        {rows.map((row) => (
          <Card key={row.id} className={row.earned ? "" : "opacity-50"}>
            <p className="text-lg font-semibold">{row.name}</p>
            <p className="text-mute">{row.description}</p>
          </Card>
        ))}
      </div>
    </div>
  );
}

export function NotificationsScreen() {
  const [rows, setRows] = useState<Note[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ notifications: Note[] }>("/notifications")
      .then((data) => setRows(data.notifications))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  async function readAll() {
    await api("/notifications/read", { method: "POST", body: "{}" });
    setRows((current) => current?.map((row) => ({ ...row, read_at: row.read_at ?? new Date().toISOString() })) ?? null);
  }
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.notifications} />
      <Button disabled={!rows.some((row) => !row.read_at)} onClick={() => void readAll()}>
        {t.markAll}
      </Button>
      {rows.length === 0 ? <Empty /> : null}
      {rows.map((row) => (
        <Card key={row.id} className={row.read_at ? "opacity-60" : ""}>
          <p className="font-semibold">{row.title}</p>
          <p className="text-mute">{row.body}</p>
        </Card>
      ))}
    </div>
  );
}
