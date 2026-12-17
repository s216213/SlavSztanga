"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useRef, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { mondayOf as mondayOfWeek, weekLabel } from "@/lib/calendar";
import { plCount } from "@/lib/numbers";
import { t } from "@/lib/i18n/pl";
import {
  LocationStatsCard,
  PendingSessionsCard,
  SessionBadge,
  SessionFieldsPicker,
  SessionsCalendarCard,
  defaultSessionFields,
  sessionFieldsBody,
  type SessionFieldsValue,
} from "@/components/sessions";
import type { Athlete, Group, Plan, PlanListItem, SessionRow, WeekTemplate } from "@/lib/types";

const weekdays = [
  ["1", "Poniedziałek"],
  ["2", "Wtorek"],
  ["3", "Środa"],
  ["4", "Czwartek"],
  ["5", "Piątek"],
  ["6", "Sobota"],
  ["7", "Niedziela"],
] as const;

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
      <PageTitle title={t.plans} hint="Plany przypisane na wybrany dzień" />
      {error ? <Banner kind="error">{error}</Banner> : null}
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
              className={`min-h-11 shrink-0 rounded-full px-4 text-sm font-semibold ${active ? "bg-accent text-on-accent" : "border border-line text-paper"}`}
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
          <Empty className="sm:col-span-2" title={t.noTraining} text="Na ten dzień nie ma przypisanego planu. Utwórz plan poniżej albo przypisz szablon tygodnia." href="#nowy-plan" action="Utwórz plan" />
        ) : null}
        {assignments
          .filter((row) => row.date.slice(0, 10) === day && (!athleteFilter || row.athlete_id === athleteFilter))
          .map((row) => (
            <Card key={row.assignment_id}>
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
      <form id="nowy-plan" onSubmit={create} className="grid items-end gap-3 sm:grid-cols-[1fr_auto]">
        <Field label={t.name}>
          <input className={fieldClass} value={name} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Button type="submit">{t.add}</Button>
      </form>
      <div className="grid gap-3">
        {dayPlans.map((plan) => (
          <div key={plan.id} className="flex items-center justify-between gap-3 rounded-2xl border border-line bg-card p-4 sm:p-5">
            <Link href={`/plans/${plan.id}`} className="min-w-0">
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
      <Card>
        <h2 className="mb-3 text-xl font-semibold">{t.weekTemplate}</h2>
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
      <CopyWeekCard athletes={athletes} onCopied={reload} />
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
      <SessionsCalendarCard athletes={athletes} />
      <LocationStatsCard athletes={athletes} />
    </div>
  );
}

/** Kopiowanie tygodnia przypisań: tydzień źródłowy → docelowy, konflikty pomijane. */
function CopyWeekCard({
  athletes,
  onCopied,
}: {
  athletes: Athlete[];
  onCopied: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [from, setFrom] = useState(() => mondayOfWeek(todayIso()));
  const [to, setTo] = useState(() => shiftDate(mondayOfWeek(todayIso()), 7));
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<string | null>(null);

  async function copy() {
    if (selected.size === 0) return;
    if (from === to) {
      feedback.toast("Tydzień docelowy musi być inny niż źródłowy.");
      return;
    }
    const ok = await feedback.confirm(
      `Skopiować przypisania z tygodnia ${weekLabel(from)} na ${weekLabel(to)} ` +
        `dla ${selected.size} zawodników? Istniejące przypisania tego samego planu zostaną pominięte.`,
    );
    if (!ok) return;
    setBusy(true);
    setResult(null);
    try {
      const data = await api<{ copied: number; skipped: number }>("/assignments/copy-week", {
        method: "POST",
        body: JSON.stringify({ from, to, athlete_ids: [...selected] }),
      });
      const summary =
        data.copied > 0
          ? `Skopiowano ${plCount(data.copied, "przypisanie", "przypisania", "przypisań")} na tydzień ${weekLabel(to)}.`
          : "Brak przypisań do skopiowania w tygodniu źródłowym.";
      const conflicts =
        data.skipped > 0
          ? ` Pominięto ${plCount(data.skipped, "konflikt", "konflikty", "konfliktów")} (plan już przypisany w tygodniu docelowym).`
          : "";
      setResult(summary + conflicts);
      feedback.toast(summary + conflicts);
      await onCopied();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się skopiować tygodnia.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <h2 className="text-xl font-semibold">Kopiuj tydzień przypisań</h2>
      <p className="mt-1 text-sm text-mute">
        Przypisania z tygodnia źródłowego trafią na tydzień docelowy dla zaznaczonych
        zawodników. Konflikty (ten sam plan już przypisany) są pomijane, nic się nie dubluje.
      </p>
      <div className="mt-4 grid gap-3 sm:grid-cols-2">
        <Field label={`Tydzień źródłowy (${weekLabel(from)})`}>
          <input
            className={fieldClass}
            type="date"
            value={from}
            onChange={(e) => setFrom(mondayOfWeek(e.target.value))}
          />
        </Field>
        <Field label={`Tydzień docelowy (${weekLabel(to)})`}>
          <input
            className={fieldClass}
            type="date"
            value={to}
            onChange={(e) => setTo(mondayOfWeek(e.target.value))}
          />
        </Field>
      </div>
      <div className="mt-3 flex flex-wrap gap-2">
        <Button
          tone="line"
          onClick={() => {
            setFrom(mondayOfWeek(todayIso()));
            setTo(shiftDate(mondayOfWeek(todayIso()), 7));
          }}
        >
          Ten tydzień → następny
        </Button>
        <Button
          tone="line"
          onClick={() => {
            setFrom(shiftDate(mondayOfWeek(todayIso()), -7));
            setTo(mondayOfWeek(todayIso()));
          }}
        >
          Poprzedni tydzień → ten
        </Button>
        <Button
          tone="ghost"
          onClick={() =>
            setSelected(
              selected.size === athletes.length
                ? new Set()
                : new Set(athletes.map((athlete) => athlete.user_id)),
            )
          }
        >
          {selected.size === athletes.length && athletes.length > 0
            ? "Odznacz wszystkich"
            : "Zaznacz wszystkich"}
        </Button>
      </div>
      {athletes.length === 0 ? (
        <p className="mt-3 text-sm text-mute">Brak zawodników do skopiowania przypisań.</p>
      ) : (
        <div className="mt-3 grid gap-2 sm:grid-cols-2">
          {athletes.map((athlete) => {
            const checked = selected.has(athlete.user_id);
            return (
              <label
                key={athlete.user_id}
                className={`flex min-h-11 cursor-pointer items-center gap-3 rounded-xl border px-3 py-2 ${checked ? "border-accent bg-raised" : "border-line"}`}
              >
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={(e) =>
                    setSelected((current) => {
                      const next = new Set(current);
                      if (e.target.checked) next.add(athlete.user_id);
                      else next.delete(athlete.user_id);
                      return next;
                    })
                  }
                />
                <span className="min-w-0">
                  <span className="block truncate font-medium">{athlete.display_name}</span>
                  {athlete.group_name ? (
                    <span className="block text-xs text-faint">{athlete.group_name}</span>
                  ) : null}
                </span>
                {checked ? <Badge tone="good">Wybrany</Badge> : null}
              </label>
            );
          })}
        </div>
      )}
      <div className="mt-4 flex flex-wrap items-center gap-3">
        <Button disabled={busy || selected.size === 0 || from === to} onClick={() => void copy()}>
          {busy ? "Kopiowanie…" : `Kopiuj tydzień (${selected.size})`}
        </Button>
        {selected.size === 0 ? (
          <p className="text-xs text-faint">Zaznacz zawodników, którym kopiujesz przypisania.</p>
        ) : null}
        {from === to ? (
          <p className="text-xs text-danger">Tydzień docelowy musi być inny niż źródłowy.</p>
        ) : null}
      </div>
      {result ? <p className="mt-3 text-sm text-good">{result}</p> : null}
    </Card>
  );
}

/** Szablon tygodnia: układ dni, edycja, duplikowanie, usuwanie i przypisywanie. */
function TemplateCard({
  template,
  athletes,
  groups,
  dayPlans,
  onAssign,
  onChanged,
}: {
  template: WeekTemplate;
  athletes: Athlete[];
  groups: Group[];
  dayPlans: PlanListItem[];
  onAssign: (
    id: string,
    weekStart: string,
    athleteId: string,
    groupId: string,
    weeks: number,
  ) => Promise<{ assigned: number; skipped_weeks: number; weeks: number }>;
  onChanged: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [weekStart, setWeekStart] = useState(() => mondayOfWeek(todayIso()));
  const [weeks, setWeeks] = useState(4);
  const [preview, setPreview] = useState<
    { date: string; plan_name: string; location_label: string; starts_at_time: string | null }[] | null
  >(null);
  const [athleteId, setAthleteId] = useState("");
  const [groupId, setGroupId] = useState("");
  const [info, setInfo] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [editName, setEditName] = useState(template.name);
  const [editRows, setEditRows] = useState(() =>
    template.days.map((day) => ({
      weekday: String(day.weekday),
      plan_id: day.plan_id,
      fields: {
        location_type: day.location_type ?? "club",
        location_name: day.location_name ?? "",
        session_type: day.session_type ?? "club",
        starts_at_time: day.starts_at_time ?? "",
      } as SessionFieldsValue,
    })),
  );
  const [busy, setBusy] = useState<string | null>(null);

  async function saveEdit(event: FormEvent) {
    event.preventDefault();
    const days = editRows
      .filter((row) => row.plan_id)
      .map((row) => ({
        weekday: Number(row.weekday),
        plan_id: row.plan_id,
        ...sessionFieldsBody(row.fields),
      }));
    if (days.length === 0) {
      feedback.toast("Szablon musi mieć co najmniej jedną sesję z planem.");
      return;
    }
    setBusy("edit");
    try {
      await api(`/week-templates/${template.id}`, {
        method: "PATCH",
        body: JSON.stringify({ name: editName, days }),
      });
      feedback.toast(`Zapisano szablon „${editName}”.`);
      setEditing(false);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać szablonu.");
    } finally {
      setBusy(null);
    }
  }

  async function duplicate() {
    setBusy("copy");
    try {
      await api(`/week-templates/${template.id}/copy`, {
        method: "POST",
        body: JSON.stringify({}),
      });
      feedback.toast(`Zduplikowano szablon „${template.name} (kopia)”.`);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zduplikować szablonu.");
    } finally {
      setBusy(null);
    }
  }

  async function remove() {
    const ok = await feedback.confirm(
      `Usunąć szablon „${template.name}”? Przypisania już utworzone z tego szablonu zostają bez zmian.`,
    );
    if (!ok) return;
    setBusy("delete");
    try {
      await api(`/week-templates/${template.id}`, { method: "DELETE" });
      feedback.toast(`Usunięto szablon „${template.name}”.`);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć szablonu.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-lg font-semibold">{template.name}</h3>
          <p className="text-sm text-mute">
            {plCount(template.days.length, "dzień treningowy", "dni treningowe", "dni treningowych")}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button tone="line" disabled={busy != null} onClick={() => setEditing((value) => !value)}>
            {editing ? "Ukryj edycję" : "Edytuj"}
          </Button>
          <Button tone="line" disabled={busy != null} onClick={() => void duplicate()}>
            {busy === "copy" ? "Duplikowanie…" : "Duplikuj"}
          </Button>
          <Button tone="danger" disabled={busy != null} onClick={() => void remove()}>
            {busy === "delete" ? "Usuwanie…" : "Usuń"}
          </Button>
        </div>
      </div>
      <div className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {weekdays.map(([weekday, label]) => {
          const daySessions = template.days.filter((row) => row.weekday === Number(weekday));
          return (
            <div
              key={weekday}
              className={`rounded-xl border px-3 py-2 ${daySessions.length ? "border-accent/40 bg-raised" : "border-line opacity-60"}`}
            >
              <p className="text-xs font-semibold tracking-wide text-faint uppercase">{label}</p>
              {daySessions.length === 0 ? (
                <p className="truncate text-sm font-medium">Odpoczynek</p>
              ) : (
                daySessions.map((day, index) => (
                  <div key={index} className="mt-1">
                    <p className="truncate text-sm font-medium">{day.plan_name}</p>
                    <SessionBadge meta={day} />
                  </div>
                ))
              )}
            </div>
          );
        })}
      </div>
      {editing ? (
        <form onSubmit={saveEdit} className="mt-4 grid gap-3 rounded-2xl border border-line bg-raised p-4">
          <Field label="Nazwa szablonu">
            <input
              className={fieldClass}
              value={editName}
              onChange={(e) => setEditName(e.target.value)}
              required
              minLength={2}
              maxLength={80}
            />
          </Field>
          {editRows.map((row, index) => (
            <div key={index} className="grid gap-3 rounded-2xl border border-line bg-card p-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Dzień tygodnia">
                  <select
                    className={fieldClass}
                    value={row.weekday}
                    onChange={(e) =>
                      setEditRows((current) =>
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
                      setEditRows((current) =>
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
                  setEditRows((current) =>
                    current.map((item, i) => (i === index ? { ...item, fields } : item)),
                  )
                }
              />
              <div>
                <Button
                  tone="ghost"
                  onClick={() => setEditRows((current) => current.filter((_, i) => i !== index))}
                >
                  Usuń sesję
                </Button>
              </div>
            </div>
          ))}
          <div>
            <Button
              tone="line"
              onClick={() =>
                setEditRows((current) => [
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
              Dodaj sesję
            </Button>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy != null}>
              {busy === "edit" ? "Zapisywanie…" : "Zapisz szablon"}
            </Button>
            <Button tone="ghost" onClick={() => setEditing(false)}>
              Anuluj
            </Button>
          </div>
        </form>
      ) : null}
      <div className="mt-4 grid items-end gap-3 sm:grid-cols-4">
        <Field label={`Poniedziałek tygodnia (${weekLabel(weekStart)})`}>
          <input
            className={fieldClass}
            type="date"
            value={weekStart}
            onChange={(e) => setWeekStart(mondayOfWeek(e.target.value))}
          />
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
        <Field label="Liczba tygodni (1–16)">
          <input
            className={fieldClass}
            type="number"
            min={1}
            max={16}
            value={weeks}
            onChange={(e) => setWeeks(Math.min(16, Math.max(1, Number(e.target.value) || 1)))}
          />
        </Field>
        <Button
          tone="line"
          onClick={() => {
            setInfo(null);
            void api<{
              sessions: {
                date: string;
                plan_name: string;
                location_label: string;
                starts_at_time: string | null;
              }[];
            }>(`/week-templates/${template.id}/preview`, {
              method: "POST",
              body: JSON.stringify({ week_start: weekStart, weeks }),
            })
              .then((data) => setPreview(data.sessions))
              .catch((err: unknown) => setInfo(err instanceof Error ? err.message : t.error));
          }}
        >
          Podgląd dat
        </Button>
        <Button
          onClick={() => {
            setInfo(null);
            void onAssign(template.id, weekStart, athleteId, groupId, weeks)
              .then((result) => {
                const skipped = result.skipped_weeks
                  ? ` Pominięto ${result.skipped_weeks} tygodni już przypisanych (anty-duplikat).`
                  : "";
                setInfo(
                  `Przypisano ${result.assigned} sesji na ${result.weeks} tygodni. Zawodnik dostał jedno powiadomienie zbiorcze.${skipped}`,
                );
                feedback.toast(`Przypisano szablon „${template.name}”: ${result.assigned} sesji.`);
              })
              .catch((err: unknown) => setInfo(err instanceof Error ? err.message : t.error));
          }}
        >
          {t.assign} na {weeks} tyg.
        </Button>
      </div>
      {preview ? (
        <div className="mt-3 max-h-64 overflow-y-auto rounded-2xl border border-line bg-raised p-3">
          <p className="mb-2 text-sm font-semibold">
            Podgląd: {preview.length} sesji od {weekStart} ({weeks} tygodni)
          </p>
          <ul className="grid gap-1 text-sm text-mute sm:grid-cols-2">
            {preview.map((row, index) => (
              <li key={index}>
                {row.date} · {row.plan_name} · {row.location_label}
                {row.starts_at_time ? ` · ${row.starts_at_time}` : ""}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      {info ? <p className="mt-2 text-good">{info}</p> : null}
    </Card>
  );
}
