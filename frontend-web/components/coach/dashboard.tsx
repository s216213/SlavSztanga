"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { MiniBars, athleteStatusMeta } from "@/components/premium";
import { ProgressionPanel } from "@/components/stage2";
import { TeamSinclairCard } from "@/components/ranking";
import { LocationStatsCard, PendingSessionsCard } from "@/components/sessions";
import { PremiumDatePicker } from "@/components/date-picker";
import { RecordSubmissions } from "@/components/record-submissions";
import { Modal } from "@/components/modal";
import { CollapsibleBlock } from "@/components/collapsible";
import { Badge, Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import type { PlanListItem } from "@/lib/types";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { useFeedback } from "@/components/feedback";
import { todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { DashAthlete } from "@/lib/types";

type CoachAlert = {
  athlete_id: string;
  slug?: string | null;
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
  const [plans, setPlans] = useState<PlanListItem[]>([]);
  const [assignFor, setAssignFor] = useState<DashAthlete | null>(null);
  const [assignPlanId, setAssignPlanId] = useState("");

  const loadDay = useCallback(() => {
    return api<DashboardData>(`/dashboard?date=${date}`).then(setData);
  }, [date]);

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
    api<PlanListItem[]>("/plans").then(setPlans).catch(() => setPlans([]));
  }, []);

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

  useEffect(() => {
    if (date !== todayIso() || !data) return;
    const minutes = (hhmm: string) => {
      const [h, m] = hhmm.split(":").map(Number);
      return (h ?? 0) * 60 + (m ?? 0);
    };
    const now = minutes(data.now);
    const start = minutes(data.training_start) - 30;
    const end = minutes(data.training_end) + 30;
    if (now < start || now > end) return;
    const timer = window.setInterval(() => {
      void loadDay().catch(() => undefined);
      api<{ alerts: CoachAlert[] }>("/alerts").then((next) => setAlerts(next.alerts)).catch(() => undefined);
    }, 25_000);
    return () => window.clearInterval(timer);
  }, [date, data, loadDay]);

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
          <PremiumDatePicker value={date} onChange={setDate} />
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
                    <Link href={athleteHref(alert.slug, alert.athlete_id)} className="font-semibold underline-offset-2 hover:underline">{alert.display_name}</Link>
                    <span className="text-mute">{alert.detail.replace(`${alert.display_name}: `, "")}</span>
                    {alert.date ? <span className="text-faint">{alert.date}</span> : null}
                  </li>
                ))}
              </ul>
            </Card>
          ) : null}
        </>
      ) : null}
      <div className="mb-5 empty:mb-0">
        <RecordSubmissions variant="review" />
      </div>
      <div className="mb-5">
        <TeamSinclairCard />
      </div>
      <div className="mb-5 grid gap-5">
        <PendingSessionsCard />
        <ProgressionPanel compact />
      </div>
      <CollapsibleBlock title={isToday ? "Zawodnicy dziś" : `Zawodnicy: ${when}`} count={rows?.length}>
      <div className="grid gap-3 lg:grid-cols-2">
        {rows?.length === 0 ? <Empty className="lg:col-span-2" title={t.noTraining} text="Na ten dzień nie ma przypisanego treningu ani zawodników do pokazania." href="/plans" action="Przypisz plan treningowy" /> : null}
        {rows?.map((row) => {
          const meta = athleteStatusMeta[row.status ?? "no_plan"];
          const pct = row.sets_planned ? Math.min(100, ((row.sets_done ?? 0) / row.sets_planned) * 100) : 0;
          return (
            <div key={row.athlete_id} className={`app-card rounded-2xl border border-l-4 border-line bg-card p-4 transition hover:border-[var(--line-strong)] sm:p-5 ${{ finished: "border-l-good", in_progress: "border-l-info", not_started: "border-l-warn", absent: "border-l-danger", no_plan: "border-l-line" }[row.status ?? "no_plan"]}`}>
              <div className="flex items-center gap-3">
                <Initials name={row.display_name} />
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-2 text-base font-semibold">
                    <Link href={athleteHref(row.slug, row.athlete_id)} className="min-w-0 truncate underline-offset-2 hover:underline">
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
                {row.has_plan ? null : (
                  <button
                    type="button"
                    className="inline-flex min-h-12 items-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent"
                    onClick={() => {
                      setAssignFor(row);
                      setAssignPlanId(plans.find((plan) => plan.kind === "day")?.id ?? "");
                    }}
                  >
                    Przypisz plan
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>
      </CollapsibleBlock>
      <div className="mt-5">
        <LocationStatsCard />
      </div>
      <Modal open={Boolean(assignFor)} onClose={() => setAssignFor(null)} title="Przypisz plan" hint={assignFor?.display_name}>
        <div className="grid gap-3">
          <Field label="Plan dnia">
            <select className={fieldClass} value={assignPlanId} onChange={(e) => setAssignPlanId(e.target.value)}>
              <option value="">Wybierz plan</option>
              {plans.filter((plan) => plan.kind === "day").map((plan) => (
                <option key={plan.id} value={plan.id}>{plan.name}</option>
              ))}
            </select>
          </Field>
          <Button
            disabled={!assignPlanId || !assignFor}
            onClick={() => {
              if (!assignFor || !assignPlanId) return;
              void api(`/plans/${assignPlanId}/assign`, {
                method: "POST",
                body: JSON.stringify({ date, athlete_ids: [assignFor.athlete_id] }),
              })
                .then(() => {
                  feedback.toast("Plan przypisany");
                  setAssignFor(null);
                  return loadDay();
                })
                .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
            }}
          >
            Przypisz na {date}
          </Button>
        </div>
      </Modal>
    </div>
  );
}
