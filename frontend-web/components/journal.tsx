"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { LineChart } from "@/components/charts";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg, todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";
import { lifts, t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { AchievementView, LogSet, Note, Progress, RankRow, RecordsView, WorkoutLog } from "@/lib/types";

function noteHref(kind: string) {
  if (kind === "plan" || kind === "plan_tomorrow" || kind === "reminder" || kind === "test") return "/today";
  if (kind === "comment") return "/history";
  if (kind === "achievement") return "/achievements";
  return "/notifications";
}

function useAthleteQuery() {
  const params = useSearchParams();
  const id = params.get("athlete");
  return id ? `athlete_id=${id}` : "";
}

export function HistoryScreen() {
  const query = useAthleteQuery();
  const [logs, setLogs] = useState<WorkoutLog[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<WorkoutLog[]>(`/logs${query ? `?${query}` : ""}`)
      .then(setLogs)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [query]);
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
              {log.sets.filter((set) => !set.skipped).length} serii
              {log.wellbeing ? ` · samopoczucie ${log.wellbeing}` : ""}
            </p>
            {log.comments?.length ? <p className="mt-2 text-sm">Komentarz: {log.comments[log.comments.length - 1]?.body}</p> : null}
          </Link>
        ))}
      </div>
    </div>
  );
}

function groupSets(sets: LogSet[]) {
  const groups: { name: string; sets: LogSet[] }[] = [];
  for (const set of sets) {
    const last = groups[groups.length - 1];
    if (last && last.name === set.exercise_name) last.sets.push(set);
    else groups.push({ name: set.exercise_name, sets: [set] });
  }
  return groups;
}

export function LogScreen({ id }: { id: string }) {
  const session = useSession();
  const [log, setLog] = useState<WorkoutLog | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [comment, setComment] = useState("");
  const [commentError, setCommentError] = useState<string | null>(null);
  const staff = session.modes.includes("coach") || session.modes.includes("admin");
  useEffect(() => {
    api<WorkoutLog>(`/logs/${id}`)
      .then(setLog)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id]);

  async function sendComment(event: FormEvent) {
    event.preventDefault();
    setCommentError(null);
    try {
      await api(`/logs/${id}/comments`, { method: "POST", body: JSON.stringify({ body: comment }) });
      setComment("");
      const fresh = await api<WorkoutLog>(`/logs/${id}`);
      setLog(fresh);
    } catch (err) {
      setCommentError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!log) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={log.date} hint={log.notes} />
      <div className="grid gap-3">
        {groupSets(log.sets).map((group) => (
          <Card key={`${group.name}-${group.sets[0]?.id}`}>
            <p className="text-lg font-semibold">{group.name}</p>
            {group.sets.map((set) => (
              <p key={set.id} className="text-mute">
                {set.skipped
                  ? `${set.set_index}. ${t.skip}`
                  : `${set.set_index}. ${set.reps} × ${formatKg(set.weight_kg)} kg${set.rpe ? ` · RPE ${set.rpe}` : ""}${set.success === false ? " · nieudana" : ""}`}
              </p>
            ))}
          </Card>
        ))}
      </div>
      <Card>
        <h2 className="mb-2 text-lg font-semibold">Komentarz trenera</h2>
        {(log.comments ?? []).length === 0 ? <p className="text-mute">Brak komentarza.</p> : null}
        {(log.comments ?? []).map((row) => (
          <p key={row.id} className="mt-2 text-sm">
            <span className="font-semibold">{row.author_name}</span>
            <span className="text-mute"> · {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}</span>
            <br />
            {row.body}
          </p>
        ))}
        {staff ? (
          <form onSubmit={sendComment} className="mt-3 flex flex-col gap-3">
            <Field label="Nowy komentarz" error={commentError}>
              <textarea className={fieldClass} value={comment} onChange={(e) => setComment(e.target.value)} />
            </Field>
            <Button type="submit">Wyślij</Button>
          </form>
        ) : null}
      </Card>
    </div>
  );
}

export function RecordsScreen() {
  const query = useAthleteQuery();
  const [data, setData] = useState<RecordsView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [kg, setKg] = useState("");
  const [achievedOn, setAchievedOn] = useState(todayIso());
  const [weights, setWeights] = useState<{ recorded_on: string; weight_kg: number }[]>([]);
  const [editId, setEditId] = useState<string | null>(null);
  const [editKg, setEditKg] = useState("");
  const [editDate, setEditDate] = useState("");
  const [lift, setLift] = useState("snatch");
  const [body, setBody] = useState("");
  const [kgError, setKgError] = useState<string | null>(null);
  const [bodyError, setBodyError] = useState<string | null>(null);
  const feedback = useFeedback();

  const reload = useCallback(() => {
    const suffix = query ? `?${query}` : "";
    return Promise.all([
      api<RecordsView>(`/records${suffix}`),
      api<{ entries: { recorded_on: string; weight_kg: number }[] }>(`/body-weight${suffix}`),
    ]).then(([records, weight]) => {
      setData(records);
      setWeights(weight.entries);
    });
  }, [query]);

  useEffect(() => {
    reload().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [reload]);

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
        body: JSON.stringify({ lift, weight_kg: parsed.value, achieved_on: achievedOn }),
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
          <p className="mt-2 text-[30px] leading-none font-black">{current?.sinclair == null ? "—" : formatKg(current.sinclair)}</p>
          {current?.sinclair == null ? (
            <p className="mt-2 text-sm text-mute">
              {!current?.body_weight_kg ? "Wpisz masę ciała poniżej. " : ""}
              {!current?.sex ? "Brakuje płci w profilu. " : ""}
              {current?.snatch == null || current?.clean_and_jerk == null ? "Potrzebny rwanie i podrzut." : ""}
            </p>
          ) : null}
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
          <Field label={t.date}>
            <input className={fieldClass} type="date" value={achievedOn} onChange={(e) => setAchievedOn(e.target.value)} />
          </Field>
          <Field label={t.kg} error={kgError}>
            <input className={fieldClass} inputMode="decimal" value={kg} onChange={(e) => setKg(e.target.value)} />
          </Field>
          <Button type="submit">{t.add}</Button>
        </form>
      </Card>
      <Card>
        <h2 className="mb-2 text-lg font-semibold">Historia masy</h2>
        {weights.length === 0 ? <p className="text-mute">Brak wpisów masy ciała.</p> : null}
        {weights.map((row) => (
          <p key={row.recorded_on} className="text-sm text-mute">
            {row.recorded_on} · {formatKg(row.weight_kg)} kg
          </p>
        ))}
      </Card>
      <div className="grid gap-2">
        {data?.history.map((row) => (
          <div key={row.id} className="flex flex-wrap items-center justify-between gap-3">
            {editId === row.id ? (
              <form
                className="flex flex-wrap items-end gap-2"
                onSubmit={(event) => {
                  event.preventDefault();
                  const parsed = parseKg(editKg, "Rekord", 0.5, 500);
                  if ("error" in parsed) {
                    setKgError(parsed.error);
                    return;
                  }
                  void api(`/records/${row.id}`, {
                    method: "PATCH",
                    body: JSON.stringify({ weight_kg: parsed.value, achieved_on: editDate }),
                  }).then(() => {
                    setEditId(null);
                    feedback.toast(t.saved);
                    return reload();
                  });
                }}
              >
                <input className={fieldClass} type="date" value={editDate} onChange={(e) => setEditDate(e.target.value)} />
                <input className={fieldClass} inputMode="decimal" value={editKg} onChange={(e) => setEditKg(e.target.value)} />
                <Button type="submit">{t.save}</Button>
              </form>
            ) : (
              <p className="text-mute">
                {row.achieved_on} · {lifts[row.lift] ?? row.lift} · {formatKg(row.weight_kg)} kg
              </p>
            )}
            {row.lift !== "total" ? (
              <div className="flex gap-2">
                <Button
                  tone="line"
                  onClick={() => {
                    setEditId(row.id);
                    setEditKg(String(row.weight_kg));
                    setEditDate(row.achieved_on);
                  }}
                >
                  Edytuj
                </Button>
                <Button tone="danger" onClick={() => void removeRecord(row.id)}>
                  {t.archive}
                </Button>
              </div>
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}

export function ProgressScreen() {
  const query = useAthleteQuery();
  const [data, setData] = useState<Progress | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Progress>(`/progress${query ? `?${query}` : ""}`)
      .then(setData)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [query]);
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
        <div className="grid min-w-[44rem] grid-cols-[1.6fr_1fr_1fr_1fr_1fr] gap-2 border-b border-line px-4 py-2 text-xs font-semibold tracking-wide text-faint uppercase">
          <span>Zawodnik</span>
          <span>{lifts.snatch}</span>
          <span>{lifts.clean_and_jerk}</span>
          <span>{t.total}</span>
          <span>{t.sinclair}</span>
        </div>
        {rows.length === 0 ? <Empty /> : null}
        {rows.map((row) => (
          <div key={row.athlete_id} className="grid min-w-[44rem] grid-cols-[1.6fr_1fr_1fr_1fr_1fr] gap-2 border-b border-line px-4 py-3 text-sm last:border-b-0">
            <span className="font-semibold">
              {row.rank}. {row.display_name}
            </span>
            <span>{row.snatch == null ? "brak rekordu" : `${formatKg(row.snatch)} kg`}</span>
            <span>{row.clean_and_jerk == null ? "brak rekordu" : `${formatKg(row.clean_and_jerk)} kg`}</span>
            <span className="font-bold text-accent-text">{row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`}</span>
            <span>{row.sinclair == null ? "—" : formatKg(row.sinclair)}</span>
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
        {rows.map((row) => {
          const target = row.target && row.target > 0 ? row.target : 1;
          const current = Math.min(row.progress ?? (row.earned ? target : 0), target);
          const width = Math.round((current / target) * 100);
          return (
            <Card key={row.id} className={row.earned ? "border-good/40" : ""}>
              <p className="text-lg font-semibold">{row.earned ? "Medal · " : ""}{row.name}</p>
              <p className="text-mute">{row.description}</p>
              <div className="mt-3 h-2 overflow-hidden rounded-full bg-line" aria-hidden>
                <div className="h-full bg-accent" style={{ width: `${width}%` }} />
              </div>
              <p className="mt-1 text-xs text-faint">
                {row.earned ? "Zdobyte" : `${formatKg(current)} / ${formatKg(target)}`}
              </p>
            </Card>
          );
        })}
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
          <p className="text-xs text-faint">{new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}</p>
          <p className="font-semibold">{row.title}</p>
          <p className="text-mute">{row.body}</p>
          <Link href={noteHref(row.kind)} className="mt-2 inline-flex min-h-11 items-center text-sm font-semibold text-accent-text">
            Otwórz
          </Link>
        </Card>
      ))}
    </div>
  );
}
