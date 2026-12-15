"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { Athlete, Group, Plan, PlanListItem, WeekTemplate } from "@/lib/types";

export function PlansScreen() {
  const router = useRouter();
  const [plans, setPlans] = useState<PlanListItem[] | null>(null);
  const [templates, setTemplates] = useState<WeekTemplate[]>([]);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [day, setDay] = useState(todayIso());
  const [athleteFilter, setAthleteFilter] = useState("");
  const [assignments, setAssignments] = useState<{ id: string; plan_name: string; athlete_id: string; display_name: string; date: string }[]>([]);
  const [name, setName] = useState("");
  const [templateName, setTemplateName] = useState("Tydzień A");
  const [days, setDays] = useState({ "1": "", "3": "", "5": "" });
  const [error, setError] = useState<string | null>(null);

  function reload() {
    return Promise.all([
      api<PlanListItem[]>("/plans"),
      api<WeekTemplate[]>("/week-templates"),
      api<Athlete[]>("/athletes"),
      api<Group[]>("/groups"),
      api<{ assignments: { id: string; plan_name: string; athlete_id: string; display_name: string; date: string }[] }>("/assignments"),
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
      api<{ assignments: { id: string; plan_name: string; athlete_id: string; display_name: string; date: string }[] }>("/assignments"),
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
    try {
      const plan = await api<Plan>("/plans", {
        method: "POST",
        body: JSON.stringify({ name, kind: "day" }),
      });
      router.push(`/plans/${plan.id}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function createTemplate(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
    await api("/week-templates", {
      method: "POST",
      body: JSON.stringify({
        name: templateName,
        days: (["1", "3", "5"] as const)
          .filter((weekday) => days[weekday])
          .map((weekday) => ({ weekday: Number(weekday), plan_id: days[weekday] })),
      }),
    });
    await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function assignTemplate(id: string, weekStart: string, athleteId: string, groupId: string) {
    await api(`/week-templates/${id}/assign`, {
      method: "POST",
      body: JSON.stringify({
        week_start: weekStart,
        athlete_ids: athleteId ? [athleteId] : [],
        group_id: groupId || null,
      }),
    });
  }

  if (!plans && !error) return <Pending />;
  if (!plans) return <Banner kind="error">{error}</Banner>;
  const dayPlans = plans.filter((plan) => plan.kind === "day");

  return (
    <div className="flex flex-col gap-6">
      <PageTitle title={t.plans} hint="Plany przypisane na wybrany dzień" />
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="flex gap-2 overflow-x-auto pb-1">
        {[-1, 0, 1, 2, 3, 4, 5].map((offset) => {
          const iso = shiftDate(todayIso(), offset);
          const active = iso === day;
          return (
            <button
              key={iso}
              type="button"
              onClick={() => setDay(iso)}
              className={`min-h-11 shrink-0 rounded-full px-4 text-sm font-semibold ${active ? "bg-accent text-on-accent" : "border border-line text-paper"}`}
            >
              {weekdayPl(iso)}
            </button>
          );
        })}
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
          <Empty title={t.noTraining} text="Na ten dzień nie ma przypisanego planu." />
        ) : null}
        {assignments
          .filter((row) => row.date.slice(0, 10) === day && (!athleteFilter || row.athlete_id === athleteFilter))
          .map((row) => (
            <Card key={row.id}>
              <div className="mb-2 flex items-center justify-between gap-2">
                <p className="text-lg font-semibold">{row.plan_name}</p>
                <Badge tone="good">Przypisany</Badge>
              </div>
              <p className="text-sm text-mute">{row.display_name}</p>
            </Card>
          ))}
      </div>
      <form onSubmit={create} className="flex flex-wrap items-end gap-3">
        <Field label={t.name}>
          <input className={fieldClass} value={name} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Button type="submit">{t.add}</Button>
      </form>
      <div className="grid gap-3">
        {dayPlans.map((plan) => (
          <Link key={plan.id} href={`/plans/${plan.id}`} className="rounded-2xl border border-line bg-card p-5">
            <p className="text-xl font-semibold">{plan.name}</p>
            <p className="text-mute">{plan.item_count} ćwiczeń</p>
          </Link>
        ))}
      </div>
      <Card>
        <h2 className="mb-3 text-xl font-semibold">{t.weekTemplate}</h2>
        <form onSubmit={createTemplate} className="grid gap-3">
          <Field label={t.name}>
            <input className={fieldClass} value={templateName} onChange={(e) => setTemplateName(e.target.value)} />
          </Field>
          {(
            [
              ["1", t.monday],
              ["3", t.wednesday],
              ["5", t.friday],
            ] as const
          ).map(([weekday, label]) => (
            <Field key={weekday} label={label}>
              <select className={fieldClass} value={days[weekday]} onChange={(e) => setDays({ ...days, [weekday]: e.target.value })}>
                <option value="">—</option>
                {dayPlans.map((plan) => (
                  <option key={plan.id} value={plan.id}>
                    {plan.name}
                  </option>
                ))}
              </select>
            </Field>
          ))}
          <Button type="submit">{t.save}</Button>
        </form>
      </Card>
      {templates.map((template) => (
        <TemplateAssign
          key={template.id}
          template={template}
          athletes={athletes}
          groups={groups}
          onAssign={assignTemplate}
        />
      ))}
    </div>
  );
}

function TemplateAssign({
  template,
  athletes,
  groups,
  onAssign,
}: {
  template: WeekTemplate;
  athletes: Athlete[];
  groups: Group[];
  onAssign: (id: string, weekStart: string, athleteId: string, groupId: string) => Promise<void>;
}) {
  const [weekStart, setWeekStart] = useState(todayIso());
  const [athleteId, setAthleteId] = useState("");
  const [groupId, setGroupId] = useState("");
  const [info, setInfo] = useState<string | null>(null);
  return (
    <Card>
      <h3 className="text-lg font-semibold">{template.name}</h3>
      <p className="mb-3 text-mute">{template.days.map((day) => day.plan_name).join(" · ")}</p>
      <div className="flex flex-wrap items-end gap-3">
        <Field label="Poniedziałek tygodnia">
          <input className={fieldClass} type="date" value={weekStart} onChange={(e) => setWeekStart(e.target.value)} />
        </Field>
        <Field label={t.athlete}>
          <select className={fieldClass} value={athleteId} onChange={(e) => setAthleteId(e.target.value)}>
            <option value="">—</option>
            {athletes.map((athlete) => (
              <option key={athlete.user_id} value={athlete.user_id}>
                {athlete.display_name}
              </option>
            ))}
          </select>
        </Field>
        <Field label={t.group}>
          <select className={fieldClass} value={groupId} onChange={(e) => setGroupId(e.target.value)}>
            <option value="">—</option>
            {groups.map((group) => (
              <option key={group.id} value={group.id}>
                {group.name}
              </option>
            ))}
          </select>
        </Field>
        <Button
          onClick={() => {
            setInfo(null);
            void onAssign(template.id, weekStart, athleteId, groupId)
              .then(() => setInfo(t.saved))
              .catch((err: unknown) => setInfo(err instanceof Error ? err.message : t.error));
          }}
        >
          {t.assign}
        </Button>
      </div>
      {info ? <p className="mt-2 text-good">{info}</p> : null}
    </Card>
  );
}
