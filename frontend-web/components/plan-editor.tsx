"use client";

import {
  DndContext,
  PointerSensor,
  closestCenter,
  useSensor,
  useSensors,
  type DragEndEvent,
} from "@dnd-kit/core";
import {
  SortableContext,
  arrayMove,
  useSortable,
  verticalListSortingStrategy,
} from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { Barbell } from "@/components/premium";
import {
  SessionFieldsPicker,
  defaultSessionFields,
  sessionFieldsBody,
  type SessionFieldsValue,
} from "@/components/sessions";
import { api } from "@/lib/api";
import { formatKg, shiftDate, todayIso } from "@/lib/format";
import { categories, t } from "@/lib/i18n/pl";
import { parseKg, parsePercent, parsePositiveInt } from "@/lib/numbers";
import type { Athlete, Exercise, Group, Plan, RecordsView } from "@/lib/types";

function planHidden(visibility: string, date: string) {
  const today = todayIso();
  if (visibility === "full_week" || date === today) return false;
  if (visibility === "today_only") return true;
  if (date !== shiftDate(today, 1)) return true;
  const hour = Number(
    new Intl.DateTimeFormat("en-GB", { timeZone: "Europe/Warsaw", hour: "2-digit", hourCycle: "h23" }).format(new Date()),
  );
  return hour < 18;
}

type Draft = {
  key: string;
  exercise_id: string;
  exercise_name: string;
  sets: string;
  reps: string;
  load_type: "kg" | "percent";
  load_value: string;
  percent_exercise_id: string;
  rest_seconds: string;
  notes: string;
  tempo: string;
  complex_key: string;
  section: "warmup" | "main";
};

function fromPlan(plan: Plan): Draft[] {
  return plan.items.map((item) => ({
    key: item.id,
    exercise_id: item.exercise_id,
    exercise_name: item.exercise_name,
    sets: String(item.sets),
    reps: String(item.reps),
    load_type: item.load_type === "percent" ? "percent" : "kg",
    load_value: String(item.load_value),
    percent_exercise_id: item.percent_exercise_id ?? item.exercise_id,
    rest_seconds: String(item.rest_seconds),
    notes: item.notes,
    tempo: item.tempo ?? "",
    complex_key: item.complex_key ?? "",
    section: item.section === "warmup" ? "warmup" : "main",
  }));
}

function previewKg(draft: Draft, exercises: Exercise[], prs: Record<string, number> | null) {
  if (!prs || draft.load_type !== "percent") return null;
  const percent = Number(draft.load_value.replace(",", "."));
  const source = exercises.find((exercise) => exercise.id === draft.percent_exercise_id);
  const lift = source?.record_lift;
  if (!lift || prs[lift] == null || !Number.isFinite(percent)) return "Brak rekordu tego boju u wybranego zawodnika";
  const kg = Math.round(((prs[lift] * percent) / 100) / 2.5) * 2.5;
  return `= ${formatKg(kg)} kg`;
}

function SortableRow({
  draft,
  exercises,
  errors,
  preview,
  barKg,
  onChange,
  onRemove,
}: {
  draft: Draft;
  exercises: Exercise[];
  errors: Record<string, string>;
  preview: string | null;
  barKg: number;
  onChange: (patch: Partial<Draft>) => void;
  onRemove: () => void;
}) {
  const { attributes, listeners, setNodeRef, transform, transition } = useSortable({ id: draft.key });
  return (
    <div
      ref={setNodeRef}
      style={{ transform: CSS.Transform.toString(transform), transition }}
      className="rounded-2xl border border-line bg-card p-4"
    >
      <div className="mb-3 flex items-center justify-between gap-3">
        <button type="button" className="cursor-grab text-mute" aria-label="Zmień kolejność" {...attributes} {...listeners}>
          ⋮⋮
        </button>
        <p className="flex-1 text-lg font-semibold">{draft.exercise_name}</p>
        <button type="button" className="text-sm text-mute" onClick={onRemove}>
          {t.archive}
        </button>
      </div>
      <div className="grid gap-3 sm:grid-cols-3">
        <Field label={t.sets} error={errors.sets}>
          <input className={fieldClass} inputMode="numeric" value={draft.sets} onChange={(e) => onChange({ sets: e.target.value })} />
        </Field>
        <Field label={t.reps} error={errors.reps}>
          <input className={fieldClass} inputMode="numeric" value={draft.reps} onChange={(e) => onChange({ reps: e.target.value })} />
        </Field>
        <Field label={t.rest} error={errors.rest}>
          <input className={fieldClass} inputMode="numeric" value={draft.rest_seconds} onChange={(e) => onChange({ rest_seconds: e.target.value })} />
        </Field>
        <Field label={t.load}>
          <select className={fieldClass} value={draft.load_type} onChange={(e) => onChange({ load_type: e.target.value as Draft["load_type"] })}>
            <option value="kg">{t.kg}</option>
            <option value="percent">{t.percent}</option>
          </select>
        </Field>
        <Field label={draft.load_type === "percent" ? "%" : t.kg} error={errors.load}>
          <input className={fieldClass} inputMode="decimal" value={draft.load_value} onChange={(e) => onChange({ load_value: e.target.value })} />
          {preview ? <span className="text-sm font-semibold text-accent-text">{preview}</span> : null}
        </Field>
        {draft.load_type === "percent" ? (
          <Field label={t.sourceExercise}>
            <select className={fieldClass} value={draft.percent_exercise_id} onChange={(e) => onChange({ percent_exercise_id: e.target.value })}>
              {exercises.map((exercise) => (
                <option key={exercise.id} value={exercise.id}>
                  {exercise.name}
                </option>
              ))}
            </select>
          </Field>
        ) : null}
        <Field label="Sekcja planu dnia">
          <select
            className={fieldClass}
            value={draft.section}
            onChange={(e) => onChange({ section: e.target.value as Draft["section"] })}
          >
            <option value="warmup">Rozgrzewka</option>
            <option value="main">Trening główny</option>
          </select>
        </Field>
        <Field label="Tempo">
          <input className={fieldClass} value={draft.tempo} placeholder="np. 21X1" onChange={(e) => onChange({ tempo: e.target.value })} />
        </Field>
        <Field label="Kompleks">
          <input className={fieldClass} value={draft.complex_key} placeholder="A" onChange={(e) => onChange({ complex_key: e.target.value })} />
        </Field>
        <Field label={t.note}>
          <input className={fieldClass} value={draft.notes} onChange={(e) => onChange({ notes: e.target.value })} />
        </Field>
      </div>
      {(() => {
        const kg =
          draft.load_type === "kg"
            ? Number(draft.load_value.replace(",", "."))
            : preview?.startsWith("=")
              ? Number(preview.replace("=", "").replace("kg", "").trim().replace(",", "."))
              : NaN;
        return Number.isFinite(kg) && kg >= barKg ? (
          <div className="mt-2 border-t border-line pt-2">
            <Barbell totalKg={kg} barKg={barKg} />
          </div>
        ) : null;
      })()}
    </div>
  );
}

export function PlanEditor({ id }: { id: string }) {
  const router = useRouter();
  const [plan, setPlan] = useState<Plan | null>(null);
  const [items, setItems] = useState<Draft[]>([]);
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [picked, setPicked] = useState("");
  const [selected, setSelected] = useState<string[]>([]);
  const [loadedPrs, setLoadedPrs] = useState<{ id: string; values: Record<string, number> } | null>(null);
  const [groupId, setGroupId] = useState("");
  const [date, setDate] = useState(todayIso);
  const [sessionFields, setSessionFields] = useState<SessionFieldsValue>(defaultSessionFields);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, Record<string, string>>>({});
  const feedback = useFeedback();
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }));
  const [barKg, setBarKg] = useState(20);
  const previewId = selected.length === 1 ? selected[0] : null;
  const prs = loadedPrs?.id === previewId ? loadedPrs.values : null;

  useEffect(() => {
    if (!previewId) return;
    let live = true;
    api<RecordsView>(`/records?athlete_id=${previewId}`)
      .then((data) => {
        if (!live) return;
        const next: Record<string, number> = {};
        for (const key of ["snatch", "clean_and_jerk", "back_squat", "front_squat", "deadlift"] as const) {
          const value = data.current[key];
          if (value != null) next[key] = value;
        }
        setLoadedPrs({ id: previewId, values: next });
      })
      .catch(() => {
        if (live) setLoadedPrs({ id: previewId, values: {} });
      });
    return () => {
      live = false;
    };
  }, [previewId]);

  useEffect(() => {
    let live = true;
    Promise.all([
      api<Plan>(`/plans/${id}`),
      api<Exercise[]>("/exercises"),
      api<Athlete[]>("/athletes"),
      api<Group[]>("/groups"),
    ])
      .then(([nextPlan, nextExercises, nextAthletes, nextGroups]) => {
        if (!live) return;
        setPlan(nextPlan);
        setItems(fromPlan(nextPlan));
        setExercises(nextExercises);
        setAthletes(nextAthletes);
        setGroups(nextGroups);
        setPicked(nextExercises[0]?.id ?? "");
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [id]);

  function onDragEnd(event: DragEndEvent) {
    const { active, over } = event;
    if (!over || active.id === over.id) return;
    setItems((current) => {
      const from = current.findIndex((item) => item.key === active.id);
      const to = current.findIndex((item) => item.key === over.id);
      return arrayMove(current, from, to);
    });
  }

  async function save() {
    setError(null);
    const nextErrors: Record<string, Record<string, string>> = {};
    const payload = [];
    for (const item of items) {
      const errors: Record<string, string> = {};
      const sets = parsePositiveInt(item.sets, "Serie", 1, 50);
      const reps = parsePositiveInt(item.reps, "Powtórzenia", 1, 100);
      const rest = parsePositiveInt(item.rest_seconds || "0", "Przerwa", 0, 3600);
      const same = !item.percent_exercise_id || item.percent_exercise_id === item.exercise_id;
      const load =
        item.load_type === "percent"
          ? parsePercent(item.load_value, same)
          : parseKg(item.load_value, "Obciążenie", 0.5, 500);
      if ("error" in sets) errors.sets = sets.error;
      if ("error" in reps) errors.reps = reps.error;
      if ("error" in rest) errors.rest = rest.error;
      if ("error" in load) errors.load = load.error;
      if (Object.keys(errors).length) nextErrors[item.key] = errors;
      else if (!("error" in sets) && !("error" in reps) && !("error" in rest) && !("error" in load)) {
        payload.push({ item, sets: sets.value, reps: reps.value, rest: rest.value, load: load.value, same });
      }
    }
    setFieldErrors(nextErrors);
    if (Object.keys(nextErrors).length) {
      setError("Popraw pola oznaczone na czerwono.");
      return;
    }
    const heavy = payload.find((row) => row.item.load_type === "percent" && row.load > 100);
    if (heavy) {
      const source = exercises.find((exercise) => exercise.id === heavy.item.percent_exercise_id);
      const ok = await feedback.confirm(
        `${heavy.load}% ${heavy.same ? "tego samego ćwiczenia" : (source?.name ?? "innego ćwiczenia")} jest powyżej rekordu. Zapisać?`,
      );
      if (!ok) return;
    }
    try {
      const next = await api<Plan>(`/plans/${id}/items`, {
        method: "PUT",
        body: JSON.stringify({
          items: payload.map((row) => ({
            exercise_id: row.item.exercise_id,
            sets: row.sets,
            reps: row.reps,
            load_type: row.item.load_type,
            load_value: row.load,
            percent_exercise_id: row.item.load_type === "percent" ? row.item.percent_exercise_id : null,
            rest_seconds: row.rest,
            notes: row.item.notes,
            tempo: row.item.tempo,
            complex_key: row.item.complex_key,
            section: row.item.section,
          })),
        }),
      });
      setPlan(next);
      setItems(fromPlan(next));
      setInfo(t.saved);
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function assign() {
    setError(null);
    setInfo(null);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) {
      setError("Data ma mieć format RRRR-MM-DD");
      return;
    }
    if (selected.length === 0 && !groupId) {
      setError("Wskaż zawodnika albo grupę");
      return;
    }
    const hidden = athletes.filter((athlete) => selected.includes(athlete.user_id) && planHidden(athlete.plan_visibility, date));
    if (hidden.length) {
      const ok = await feedback.confirm(
        `Plan na ${date} będzie ukryty dla: ${hidden.map((athlete) => athlete.display_name).join(", ")} (widoczność planu). Przypisać mimo to?`,
      );
      if (!ok) return;
    }
    try {
      const result = await api<{ assigned: number }>(`/plans/${id}/assign`, {
        method: "POST",
        body: JSON.stringify({
          date,
          athlete_ids: selected,
          group_id: groupId || null,
          ...sessionFieldsBody(sessionFields),
        }),
      });
      const warn = hidden.length
        ? ` Plan jest ukryty dla: ${hidden.map((athlete) => athlete.display_name).join(", ")}.`
        : "";
      setInfo(`Przypisano: ${result.assigned}.${warn}`);
      feedback.toast(`Przypisano: ${result.assigned}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function copy() {
    setError(null);
    try {
      const next = await api<Plan>(`/plans/${id}/copy`, { method: "POST", body: "{}" });
      router.push(`/plans/${next.id}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error && !plan) return <Banner kind="error">{error}</Banner>;
  if (!plan) return <Pending />;

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={plan.name} hint={plan.notes} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Card>
        <div className="grid items-end gap-3 sm:grid-cols-[1fr_auto]">
          <Field label={t.dictionary}>
            <select className={fieldClass} value={picked} onChange={(e) => setPicked(e.target.value)}>
              {exercises.map((exercise) => (
                <option key={exercise.id} value={exercise.id}>
                  {exercise.name} · {categories[exercise.category] ?? exercise.category}
                </option>
              ))}
            </select>
          </Field>
          <Button
            onClick={() => {
              const exercise = exercises.find((item) => item.id === picked);
              if (!exercise) return;
              setItems((current) => [
                ...current,
                {
                  key: crypto.randomUUID(),
                  exercise_id: exercise.id,
                  exercise_name: exercise.name,
                  sets: "3",
                  reps: "3",
                  load_type: "kg",
                  load_value: "20",
                  percent_exercise_id: exercise.id,
                  rest_seconds: "120",
                  notes: "",
                  tempo: "",
                  complex_key: "",
                  section: "main",
                },
              ]);
            }}
          >
            {t.add}
          </Button>
        </div>
      </Card>
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <span className="text-mute">Podgląd talerzy · gryf:</span>
        {[20, 15].map((bar) => (
          <button
            key={bar}
            type="button"
            aria-pressed={barKg === bar}
            onClick={() => setBarKg(bar)}
            className={`min-h-11 rounded-full px-4 font-semibold ${barKg === bar ? "bg-accent text-on-accent" : "border border-line"}`}
          >
            {bar} kg{bar === 20 ? " (męski)" : " (damski)"}
          </button>
        ))}
        <span className="text-faint">Przeciągnij ⋮⋮, aby zmienić kolejność ćwiczeń.</span>
      </div>
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={items.map((item) => item.key)} strategy={verticalListSortingStrategy}>
          <div className="flex flex-col gap-3">
            {items.map((draft) => (
              <SortableRow
                key={draft.key}
                draft={draft}
                exercises={exercises}
                preview={previewKg(draft, exercises, prs)}
                barKg={barKg}
                errors={fieldErrors[draft.key] ?? {}}
                onChange={(patch) =>
                  setItems((current) => current.map((item) => (item.key === draft.key ? { ...item, ...patch } : item)))
                }
                onRemove={() => setItems((current) => current.filter((item) => item.key !== draft.key))}
              />
            ))}
          </div>
        </SortableContext>
      </DndContext>
      <div className="flex gap-3">
        <Button onClick={() => void save()}>{t.save}</Button>
        <Button tone="line" onClick={() => void copy()}>
          {t.copy}
        </Button>
      </div>
      <Card>
        <h2 className="mb-3 text-xl font-semibold">{t.assign}</h2>
        <div className="flex flex-col gap-3">
          <Field label={t.date}>
            <input className={fieldClass} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          </Field>
          <SessionFieldsPicker value={sessionFields} onChange={setSessionFields} />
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
          <fieldset>
            <legend className="mb-2 text-sm text-mute">{t.athletes}</legend>
            <div className="grid gap-2">
              {athletes.map((athlete) => (
                <label key={athlete.user_id} className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={selected.includes(athlete.user_id)}
                    onChange={(event) =>
                      setSelected((current) =>
                        event.target.checked
                          ? [...current, athlete.user_id]
                          : current.filter((item) => item !== athlete.user_id),
                      )
                    }
                  />
                  {athlete.display_name}
                </label>
              ))}
            </div>
          </fieldset>
          <Button onClick={() => void assign()}>{t.assign}</Button>
        </div>
      </Card>
    </div>
  );
}
