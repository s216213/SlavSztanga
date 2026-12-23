"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { AchievementsScreen } from "@/components/journal";
import { AnimatedNumber, AttendanceHeatmap, Medal, MiniBars, athleteStatusMeta } from "@/components/premium";
import { LineChart } from "@/components/charts";
import { ProgressionPanel } from "@/components/stage2";
import { TeamSinclairCard } from "@/components/ranking";
import { LocationStatsCard, PendingSessionsCard } from "@/components/sessions";
import { Badge, Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg, todayIso } from "@/lib/format";
import { monthGrid } from "@/lib/calendar";
import { lifts, t, visibilities } from "@/lib/i18n/pl";
import { categoriesFor } from "@/lib/numbers";
import { writeView } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Athlete, DashAthlete, Group, RecordsView, WorkoutLog } from "@/lib/types";

type CoachAlert = {
  athlete_id: string;
  display_name: string;
  kind: string;
  severity: "good" | "warn" | "danger";
  title: string;
  detail: string;
  date: string | null;
};

type WeeklySummary = { week_start: string; summary: string; created_at: string };

type DashboardData = {
  athletes: DashAthlete[];
  training_start: string;
  training_end: string;
  now: string;
  summary: { total: number; not_started: number; in_progress: number; finished: number; absent: number };
  team_week_load: { date: string; volume_kg: number }[];
};

export function DashboardScreen() {
  const session = useSession();
  const feedback = useFeedback();
  const [date, setDate] = useState(todayIso());
  const [data, setData] = useState<DashboardData | null>(null);
  const [alerts, setAlerts] = useState<CoachAlert[]>([]);
  const [weekly, setWeekly] = useState<WeeklySummary[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    api<DashboardData>(`/dashboard?date=${date}`)
      .then((next) => {
        if (live) setData(next);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [date]);

  useEffect(() => {
    api<{ summaries: WeeklySummary[] }>("/coach/weekly-summary")
      .then((next) => setWeekly(next.summaries))
      .catch(() => setWeekly([]));
  }, []);

  useEffect(() => {
    api<{ alerts: CoachAlert[] }>("/alerts")
      .then((next) => setAlerts(next.alerts))
      .catch(() => setAlerts([]));
  }, []);

  const rows = data?.athletes ?? null;
  const greeting = session.user?.display_name ? `Dzień dobry, ${session.user.display_name}` : t.dashboard;
  const when = new Date(`${date}T12:00:00`).toLocaleDateString("pl-PL", {
    weekday: "long",
    day: "numeric",
    month: "long",
  });
  const isToday = date === todayIso();
  const minutes = (hhmm: string) => {
    const [h, m] = hhmm.split(":").map(Number);
    return (h ?? 0) * 60 + (m ?? 0);
  };
  const start = minutes(data?.training_start ?? "15:00");
  const end = minutes(data?.training_end ?? "18:00");
  const now = minutes(data?.now ?? "15:00");
  const progress = isToday ? Math.min(100, Math.max(0, ((now - start) / Math.max(1, end - start)) * 100)) : 0;

  async function notifyAlerts() {
    try {
      const result = await api<{ alerts: number; sent: number }>("/alerts/notify", { method: "POST", body: "{}" });
      feedback.toast(result.sent ? `Wysłano powiadomienia: ${result.sent}` : "Alerty były już dziś wysłane");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <div>
      <PageTitle title={greeting} hint={`${when} · centrum dowodzenia`} />
      <div className="mb-5 w-full sm:max-w-xs">
        <Field label={t.date}>
          <input className={fieldClass} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        </Field>
      </div>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {weekly.length ? (
        <Card className="mb-5">
          <p className="font-bold">Podsumowanie tygodnia</p>
          <p className="text-sm text-mute">Tydzień od {weekly[0].week_start} · generowane w poniedziałek rano</p>
          <p className="mt-2 whitespace-pre-line text-sm">{weekly[0].summary}</p>
          {weekly.length > 1 ? (
            <details className="mt-3">
              <summary className="cursor-pointer text-sm text-mute">Poprzednie tygodnie</summary>
              {weekly.slice(1).map((item) => (
                <div key={item.week_start} className="mt-3">
                  <p className="text-sm font-semibold">Tydzień od {item.week_start}</p>
                  <p className="whitespace-pre-line text-sm">{item.summary}</p>
                </div>
              ))}
            </details>
          ) : null}
        </Card>
      ) : null}
      {!data ? <Pending /> : null}
      {data ? (
        <>
          <Card className="mb-5">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <p className="font-bold">Oś czasu treningu {data.training_start}–{data.training_end}</p>
              <p className="text-sm text-mute">
                {isToday ? `teraz ${data.now}` : when} · skończyło {data.summary.finished}/{data.summary.total}
              </p>
            </div>
            <div className="relative mt-3 h-3 overflow-hidden rounded-full bg-line/60" role="img" aria-label="Postęp okna treningowego">
              <div className="h-full rounded-full bg-accent transition-[width] duration-700" style={{ width: `${progress}%` }} />
            </div>
            <div className="mt-2 flex justify-between text-xs text-faint">
              <span>{data.training_start} start</span>
              <span>{data.training_end} koniec</span>
            </div>
            <div className="mt-4 grid gap-4 sm:grid-cols-[1fr_16rem] sm:items-end">
              <div>
                <p className="mb-1 text-xs font-semibold tracking-wide text-faint uppercase">Obciążenie drużyny — tydzień (kg)</p>
                <MiniBars points={data.team_week_load} label="Obciążenie drużyny w tygodniu" />
              </div>
              <div className="grid grid-cols-4 gap-2 text-center">
                <div><p className="text-2xl font-black text-good">{data.summary.finished}</p><p className="text-xs text-mute">skończyło</p></div>
                <div><p className="text-2xl font-black text-info">{data.summary.in_progress}</p><p className="text-xs text-mute">w trakcie</p></div>
                <div><p className="text-2xl font-black text-warn">{data.summary.not_started}</p><p className="text-xs text-mute">nie zaczęło</p></div>
                <div><p className="text-2xl font-black text-danger">{data.summary.absent}</p><p className="text-xs text-mute">nieobecni</p></div>
              </div>
            </div>
          </Card>
          {alerts.length ? (
            <Card className="mb-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="font-bold">Alerty trenera ({alerts.length})</p>
                <Button tone="line" onClick={() => void notifyAlerts()}>Wyślij jako powiadomienia</Button>
              </div>
              <ul className="mt-3 grid gap-2">
                {alerts.map((alert, index) => (
                  <li key={`${alert.athlete_id}-${alert.kind}-${index}`} className="flex flex-wrap items-center gap-2 text-sm">
                    <Badge tone={alert.severity === "good" ? "good" : alert.severity === "danger" ? "danger" : "warn"}>{alert.title}</Badge>
                    <Link href={`/athletes/${alert.athlete_id}`} className="font-semibold underline-offset-2 hover:underline">{alert.display_name}</Link>
                    <span className="text-mute">{alert.detail.replace(`${alert.display_name}: `, "")}</span>
                    {alert.date ? <span className="text-faint">{alert.date}</span> : null}
                  </li>
                ))}
              </ul>
            </Card>
          ) : null}
        </>
      ) : null}
      <div className="mb-5">
        <TeamSinclairCard />
      </div>
      <div className="mb-5 grid gap-5">
        <PendingSessionsCard />
        <ProgressionPanel compact />
      </div>
      <h2 className="mb-3 text-base font-bold">{isToday ? "Zawodnicy dziś" : `Zawodnicy: ${when}`}</h2>
      <div className="grid gap-3 lg:grid-cols-2">
        {rows?.length === 0 ? <Empty className="lg:col-span-2" title={t.noTraining} text="Na ten dzień nie ma przypisanego treningu ani zawodników do pokazania." href="/plans" action="Przypisz plan treningowy" /> : null}
        {rows?.map((row) => {
          const meta = athleteStatusMeta[row.status ?? "no_plan"];
          const pct = row.sets_planned ? Math.min(100, ((row.sets_done ?? 0) / row.sets_planned) * 100) : 0;
          return (
            <div key={row.athlete_id} className="rounded-2xl border border-line bg-card p-4 transition hover:border-accent/50 sm:p-5">
              <div className="flex items-center gap-3">
                <Initials name={row.display_name} />
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-2 text-base font-semibold">
                    <Link href={`/athletes/${row.athlete_id}`} className="min-w-0 truncate underline-offset-2 hover:underline">
                      {row.display_name}
                    </Link>
                    {row.status === "in_progress" ? <span className="live-dot h-2.5 w-2.5 rounded-full bg-info" aria-label="trening w trakcie" /> : null}
                  </p>
                  <div className="mt-1 flex flex-wrap gap-1.5">
                    <Badge tone={meta.tone}>{meta.label}</Badge>
                    {row.has_plan || row.status !== "no_plan" ? (
                      <Badge tone={row.has_plan ? "good" : "neutral"}>
                        {row.has_plan ? `${t.hasPlan}${row.exercise_count ? ` · ${row.exercise_count} ćw.` : ""}` : t.noPlan}
                      </Badge>
                    ) : null}
                    {row.wellbeing ? <Badge tone="info">Samopoczucie {row.wellbeing}/5</Badge> : null}
                    {row.volume_kg ? <Badge tone="neutral">{Math.round(row.volume_kg)} kg dziś</Badge> : null}
                  </div>
                </div>
                {row.week_load?.length ? (
                  <div className="hidden w-28 shrink-0 sm:block">
                    <MiniBars points={row.week_load} label={`Obciążenie tygodnia: ${row.display_name}`} />
                  </div>
                ) : null}
              </div>
              {row.sets_planned ? (
                <div className="mt-3">
                  <div className="h-2 overflow-hidden rounded-full bg-line/60">
                    <div className="h-full bg-accent transition-[width] duration-500" style={{ width: `${pct}%` }} />
                  </div>
                  <p className="mt-1 text-xs text-mute">Serie: {row.sets_done ?? 0}/{row.sets_planned}</p>
                </div>
              ) : null}
              <div className="mt-3 flex flex-wrap gap-2">
                <Link
                  href={`/athletes/${row.athlete_id}`}
                  className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold"
                >
                  Karta zawodnika
                </Link>
                {row.has_plan ? null : (
                  <Link
                    href="/plans"
                    className="inline-flex min-h-11 items-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent"
                  >
                    Przypisz plan
                  </Link>
                )}
              </div>
            </div>
          );
        })}
      </div>
      <div className="mt-5">
        <LocationStatsCard />
      </div>
    </div>
  );
}

export function AthletesScreen() {
  const [rows, setRows] = useState<Athlete[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Athlete[]>("/athletes")
      .then(setRows)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div>
      <PageTitle
        title={t.athletes}
        action={
          <Link href="/athletes/new" className="inline-flex min-h-11 items-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent">
            {t.newAthlete}
          </Link>
        }
      />
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {rows.map((row) => (
          <Link key={row.user_id} href={`/athletes/${row.user_id}`} className="flex items-center gap-3 rounded-2xl border border-line bg-card p-5">
            <Initials name={row.display_name} />
            <div>
            <p className="text-base font-semibold">{row.display_name}</p>
            <p className="text-sm text-mute">
              {row.login}
              {row.group_name ? ` · ${row.group_name}` : ""}
              {row.weight_category ? ` · ${row.weight_category} kg` : ""}
            </p>
            </div>
          </Link>
        ))}
      </div>
    </div>
  );
}

export function NewAthleteScreen() {
  const router = useRouter();
  const [groups, setGroups] = useState<Group[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<{ login: string; value: string } | null>(null);
  const [form, setForm] = useState({
    login: "",
    display_name: "",
    sex: "male",
    weight_category: "",
    birth_date: "",
    group_id: "",
    plan_visibility: "today_and_tomorrow_after_18",
  });

  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);

  const [fieldError, setFieldError] = useState<string | null>(null);
  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!form.login.trim() || !form.display_name.trim()) {
      setFieldError("Uzupełnij login i imię zawodnika.");
      return;
    }
    setFieldError(null);
    try {
      const created = await api<{ temporary_password: string; user: { id: string } }>("/athletes", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          weight_category: form.weight_category || null,
          birth_date: form.birth_date || null,
          group_id: form.group_id || null,
        }),
      });
      setPassword({ login: form.login, value: created.temporary_password });
      setForm({
        login: "",
        display_name: "",
        sex: "male",
        weight_category: "",
        birth_date: "",
        group_id: "",
        plan_visibility: "today_and_tomorrow_after_18",
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <form onSubmit={onSubmit} className="flex max-w-xl flex-col gap-4">
      <PageTitle title={t.newAthlete} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {password ? (
        <Banner kind="ok">
          Login: {password.login}. {t.temporaryPassword}: {password.value}{" "}
          <button
            type="button"
            className="min-h-11 font-semibold underline"
            onClick={() => void navigator.clipboard.writeText(`${password.login}\n${password.value}`)}
          >
            {t.copy}
          </button>
        </Banner>
      ) : null}
      <Field label={t.login} error={fieldError && !form.login.trim() ? fieldError : null}>
        <input className={fieldClass} value={form.login} onChange={(e) => setForm({ ...form, login: e.target.value })} />
      </Field>
      <Field label={t.displayName} error={fieldError && form.login.trim() && !form.display_name.trim() ? fieldError : null}>
        <input className={fieldClass} value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} />
      </Field>
      <Field label={t.sex}>
        <select
          className={fieldClass}
          value={form.sex}
          onChange={(e) => setForm({ ...form, sex: e.target.value, weight_category: "" })}
        >
          <option value="male">{t.male}</option>
          <option value="female">{t.female}</option>
        </select>
      </Field>
      <Field label={t.birthDate}>
        <input className={fieldClass} type="date" value={form.birth_date} onChange={(e) => setForm({ ...form, birth_date: e.target.value })} />
      </Field>
      <Field label={t.weightClass}>
        <select className={fieldClass} value={form.weight_category} onChange={(e) => setForm({ ...form, weight_category: e.target.value })}>
          <option value="">Wybierz</option>
          {categoriesFor(form.sex).map((category) => (
            <option key={category} value={category}>
              {category} kg
            </option>
          ))}
        </select>
      </Field>
      <Field label={t.group}>
        <select className={fieldClass} value={form.group_id} onChange={(e) => setForm({ ...form, group_id: e.target.value })}>
          <option value="">—</option>
          {groups.map((group) => (
            <option key={group.id} value={group.id}>
              {group.name}
            </option>
          ))}
        </select>
      </Field>
      <Field label={t.visibility}>
        <select className={fieldClass} value={form.plan_visibility} onChange={(e) => setForm({ ...form, plan_visibility: e.target.value })}>
          {Object.entries(visibilities).map(([key, label]) => (
            <option key={key} value={key}>
              {label}
            </option>
          ))}
        </select>
      </Field>
      <div className="flex gap-3">
        <Button type="submit">{t.save}</Button>
        <Button tone="line" onClick={() => router.push("/athletes")}>
          {t.athletes}
        </Button>
      </div>
    </form>
  );
}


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
    <Card className="lg:col-span-2">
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

function AthleteOverview({ id }: { id: string }) {
  const [preview, setPreview] = useState<{
    today: { plan: string | null; exercises: string[]; visible: boolean };
    tomorrow: { plan: string | null; exercises: string[]; visible: boolean };
  } | null>(null);
  const [records, setRecords] = useState<RecordsView | null>(null);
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
    api<RecordsView>(`/records?athlete_id=${id}`)
      .then(setRecords)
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
      <Card>
        <p className="text-xs font-semibold tracking-wide text-faint uppercase">Dziś</p>
        <p className="mt-1 font-semibold">{preview?.today.plan ?? "Brak planu"}</p>
        <p className="text-sm text-mute">{preview?.today.exercises.join(" · ") || "Zawodnik nie zobaczy tu ćwiczeń."}</p>
      </Card>
      <Card>
        <p className="text-xs font-semibold tracking-wide text-faint uppercase">Jutro</p>
        <p className="mt-1 font-semibold">{preview?.tomorrow.plan ?? "Brak planu"}</p>
        <p className="text-sm text-mute">
          {preview?.tomorrow.visible ? "Widoczne" : "Ukryte do 18:00"}
          {preview?.tomorrow.exercises.length ? ` · ${preview.tomorrow.exercises.join(" · ")}` : ""}
        </p>
      </Card>
      <Card>
        <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.sinclair}</p>
        <p className="mt-1 text-3xl font-black">{formatKg(records?.current.sinclair)}</p>
        <p className="text-sm text-mute">
          {lifts.snatch}: {formatKg(records?.current.snatch)} kg · {lifts.clean_and_jerk}:{" "}
          {formatKg(records?.current.clean_and_jerk)} kg · {lifts.total}: {formatKg(records?.current.total)} kg
        </p>
        <p className="text-sm text-mute">
          {t.bodyWeight}: {formatKg(records?.current.body_weight_kg)} kg
        </p>
      </Card>
      <Card>
        <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.attendance}</p>
        <p className="mt-1 text-3xl font-black">{present == null || marks == null ? "—" : `${present}/${marks}`}</p>
        <p className="text-sm text-mute">{comment ? `Ostatni komentarz: ${comment.body}` : "Brak komentarza trenera."}</p>
      </Card>
      <div className="lg:col-span-2">
        <h2 className="mb-3 text-lg font-semibold">Kalendarz obecności zawodnika</h2>
        <AthleteAttendanceCalendar athleteId={id} />
      </div>
    </div>
  );
}

function visibilityHint(value: string) {
  if (value === "today_only") return "Zawodnik widzi tylko plan na dziś.";
  if (value === "full_week") return "Zawodnik widzi plany na cały tydzień.";
  return "Zawodnik widzi dziś, a jutro dopiero od 18:00.";
}

/**
 * Wyciszenie powiadomień od jednego zawodnika (tylko trener/superadmin):
 * stan z GET /coach/muted-athletes, przełączenie POST /coach/muted-athletes/{id}.
 */
function MutedNotificationsCard({ id, displayName }: { id: string; displayName: string }) {
  const feedback = useFeedback();
  const [muted, setMuted] = useState<boolean | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let live = true;
    api<{ athlete_ids: string[] }>("/coach/muted-athletes")
      .then((data) => {
        if (!live) return;
        setMuted(data.athlete_ids.includes(id));
        setError(null);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [id, reload]);

  async function toggle() {
    if (muted == null || busy) return;
    const next = !muted;
    setBusy(true);
    try {
      const result = await api<{ athlete_id: string; muted: boolean }>(`/coach/muted-athletes/${id}`, {
        method: "POST",
        body: JSON.stringify({ muted: next }),
      });
      setMuted(result.muted);
      feedback.toast(
        result.muted
          ? `Wyciszono powiadomienia zawodnika ${displayName}`
          : `Włączono powiadomienia zawodnika ${displayName}`,
      );
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0 flex-1">
          <p className="flex flex-wrap items-center gap-2 font-bold">
            Wycisz powiadomienia
            {muted ? <Badge tone="warn">Wyciszony</Badge> : null}
          </p>
          <p className="mt-1 text-sm text-mute">
            Prośby, obecność i pytania tego zawodnika nie trafią do Twojej skrzynki powiadomień.
          </p>
        </div>
        <button
          type="button"
          role="switch"
          aria-checked={muted ?? false}
          aria-label={`Wycisz powiadomienia zawodnika ${displayName}`}
          disabled={muted == null || busy}
          onClick={() => void toggle()}
          className="inline-flex min-h-11 items-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-[rgba(212,245,66,0.45)] disabled:opacity-50"
        >
          <span
            className={`relative h-8 w-14 shrink-0 rounded-full border transition-colors duration-200 ${
              muted ? "border-accent bg-accent" : "border-line bg-ink"
            }`}
          >
            <span
              className={`absolute top-1/2 h-6 w-6 -translate-y-1/2 rounded-full transition-all duration-200 ${
                muted ? "left-[1.625rem] bg-on-accent" : "left-1 bg-mute"
              }`}
            />
          </span>
        </button>
      </div>
      {error ? (
        <div className="mt-3 flex flex-wrap items-center gap-3">
          <Banner kind="error">Nie udało się wczytać stanu wyciszenia: {error}</Banner>
          <Button tone="line" onClick={() => setReload((value) => value + 1)}>
            Spróbuj ponownie
          </Button>
        </div>
      ) : null}
    </Card>
  );
}

export function AthleteScreen({ id }: { id: string }) {
  const router = useRouter();
  const session = useSession();
  const feedback = useFeedback();
  const [athlete, setAthlete] = useState<Athlete | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<string | null>(null);
  const [visibility, setVisibility] = useState("today_and_tomorrow_after_18");
  const [sex, setSex] = useState("male");
  const [birth, setBirth] = useState("");
  const [category, setCategory] = useState("");

  useEffect(() => {
    api<Athlete>(`/athletes/${id}`)
      .then((row) => {
        setAthlete(row);
        setVisibility(row.plan_visibility);
        setSex(row.sex === "female" ? "female" : "male");
        setBirth(row.birth_date ?? "");
        setCategory(row.weight_category ?? "");
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id]);

  async function save() {
    try {
      const row = await api<Athlete>(`/athletes/${id}`, {
        method: "PATCH",
        body: JSON.stringify({
          plan_visibility: visibility,
          sex,
          birth_date: birth || null,
          weight_category: category || null,
        }),
      });
      setAthlete(row);
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function reset() {
    const ok = await feedback.confirm(`Zresetować hasło zawodnika ${athlete?.login ?? ""}?`);
    if (!ok) return;
    try {
      const result = await api<{ temporary_password: string }>(`/athletes/${id}/reset-password`, { method: "POST" });
      setPassword(result.temporary_password);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!athlete) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={athlete.display_name} hint={athlete.login} />
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword} dla loginu {athlete.login}: {password}{" "}
          <button
            type="button"
            className="ml-2 min-h-11 font-semibold underline"
            onClick={() => void navigator.clipboard.writeText(`${athlete.login}\n${password}`)}
          >
            {t.copy}
          </button>
          <button type="button" className="ml-2 min-h-11 underline" onClick={() => setPassword(null)}>
            {t.close}
          </button>
        </Banner>
      ) : null}
      <Card>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label={t.sex}>
            <select className={fieldClass} value={sex} onChange={(e) => { setSex(e.target.value); setCategory(""); }}>
              <option value="male">{t.male}</option>
              <option value="female">{t.female}</option>
            </select>
          </Field>
          <Field label={t.birthDate}>
            <input className={fieldClass} type="date" value={birth} onChange={(e) => setBirth(e.target.value)} />
          </Field>
          <Field label={t.weightClass}>
            <select className={fieldClass} value={category} onChange={(e) => setCategory(e.target.value)}>
              <option value="">—</option>
              {categoriesFor(sex).map((item) => (
                <option key={item} value={item}>{item} kg</option>
              ))}
            </select>
          </Field>
          <Field label={t.visibility} hint={visibilityHint(visibility)}>
            <select className={fieldClass} value={visibility} onChange={(e) => setVisibility(e.target.value)}>
              {Object.entries(visibilities).map(([key, label]) => (
                <option key={key} value={key}>{label}</option>
              ))}
            </select>
          </Field>
        </div>
        <div className="mt-4 flex flex-wrap gap-3">
          <Button onClick={() => void save()}>{t.save}</Button>
          <Button tone="line" onClick={() => void reset()}>
            {t.resetPassword}
          </Button>
          <Button
            tone="line"
            onClick={() => {
              writeView(id);
              if (session.modes.includes("athlete")) session.setMode("athlete");
              router.push("/today");
            }}
          >
            {t.preview}
          </Button>
        </div>
      </Card>
      {session.modes.includes("coach") || session.modes.includes("admin") ? (
        <MutedNotificationsCard id={id} displayName={athlete.display_name} />
      ) : null}
      <AthleteOverview id={id} />
      <div className="flex flex-wrap gap-3">
        <Link href={`/history?athlete=${id}`} className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold">{t.history}</Link>
        <Link href={`/records?athlete=${id}`} className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold">{t.records}</Link>
        <Link href={`/progress?athlete=${id}`} className="inline-flex min-h-11 items-center rounded-xl border border-line px-4 text-sm font-semibold">{t.progress}</Link>
      </div>
      <AchievementsScreen athleteId={id} />
    </div>
  );
}

type Mark = {
  athlete_id: string;
  display_name: string;
  present: boolean | null;
  late?: boolean;
  excused?: boolean;
  note?: string;
  training_day?: boolean;
  has_plan?: boolean;
};

type AttendanceStatus = "present" | "late" | "absent" | "excused";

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
    return { label: "Nieobecny", className: "bg-danger/20 text-danger border-danger/40" };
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
  const feedback = useFeedback();
  const [date, setDate] = useState(todayIso());
  const [marks, setMarks] = useState<Mark[] | null>(null);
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

  function setStatus(id: string, status: AttendanceStatus) {
    setMarks(
      (rows) =>
        rows?.map((row) => {
          if (row.athlete_id !== id) return row;
          if (status === "present") return { ...row, present: true, late: false, excused: false };
          if (status === "late") return { ...row, present: true, late: true, excused: false };
          if (status === "excused") return { ...row, present: false, late: false, excused: true };
          return { ...row, present: false, late: false, excused: false };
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
            .filter((mark) => mark.present != null)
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
  };

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.attendance} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label={t.date}>
        <input
          className={fieldClass}
          type="date"
          value={date}
          onChange={(e) => {
            setDate(e.target.value);
            setMarks(null);
            setInfo(null);
          }}
        />
      </Field>
      {marks ? (
        <div className="flex flex-wrap gap-2">
          <Badge tone="good">{t.present}: {counts.present}</Badge>
          <Badge tone="warn">{t.late}: {counts.late}</Badge>
          <Badge tone="danger">{t.absent}: {counts.absent}</Badge>
          <Badge tone="info">{t.excused}: {counts.excused}</Badge>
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
              <div>
                <p className="text-lg font-semibold">{mark.display_name}</p>
                {mark.training_day === false && mark.has_plan !== true ? <p className="text-sm text-mute">Poza dniem treningowym</p> : null}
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
            </div>
          </Card>
        );
      })}
      </div>
      <Button onClick={() => void save()}>{t.save}</Button>
    </div>
  );
}
