"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { FormEvent, useCallback, useEffect, useRef, useState, type PointerEvent as ReactPointerEvent, type ReactNode } from "react";
import { LineChart } from "@/components/charts";
import { Banner, Button, Card, Empty, Field, Icon, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { CoachContactCard, CoachSendPanel, NoteActions, NoteKindBadge, SentHistory, noteHref } from "@/components/messages";
import { formatKg, todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";
import { filterWeightRange, weightForecast, weightRanges, type WeightRange } from "@/lib/weight-goal";
import { groupNotes, relativeTimePl } from "@/lib/notifications";
import { lifts, t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { AchievementView, LogSet, Note, NoteAudience, NoteUnread, Progress, RecordsView, WorkoutLog } from "@/lib/types";


function useAthleteQuery() {
  const params = useSearchParams();
  const id = params.get("athlete");
  return id ? `athlete_id=${id}` : "";
}

export function HistoryScreen() {
  const query = useAthleteQuery();
  const feedback = useFeedback();
  const [logs, setLogs] = useState<WorkoutLog[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function remove(log: WorkoutLog) {
    const ok = await feedback.confirm(
      `Usunąć wpis z ${log.date}? Serie i komentarze znikną, a statystyki i osiągnięcia zostaną przeliczone.`,
    );
    if (!ok) return;
    try {
      await api(`/logs/${log.id}`, { method: "DELETE" });
      setLogs((prev) => (prev ?? []).filter((row) => row.id !== log.id));
      feedback.toast("Usunięto wpis");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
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
        {logs.length === 0 ? <Empty title="Brak wpisów" text="Po pierwszym zapisanym treningu historia pojawi się tutaj." href="/today" action="Przejdź do dziś" /> : null}
        {logs.map((log) => (
          <div key={log.id} className="rounded-2xl border border-line bg-card p-5">
            <Link href={`/history/${log.id}`} className="block">
              <p className="text-xl font-semibold">{log.date}</p>
              <p className="text-mute">
                {log.sets.filter((set) => !set.skipped).length} serii
                {log.wellbeing ? ` · samopoczucie ${log.wellbeing}` : ""}
              </p>
              {log.comments?.length ? <p className="mt-2 text-sm">Komentarz: {log.comments[log.comments.length - 1]?.body}</p> : null}
            </Link>
            <div className="mt-3 flex justify-end">
              <Button tone="danger" onClick={() => void remove(log)}>
                Usuń wpis
              </Button>
            </div>
          </div>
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
  const router = useRouter();
  const feedback = useFeedback();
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
      <div className="flex justify-end">
        <Button
          tone="danger"
          onClick={() => {
            void (async () => {
              const ok = await feedback.confirm(
                `Usunąć wpis z ${log.date}? Serie i komentarze znikną, a statystyki i osiągnięcia zostaną przeliczone.`,
              );
              if (!ok) return;
              try {
                await api(`/logs/${id}`, { method: "DELETE" });
                feedback.toast("Usunięto wpis");
                router.push("/history");
              } catch (err) {
                setError(err instanceof Error ? err.message : t.error);
              }
            })();
          }}
        >
          Usuń wpis
        </Button>
      </div>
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
  const [weightTarget, setWeightTarget] = useState<number | null>(null);
  const [weightTargetInput, setWeightTargetInput] = useState("");
  const [weightRange, setWeightRange] = useState<WeightRange>("all");
  const [editId, setEditId] = useState<string | null>(null);
  const [editKg, setEditKg] = useState("");
  const [editDate, setEditDate] = useState("");
  const [lift, setLift] = useState("snatch");
  const [body, setBody] = useState("");
  const [bodyDate, setBodyDate] = useState(todayIso());
  const [kgError, setKgError] = useState<string | null>(null);
  const [bodyError, setBodyError] = useState<string | null>(null);
  const feedback = useFeedback();

  const reload = useCallback(() => {
    const suffix = query ? `?${query}` : "";
    return Promise.all([
      api<RecordsView>(`/records${suffix}`),
      api<{
        entries: { recorded_on: string; weight_kg: number }[];
        target_weight_kg: number | null;
      }>(`/body-weight${suffix}`),
    ]).then(([records, weight]) => {
      setData(records);
      setWeights(weight.entries);
      setWeightTarget(weight.target_weight_kg ?? null);
      setWeightTargetInput(
        weight.target_weight_kg != null ? String(weight.target_weight_kg).replace(".", ",") : "",
      );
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
        body: JSON.stringify({ weight_kg: parsed.value, recorded_on: bodyDate }),
      });
      setBody("");
      setInfo(t.saved);
      feedback.toast(t.saved);
      await reload();
    } catch (err) {
      setBodyError(err instanceof Error ? err.message : t.error);
    }
  }

  async function saveWeightTarget(event: FormEvent) {
    event.preventDefault();
    const raw = weightTargetInput.trim();
    const parsed = raw === "" ? null : parseKg(raw, "Cel masy", 20, 300);
    if (parsed && "error" in parsed) {
      setBodyError(parsed.error);
      return;
    }
    setBodyError(null);
    try {
      const athleteId = query ? query.split("=")[1] : null;
      await api("/body-weight/target", {
        method: "POST",
        body: JSON.stringify({
          athlete_id: athleteId,
          target_weight_kg: parsed ? parsed.value : null,
        }),
      });
      feedback.toast("Zapisano cel masy ciała");
      await reload();
    } catch (err) {
      setBodyError(err instanceof Error ? err.message : t.error);
    }
  }

  async function removeRecord(id: string) {
    const ok = await feedback.confirm("Zarchiwizować ten rekord?");
    if (!ok) return;
    try {
      await api(`/records/${id}`, { method: "DELETE" });
      feedback.toast("Zarchiwizowano rekord", () => void api(`/records/${id}/restore`, { method: "POST" }).then(() => reload()));
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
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
        <h2 className="mb-3 text-lg font-semibold">Masa ciała i cel</h2>
        <div className="mb-3 flex flex-wrap gap-2">
          {weightRanges.map((range) => (
            <button
              key={range.key}
              type="button"
              aria-pressed={weightRange === range.key}
              onClick={() => setWeightRange(range.key)}
              className={`min-h-10 rounded-full px-3 text-sm font-semibold ${
                weightRange === range.key ? "bg-accent text-on-accent" : "border border-line"
              }`}
            >
              {range.label}
            </button>
          ))}
        </div>
        {(() => {
          const ranged = filterWeightRange(weights, weightRange, todayIso());
          const forecast =
            weightTarget != null ? weightForecast(ranged, weightTarget, todayIso()) : null;
          return (
            <>
              <LineChart
                points={ranged.map((row) => ({ x: row.recorded_on, y: row.weight_kg }))}
                label={t.bodyWeight}
                targetValue={weightTarget}
                targetLabel={
                  weightTarget != null ? `Cel ${formatKg(weightTarget)} kg` : undefined
                }
                emptyText="Brak wpisów masy w wybranym zakresie."
              />
              {weightTarget != null && forecast ? (
                <div className="mt-3 rounded-2xl bg-[var(--raised)] p-4">
                  <p className="font-bold">Cel: {formatKg(weightTarget)} kg</p>
                  <p className="mt-1 text-sm text-mute">
                    {forecast.remainingKg === 0
                      ? "Cel osiągnięty."
                      : `Do celu pozostało: ${forecast.remainingKg > 0 ? "+" : ""}${formatKg(forecast.remainingKg)} kg`}
                  </p>
                  <p className="text-sm text-mute">
                    {forecast.etaIso
                      ? `Prognoza osiągnięcia celu: ${forecast.etaIso} (tempo ${formatKg(forecast.kgPerWeek)} kg/tydz.)`
                      : "Brak prognozy — trend z wybranego zakresu nie prowadzi do celu."}
                  </p>
                </div>
              ) : null}
            </>
          );
        })()}
        <form onSubmit={saveWeightTarget} className="mt-4 flex flex-wrap items-end gap-3">
          <Field label="Cel masy (kg)" error={bodyError}>
            <input
              className={fieldClass}
              inputMode="decimal"
              placeholder="np. 65"
              value={weightTargetInput}
              onChange={(e) => setWeightTargetInput(e.target.value)}
            />
          </Field>
          <Button type="submit" tone="line">
            Zapisz cel
          </Button>
          <span className="text-sm text-mute">Puste pole usuwa cel.</span>
        </form>
      </Card>
      <Card>
        <form onSubmit={addBody} className="flex flex-wrap items-end gap-3">
          <Field label={t.date}>
            <input className={fieldClass} type="date" value={bodyDate} onChange={(e) => setBodyDate(e.target.value)} />
          </Field>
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
          <div key={row.recorded_on} className="flex items-center justify-between gap-3">
            <p className="text-sm text-mute">
              {row.recorded_on} · {formatKg(row.weight_kg)} kg
            </p>
            <Button
              tone="danger"
              onClick={() => {
                void (async () => {
                  const ok = await feedback.confirm(`Usunąć wpis masy z ${row.recorded_on}?`);
                  if (!ok) return;
                  try {
                    const suffix = query ? `&${query}` : "";
                    await api(`/body-weight?recorded_on=${row.recorded_on}${suffix}`, { method: "DELETE" });
                    feedback.toast("Usunięto wpis masy");
                    await reload();
                  } catch (err) {
                    setError(err instanceof Error ? err.message : t.error);
                  }
                })();
              }}
            >
              Usuń
            </Button>
          </div>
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
                  })
                    .then(() => {
                      setEditId(null);
                      feedback.toast(t.saved);
                      return reload();
                    })
                    .catch((err: unknown) => setKgError(err instanceof Error ? err.message : t.error));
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
  const cleanAndJerk = data.records
    .filter((row) => row.lift === "clean_and_jerk")
    .map((row) => ({ x: row.date, y: row.kg }));
  const totals = (() => {
    const byDate = new Map<string, { snatch?: number; clean_and_jerk?: number }>();
    for (const row of [...data.records].sort((a, b) => a.date.localeCompare(b.date))) {
      if (row.lift !== "snatch" && row.lift !== "clean_and_jerk") continue;
      const entry = byDate.get(row.date) ?? {};
      entry[row.lift] = Math.max(entry[row.lift] ?? 0, row.kg);
      byDate.set(row.date, entry);
    }
    let bestSnatch = 0;
    let bestCleanAndJerk = 0;
    const rows: { x: string; y: number }[] = [];
    for (const [date, entry] of [...byDate.entries()].sort(([a], [b]) => a.localeCompare(b))) {
      bestSnatch = Math.max(bestSnatch, entry.snatch ?? 0);
      bestCleanAndJerk = Math.max(bestCleanAndJerk, entry.clean_and_jerk ?? 0);
      if (bestSnatch > 0 && bestCleanAndJerk > 0) rows.push({ x: date, y: bestSnatch + bestCleanAndJerk });
    }
    return rows;
  })();
  const volume = data.sessions.map((row) => ({ x: row.date, y: row.volume_kg }));
  const body = data.body_weight.map((row) => ({ x: row.date, y: row.kg }));
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.progress} />
      <div className="grid gap-3 lg:grid-cols-2">
        <Card>
          <LineChart points={snatch} label={lifts.snatch} />
        </Card>
        <Card>
          <LineChart points={cleanAndJerk} label={lifts.clean_and_jerk} />
        </Card>
      </div>
      <Card>
        <LineChart points={totals} label={t.total} />
      </Card>
      <Card>
        <LineChart points={volume} label="Objętość treningu" />
      </Card>
      <Card>
        <LineChart points={body} label={t.bodyWeight} />
      </Card>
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
            <Card key={row.id} className={row.earned ? "border-accent/50" : "opacity-80"}>
              <p className="flex items-center gap-2 text-lg font-semibold">
                <span className={row.earned ? "text-accent-text" : "text-faint"}>
                  <Icon name="achievements" />
                </span>
                {row.name}
              </p>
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

/**
 * Swipe w bok (mysz/dotyk) usuwa powiadomienie — jak gest w aplikacjach.
 * Przesunięcie odsłania czerwone tło z koszem; puszczenie za progiem usuwa,
 * Cofnij jest w toaście.
 */
function SwipeToDelete({ onDelete, children }: { onDelete: () => void; children: ReactNode }) {
  const [offset, setOffset] = useState(0);
  const startX = useRef<number | null>(null);
  const [dragging, setDragging] = useState(false);

  function onPointerDown(event: ReactPointerEvent<HTMLDivElement>) {
    if ((event.target as HTMLElement).closest("a, button, input, select, textarea, label")) return;
    startX.current = event.clientX;
    setDragging(true);
    event.currentTarget.setPointerCapture(event.pointerId);
  }
  function onPointerMove(event: ReactPointerEvent<HTMLDivElement>) {
    if (!dragging || startX.current == null) return;
    const delta = event.clientX - startX.current;
    setOffset(Math.max(-160, Math.min(0, delta)));
  }
  function finish() {
    if (!dragging) return;
    setDragging(false);
    startX.current = null;
    if (offset <= -90) {
      setOffset(-160);
      onDelete();
    } else {
      setOffset(0);
    }
  }

  return (
    <div className="relative overflow-hidden rounded-2xl">
      <div
        aria-hidden
        className="absolute inset-0 flex items-center justify-end gap-2 bg-danger/20 pr-5 font-semibold text-danger"
        style={{ opacity: Math.min(1, Math.abs(offset) / 90) }}
      >
        <Icon name="trash" /> Usuń
      </div>
      <div
        className="relative touch-pan-y"
        style={{
          transform: `translateX(${offset}px)`,
          transition: dragging ? "none" : "transform 180ms ease",
        }}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={finish}
        onPointerCancel={finish}
      >
        {children}
      </div>
    </div>
  );
}

type AudienceFilter = "all" | NoteAudience;

const AUDIENCE_LABELS: Record<NoteAudience, string> = {
  athlete: "Zawodnik",
  coach: "Trener",
};

export function NotificationsScreen() {
  const { mode } = useSession();
  const feedback = useFeedback();
  const [rows, setRows] = useState<Note[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [filter, setFilter] = useState<"all" | "unread" | "requests">("all");
  const [roleFilter, setRoleFilter] = useState<AudienceFilter>("all");
  const [unreadCounts, setUnreadCounts] = useState<NoteUnread | null>(null);
  const [loading, setLoading] = useState(false);
  const loadSeq = useRef(0);
  const load = useCallback(() => {
    const seq = ++loadSeq.current;
    const path = roleFilter === "all" ? "/notifications" : `/notifications?audience=${roleFilter}`;
    api<{ notifications: Note[]; unread?: NoteUnread }>(path)
      .then((data) => {
        if (seq !== loadSeq.current) return;
        setRows(data.notifications);
        setError(null);
        if (data.unread) {
          setUnreadCounts(data.unread);
          return;
        }
        // Starsze API bez liczników per rola: policz z wierszy, a przy filtrze
        // roli zaktualizuj tylko tę rolę (druga zostaje z poprzedniego pobrania).
        const scopedUnread = data.notifications.filter((row) => !row.read_at);
        if (roleFilter === "all") {
          setUnreadCounts({
            athlete: scopedUnread.filter((row) => row.audience === "athlete").length,
            coach: scopedUnread.filter((row) => row.audience === "coach").length,
            total: scopedUnread.length,
          });
        } else {
          setUnreadCounts((prev) => {
            const base = prev ?? { athlete: 0, coach: 0, total: 0 };
            return {
              ...base,
              [roleFilter]: scopedUnread.length,
              total: Math.max(scopedUnread.length, base.total - (base[roleFilter] - scopedUnread.length)),
            };
          });
        }
      })
      .catch((err: unknown) => {
        if (seq === loadSeq.current) setError(err instanceof Error ? err.message : t.error);
      })
      .finally(() => {
        if (seq === loadSeq.current) setLoading(false);
      });
  }, [roleFilter]);
  useEffect(load, [load]);

  function dropUnread(audience: NoteAudience | undefined) {
    setUnreadCounts((prev) =>
      prev
        ? {
            athlete: Math.max(0, prev.athlete - (audience === "athlete" ? 1 : 0)),
            coach: Math.max(0, prev.coach - (audience === "coach" ? 1 : 0)),
            total: Math.max(0, prev.total - 1),
          }
        : prev,
    );
  }

  async function readAll() {
    try {
      const body = roleFilter === "all" ? "{}" : JSON.stringify({ audience: roleFilter });
      await api("/notifications/read", { method: "POST", body });
      setRows((current) => current?.map((row) => ({ ...row, read_at: row.read_at ?? new Date().toISOString() })) ?? null);
      setUnreadCounts((prev) => {
        if (!prev) return prev;
        if (roleFilter === "all") return { athlete: 0, coach: 0, total: 0 };
        return { ...prev, [roleFilter]: 0, total: Math.max(0, prev.total - prev[roleFilter]) };
      });
      feedback.toast(
        roleFilter === "all"
          ? "Oznaczono wszystkie jako przeczytane"
          : `Oznaczono powiadomienia roli „${AUDIENCE_LABELS[roleFilter]}” jako przeczytane`,
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  async function deleteOne(row: Note) {
    setRows((current) => current?.filter((item) => item.id !== row.id) ?? null);
    if (!row.read_at) dropUnread(row.audience);
    try {
      await api(`/notifications/${row.id}`, { method: "DELETE" });
      feedback.toast("Usunięto powiadomienie", () => {
        void api(`/notifications/${row.id}/restore`, { method: "POST", body: "{}" }).then(load);
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
      load();
    }
  }
  async function deleteRead() {
    const scope = roleFilter === "all" ? "wszystkie przeczytane powiadomienia" : `przeczytane powiadomienia roli „${AUDIENCE_LABELS[roleFilter]}”`;
    if (!window.confirm(`Usunąć ${scope}?`)) return;
    try {
      const body = roleFilter === "all" ? "{}" : JSON.stringify({ audience: roleFilter });
      const result = await api<{ deleted: number }>("/notifications/delete-read", { method: "POST", body });
      setRows((current) => current?.filter((row) => !row.read_at) ?? null);
      feedback.toast(`Usunięto przeczytane powiadomienia: ${result.deleted}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  async function readOne(row: Note) {
    if (row.read_at) return;
    try {
      await api("/notifications/read", { method: "POST", body: JSON.stringify({ ids: [row.id] }) });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, read_at: new Date().toISOString() } : item)) ?? null);
      dropUnread(row.audience);
    } catch {
      // oznaczenie pojedynczego powiadomienia jest best-effort
    }
  }
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  const requestKinds = ["plan_request", "presence", "wellbeing", "question"];
  const visible = rows.filter((row) =>
    filter === "unread" ? !row.read_at : filter === "requests" ? requestKinds.includes(row.kind) : true,
  );
  const unread = rows.filter((row) => !row.read_at).length;
  const requests = rows.filter((row) => requestKinds.includes(row.kind) && !row.read_at).length;
  const counts: NoteUnread = unreadCounts ?? {
    athlete: rows.filter((row) => !row.read_at && row.audience === "athlete").length,
    coach: rows.filter((row) => !row.read_at && row.audience === "coach").length,
    total: unread,
  };
  return (
    <div className="flex flex-col gap-4">
      <PageTitle
        title={t.notifications}
        hint={
          mode === "athlete"
            ? "Twoja osobista skrzynka — widzisz tylko powiadomienia swojego konta."
            : "Zgłoszenia zawodników i powiadomienia Twojego konta. Każdy widzi tylko własne."
        }
      />
      {mode === "athlete" ? <CoachContactCard /> : <CoachSendPanel />}
      <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Filtr roli powiadomień">
        {(
          [
            ["all", "Wszystkie", counts.total],
            ["athlete", AUDIENCE_LABELS.athlete, counts.athlete],
            ["coach", AUDIENCE_LABELS.coach, counts.coach],
          ] as const
        ).map(([key, label, count]) => (
          <button
            key={key}
            type="button"
            aria-pressed={roleFilter === key}
            aria-label={`${label} — nieprzeczytanych: ${count}`}
            onClick={() => {
              if (key !== roleFilter) setLoading(true);
              setRoleFilter(key);
            }}
            className={`min-h-11 rounded-full px-4 text-sm font-semibold ${roleFilter === key ? "bg-accent text-on-accent" : "border border-line"}`}
          >
            {label} ({count})
          </button>
        ))}
        {loading ? <span className="text-sm text-mute">Ładowanie…</span> : null}
      </div>
      <div className="flex flex-wrap items-center gap-2">
        {(
          [
            ["all", `Wszystkie typy (${rows.length})`],
            ["unread", `Nieprzeczytane (${unread})`],
            ["requests", `Zgłoszenia zawodników (${requests})`],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            type="button"
            onClick={() => setFilter(key)}
            className={`min-h-11 rounded-full px-4 text-sm font-semibold ${filter === key ? "bg-accent text-on-accent" : "border border-line"}`}
          >
            {label}
          </button>
        ))}
        <Button tone="line" disabled={unread === 0} onClick={() => void readAll()}>
          {t.markAll}
        </Button>
        <Button
          tone="ghost"
          onClick={() => {
            setLoading(true);
            load();
          }}
        >
          Odśwież
        </Button>
        <Button tone="ghost" disabled={!rows.some((row) => row.read_at)} onClick={() => void deleteRead()}>
          Usuń wszystkie przeczytane
        </Button>
      </div>
      {visible.length === 0 ? (
        <Empty
          title="Brak powiadomień"
          text={
            filter === "requests"
              ? "Gdy zawodnik poprosi o plan albo zgłosi obecność, zobaczysz to tutaj i dostaniesz push w aplikacji trenera."
              : roleFilter !== "all"
                ? `Brak powiadomień dla roli „${AUDIENCE_LABELS[roleFilter]}” w wybranym widoku.`
                : "Nowe plany, komentarze i zgłoszenia pojawią się tutaj."
          }
          href={mode === "athlete" ? "/today" : "/plans"}
          action={mode === "athlete" ? "Przejdź do treningu" : "Przejdź do planów"}
        />
      ) : null}
      {groupNotes(visible).map((group) => (
        <section key={group.label} className="flex flex-col gap-3">
          <h2 className="text-sm font-bold tracking-wide text-mute uppercase">
            {group.label} ({group.notes.length})
          </h2>
          {group.notes.map((row) => (
            <SwipeToDelete key={row.id} onDelete={() => void deleteOne(row)}>
              <Card className={row.read_at ? "opacity-60" : "border-accent/40"}>
                <div className="flex flex-wrap items-center gap-2">
                  <NoteKindBadge kind={row.kind} />
                  {row.audience ? (
                    <span
                      className={`inline-flex rounded-full border px-2.5 py-1 text-xs font-semibold ${
                        row.audience === "coach" ? "border-accent/50 text-accent-text" : "border-line text-mute"
                      }`}
                    >
                      {AUDIENCE_LABELS[row.audience]}
                    </span>
                  ) : null}
                  {!row.read_at ? (
                    <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-accent-text">
                      <span className="h-2 w-2 rounded-full bg-accent" /> Nowe
                    </span>
                  ) : null}
                  <span
                    className="ml-auto text-xs text-faint"
                    title={new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}
                  >
                    {relativeTimePl(row.created_at)}
                  </span>
                </div>
                <p className="mt-2 font-semibold">{row.title}</p>
                <p className="text-mute">{row.body}</p>
                <NoteActions note={row} />
                <div className="mt-2 flex flex-wrap gap-3">
                  <Link
                    href={noteHref(row)}
                    onClick={() => void readOne(row)}
                    className="inline-flex min-h-11 items-center text-sm font-semibold text-accent-text"
                  >
                    Otwórz
                  </Link>
                  {!row.read_at ? (
                    <button type="button" onClick={() => void readOne(row)} className="inline-flex min-h-11 items-center text-sm font-semibold text-mute">
                      Oznacz jako przeczytane
                    </button>
                  ) : null}
                  <button type="button" onClick={() => void deleteOne(row)} className="inline-flex min-h-11 items-center text-sm font-semibold text-danger">
                    Usuń
                  </button>
                  <span className="inline-flex min-h-11 items-center text-xs text-faint">
                    Przesuń w lewo, aby usunąć
                  </span>
                </div>
              </Card>
            </SwipeToDelete>
          ))}
        </section>
      ))}
      {mode !== "athlete" ? <SentHistory /> : null}
    </div>
  );
}
