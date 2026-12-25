"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useRef, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Empty, Field, Icon, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { plCount } from "@/lib/numbers";
import { t } from "@/lib/i18n/pl";
import { LocationStatsCard, PendingSessionsCard, SessionBadge, SessionFieldsPicker, SessionsCalendarCard, defaultSessionFields, sessionFieldsBody, type SessionFieldsValue } from "@/components/sessions";
import type { Athlete, Group, Plan, PlanListItem, SessionRow, WeekTemplate } from "@/lib/types";
import { weekdays, SectionHeading } from "./shared";
import { CopyWeekCard } from "./copy-week";
import { TemplateCard } from "./template";

export function PlansScreen() {
  const router = useRouter();
  const feedback = useFeedback();
  const [plans, setPlans] = useState<PlanListItem[] | null>(null);
  const [templates, setTemplates] = useState<WeekTemplate[]>([]);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [day, setDay] = useState(todayIso());
  const [athleteFilter, setAthleteFilter] = useState("");
  const [assignments, setAssignments] = useState<SessionRow[]>([]);
  const [name, setName] = useState("");
  const [templateName, setTemplateName] = useState("Tydzień A");
  const [templateRows, setTemplateRows] = useState<
    { weekday: string; plan_id: string; fields: SessionFieldsValue }[]
  >([
    { weekday: "1", plan_id: "", fields: { ...defaultSessionFields, starts_at_time: "15:00" } },
    { weekday: "3", plan_id: "", fields: { ...defaultSessionFields, starts_at_time: "15:00" } },
    { weekday: "5", plan_id: "", fields: { ...defaultSessionFields, starts_at_time: "15:00" } },
  ]);
  const [error, setError] = useState<string | null>(null);
  const [planModal, setPlanModal] = useState(false);
  const [creatingPlan, setCreatingPlan] = useState(false);
  const [hubTab, setHubTab] = useState<"day" | "library" | "templates" | "copy">("day");
  const dateStrip = useRef<HTMLDivElement>(null);

  function reload() {
    return Promise.all([
      api<PlanListItem[]>("/plans"),
      api<WeekTemplate[]>("/week-templates"),
      api<Athlete[]>("/athletes"),
      api<Group[]>("/groups"),
      api<{ assignments: SessionRow[] }>("/assignments"),
    ]).then(([nextPlans, nextTemplates, nextAthletes, nextGroups, nextAssignments]) => {
      setPlans(nextPlans);
      setTemplates(nextTemplates);
      setAthletes(nextAthletes);
      setGroups(nextGroups);
      setAssignments(nextAssignments.assignments);
    });
  }

  useEffect(() => {
    void Promise.all([
      api<PlanListItem[]>("/plans"),
      api<WeekTemplate[]>("/week-templates"),
      api<Athlete[]>("/athletes"),
      api<Group[]>("/groups"),
      api<{ assignments: SessionRow[] }>("/assignments"),
    ])
      .then(([nextPlans, nextTemplates, nextAthletes, nextGroups, nextAssignments]) => {
        setPlans(nextPlans);
        setTemplates(nextTemplates);
        setAthletes(nextAthletes);
        setGroups(nextGroups);
        setAssignments(nextAssignments.assignments);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setCreatingPlan(true);
    try {
      const plan = await api<Plan>("/plans", {
        method: "POST",
        body: JSON.stringify({ name, kind: "day" }),
      });
      setPlanModal(false);
      router.push(`/plans/${plan.id}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setCreatingPlan(false);
    }
  }

  async function createTemplate(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
    const days = templateRows
      .filter((row) => row.plan_id)
      .map((row) => ({
        weekday: Number(row.weekday),
        plan_id: row.plan_id,
        ...sessionFieldsBody(row.fields),
      }));
    if (days.length === 0) {
      setError("Szablon musi mieć co najmniej jedną sesję z planem.");
      return;
    }
    await api("/week-templates", {
      method: "POST",
      body: JSON.stringify({ name: templateName, days }),
    });
    await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function assignTemplate(
    id: string,
    weekStart: string,
    athleteId: string,
    groupId: string,
    weeks: number,
  ) {
    return api<{ assigned: number; skipped_weeks: number; weeks: number }>(
      `/week-templates/${id}/assign`,
      {
        method: "POST",
        body: JSON.stringify({
          week_start: weekStart,
          weeks,
          athlete_ids: athleteId ? [athleteId] : [],
          group_id: groupId || null,
        }),
      },
    );
  }

  if (!plans && !error) return <Pending />;
  if (!plans) return <Banner kind="error">{error}</Banner>;
  const dayPlans = plans.filter((plan) => plan.kind === "day");

  return (
    <div className="flex flex-col gap-6">
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Hub planów">
        {([
          ["day", "Dzień"],
          ["library", "Biblioteka"],
          ["templates", "Szablony"],
          ["copy", "Kopiowanie"],
        ] as const).map(([id, label]) => (
          <button
            key={id}
            type="button"
            role="tab"
            aria-selected={hubTab === id}
            onClick={() => setHubTab(id)}
            className={`min-h-11 rounded-full px-4 text-sm font-bold ${hubTab === id ? "bg-accent text-on-accent" : "border border-line text-mute"}`}
          >
            {label}
          </button>
        ))}
      </div>
      {hubTab === "day" ? (
      <>
      <SectionHeading
        eyebrow="Treningi jednodniowe"
        title="Przypisania na dzień"
        hint="Kto trenuje wybranego dnia i według którego planu dnia."
      />
      <PendingSessionsCard />
      <div className="relative">
        <div ref={dateStrip} className="scrollbar-none flex gap-2 overflow-x-auto scroll-smooth pr-10 pb-1">
        {[-1, 0, 1, 2, 3, 4, 5].map((offset) => {
          const iso = shiftDate(todayIso(), offset);
          const active = iso === day;
          return (
            <button
              key={iso}
              type="button"
              onClick={() => setDay(iso)}
              className={`min-h-11 shrink-0 rounded-full px-4 text-sm font-bold transition-all duration-200 ${active ? "bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]" : "border border-line text-mute hover:border-accent/40 hover:text-paper"}`}
            >
              {weekdayPl(iso)}
            </button>
          );
        })}
        </div>
        <div aria-hidden className="pointer-events-none absolute inset-y-0 right-8 w-10 bg-gradient-to-l from-[var(--bg)] to-transparent" />
        <button
          type="button"
          aria-label="Przewiń dni w prawo"
          title="Kolejne dni"
          onClick={() => dateStrip.current?.scrollBy({ left: 220, behavior: "smooth" })}
          className="absolute top-0 right-0 grid min-h-11 min-w-11 place-items-center rounded-full border border-line bg-card text-base font-bold"
        >
          →
        </button>
      </div>
      <Field label={t.athletes}>
        <select className={fieldClass} value={athleteFilter} onChange={(e) => setAthleteFilter(e.target.value)}>
          <option value="">Wszyscy</option>
          {athletes.map((athlete) => (
            <option key={athlete.user_id} value={athlete.user_id}>
              {athlete.display_name}
            </option>
          ))}
        </select>
      </Field>
      <div className="grid gap-3 sm:grid-cols-2">
        {assignments.filter((row) => row.date.slice(0, 10) === day && (!athleteFilter || row.athlete_id === athleteFilter)).length === 0 ? (
          <Empty className="sm:col-span-2" title={t.noTraining} text="Na ten dzień nie ma przypisanego planu. Utwórz plan poniżej albo przypisz szablon tygodnia." action="Utwórz plan" onAction={() => { setError(null); setPlanModal(true); }} />
        ) : null}
        {assignments
          .filter((row) => row.date.slice(0, 10) === day && (!athleteFilter || row.athlete_id === athleteFilter))
          .map((row) => (
            <Card key={row.assignment_id} className="rounded-[24px] border-accent/25 p-4 sm:p-5">
              <div className="mb-2 flex items-center justify-between gap-2">
                <p className="text-lg font-semibold">{row.plan_name}</p>
                <Badge tone="good">Przypisany</Badge>
              </div>
              <p className="text-sm text-mute">{row.display_name}</p>
              <div className="my-2">
                <SessionBadge meta={row} />
              </div>
              <Button
                tone="line"
                onClick={() => {
                  void feedback.confirm("Zarchiwizować to przypisanie?").then(async (ok) => {
                    if (!ok) return;
                    await api(`/assignments/${row.assignment_id}`, { method: "DELETE" });
                    feedback.toast("Zarchiwizowano", () =>
                      void api(`/assignments/${row.assignment_id}/restore`, { method: "POST" }).then(() => reload()),
                    );
                    await reload();
                  });
                }}
              >
                {t.archive}
              </Button>
            </Card>
          ))}
      </div>
      <SessionsCalendarCard athletes={athletes} />
      <LocationStatsCard athletes={athletes} />
      </>
      ) : null}
      {hubTab === "library" ? (
      <>
      <SectionHeading
        eyebrow="Kreator"
        title="Plany dnia"
        hint="Utwórz plan dnia, a potem rozpisz w nim ćwiczenia, serie i obciążenia."
      />
      <div className="flex flex-wrap items-center gap-3">
        <Button onClick={() => { setError(null); setPlanModal(true); }}>
          <Icon name="plus" />
          Nowy plan dnia
        </Button>
        <p className="text-sm text-mute">
          Nazwij plan, a ćwiczenia, serie i obciążenia rozpiszesz w kreatorze planu.
        </p>
      </div>
      <Modal
        open={planModal}
        onClose={() => { if (!creatingPlan) setPlanModal(false); }}
        icon="plans"
        title="Nowy plan dnia"
        hint="Po utworzeniu otworzy się kreator planu — tam dodasz ćwiczenia, serie i obciążenia."
      >
        <form onSubmit={create} className="grid gap-4">
          <Field label="Nazwa nowego planu dnia">
            <input
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Np. Rwanie + przysiad"
            />
          </Field>
          {error ? <Banner kind="error">{error}</Banner> : null}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={creatingPlan}>
              <Icon name="plans" />
              {creatingPlan ? "Tworzenie…" : "Utwórz plan dnia"}
            </Button>
            <Button tone="line" disabled={creatingPlan} onClick={() => setPlanModal(false)}>
              Anuluj
            </Button>
          </div>
        </form>
      </Modal>
      <div className="grid gap-3">
        {dayPlans.map((plan) => (
          <div key={plan.id} className="group flex items-center justify-between gap-3 rounded-[24px] border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] p-4 shadow-[0_16px_40px_-28px_rgba(0,0,0,0.7)] transition-all duration-200 hover:border-accent/40 sm:p-5">
            <span aria-hidden className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text">
              <Icon name="today" />
            </span>
            <Link href={`/plans/${plan.id}`} className="min-w-0 flex-1">
              <p className="truncate text-lg font-semibold sm:text-xl">{plan.name}</p>
              <p className="text-mute">{plCount(plan.item_count, "ćwiczenie", "ćwiczenia", "ćwiczeń")}</p>
            </Link>
            <Button
              tone="line"
              onClick={() => {
                void feedback.confirm(`Zarchiwizować plan ${plan.name}?`).then(async (ok) => {
                  if (!ok) return;
                  await api(`/plans/${plan.id}`, { method: "DELETE" });
                  feedback.toast("Zarchiwizowano", () =>
                    void api(`/plans/${plan.id}/restore`, { method: "POST" }).then(() => reload()),
                  );
                  await reload();
                });
              }}
            >
              {t.archive}
            </Button>
          </div>
        ))}
      </div>
      </>
      ) : null}
      {hubTab === "templates" ? (
      <>
      <SectionHeading
        eyebrow="Tydzień"
        title="Szablony tygodnia"
        hint="Złóż plany dnia w powtarzalny tydzień i przypisuj go zawodnikom lub grupom."
      />
      <Card className="rounded-[24px] p-4 sm:p-6">
        <h3 className="mb-3 text-xl font-bold tracking-[-0.01em]">{t.weekTemplate}</h3>
        <div className="mb-4 flex flex-wrap items-center gap-2">
          <span className="text-sm font-semibold text-mute">Szybki układ:</span>
          {["Pn", "Śr", "Pt"].map((day) => (
            <span key={day} className="rounded-full border border-accent/40 bg-accent/10 px-3 py-1 text-sm font-bold text-accent-text">{day} 15:00</span>
          ))}
          <Button tone="line" onClick={() => setTemplateRows(["1", "3", "5"].map((weekday) => ({
            weekday, plan_id: "", fields: { ...defaultSessionFields, starts_at_time: "15:00" },
          })))}>
            Ustaw Pn / Śr / Pt
          </Button>
        </div>
        <form onSubmit={createTemplate} className="grid gap-3">
          <Field label={t.name}>
            <input className={fieldClass} value={templateName} onChange={(e) => setTemplateName(e.target.value)} />
          </Field>
          <p className="text-sm text-mute">
            Każda sesja ma własny dzień, miejsce i godzinę — tego samego dnia może być kilka
            sesji, np. rano klub, a wieczorem siłownia publiczna (scenariusz 3× klub + 3×
            siłownia).
          </p>
          {templateRows.map((row, index) => (
            <div key={index} className="grid gap-3 rounded-2xl border border-line bg-raised p-4">
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Dzień tygodnia">
                  <select
                    className={fieldClass}
                    value={row.weekday}
                    onChange={(e) =>
                      setTemplateRows((current) =>
                        current.map((item, i) => (i === index ? { ...item, weekday: e.target.value } : item)),
                      )
                    }
                  >
                    {weekdays.map(([weekday, label]) => (
                      <option key={weekday} value={weekday}>
                        {label}
                      </option>
                    ))}
                  </select>
                </Field>
                <Field label="Plan sesji">
                  <select
                    className={fieldClass}
                    value={row.plan_id}
                    onChange={(e) =>
                      setTemplateRows((current) =>
                        current.map((item, i) => (i === index ? { ...item, plan_id: e.target.value } : item)),
                      )
                    }
                  >
                    <option value="">— bez sesji —</option>
                    {dayPlans.map((plan) => (
                      <option key={plan.id} value={plan.id}>
                        {plan.name}
                      </option>
                    ))}
                  </select>
                </Field>
              </div>
              <SessionFieldsPicker
                value={row.fields}
                onChange={(fields) =>
                  setTemplateRows((current) =>
                    current.map((item, i) => (i === index ? { ...item, fields } : item)),
                  )
                }
              />
              <div>
                <Button
                  tone="ghost"
                  onClick={() =>
                    setTemplateRows((current) => current.filter((_, i) => i !== index))
                  }
                >
                  Usuń sesję
                </Button>
              </div>
            </div>
          ))}
          <div className="flex flex-wrap gap-2">
            <Button
              tone="line"
              onClick={() =>
                setTemplateRows((current) => [
                  ...current,
                  {
                    weekday: "1",
                    plan_id: "",
                    fields: {
                      location_type: "public_gym",
                      location_name: "",
                      session_type: "additional",
                      starts_at_time: "19:30",
                    },
                  },
                ])
              }
            >
              Dodaj sesję (np. siłownia publiczna)
            </Button>
            <Button type="submit">{t.save}</Button>
          </div>
        </form>
      </Card>
      {templates.length === 0 ? (
        <Empty
          title="Brak szablonów tygodnia"
          text="Utwórz szablon powyżej: wybierz plany na dni tygodnia, a potem przypiszesz go zawodnikom jednym kliknięciem."
          href="#nowy-plan"
          action="Utwórz plan dnia"
        />
      ) : null}
      {templates.map((template) => (
        <TemplateCard
          key={template.id}
          template={template}
          athletes={athletes}
          groups={groups}
          dayPlans={dayPlans}
          onAssign={assignTemplate}
          onChanged={reload}
        />
      ))}
      </>
      ) : null}
      {hubTab === "copy" ? <CopyWeekCard athletes={athletes} onCopied={reload} /> : null}
    </div>
  );
}
