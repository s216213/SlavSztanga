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
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { categories, lifts, t } from "@/lib/i18n/pl";
import type { Athlete, Exercise, Group, Plan } from "@/lib/types";

type Draft = {
  key: string;
  exercise_id: string;
  exercise_name: string;
  sets: number;
  reps: number;
  load_type: "kg" | "percent";
  load_value: number;
  percent_basis: string;
  rest_seconds: number;
  notes: string;
};

function fromPlan(plan: Plan): Draft[] {
  return plan.items.map((item) => ({
    key: item.id,
    exercise_id: item.exercise_id,
    exercise_name: item.exercise_name,
    sets: item.sets,
    reps: item.reps,
    load_type: item.load_type === "percent" ? "percent" : "kg",
    load_value: item.load_value,
    percent_basis: item.percent_basis ?? "",
    rest_seconds: item.rest_seconds,
    notes: item.notes,
  }));
}

function SortableRow({
  draft,
  onChange,
  onRemove,
}: {
  draft: Draft;
  onChange: (patch: Partial<Draft>) => void;
  onRemove: () => void;
}) {
  const { attributes, listeners, setNodeRef, transform, transition } = useSortable({ id: draft.key });
  return (
    <div
      ref={setNodeRef}
      style={{ transform: CSS.Transform.toString(transform), transition }}
      className="rounded-3xl border border-line bg-card p-4"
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
        <Field label={t.sets}>
          <input className={fieldClass} inputMode="numeric" value={draft.sets} onChange={(e) => onChange({ sets: Number(e.target.value) })} />
        </Field>
        <Field label={t.reps}>
          <input className={fieldClass} inputMode="numeric" value={draft.reps} onChange={(e) => onChange({ reps: Number(e.target.value) })} />
        </Field>
        <Field label={t.rest}>
          <input className={fieldClass} inputMode="numeric" value={draft.rest_seconds} onChange={(e) => onChange({ rest_seconds: Number(e.target.value) })} />
        </Field>
        <Field label={t.load}>
          <select className={fieldClass} value={draft.load_type} onChange={(e) => onChange({ load_type: e.target.value as Draft["load_type"] })}>
            <option value="kg">{t.kg}</option>
            <option value="percent">{t.percent}</option>
          </select>
        </Field>
        <Field label={draft.load_type === "percent" ? "%" : t.kg}>
          <input className={fieldClass} inputMode="decimal" value={draft.load_value} onChange={(e) => onChange({ load_value: Number(e.target.value) })} />
        </Field>
        {draft.load_type === "percent" ? (
          <Field label="Baza">
            <select className={fieldClass} value={draft.percent_basis} onChange={(e) => onChange({ percent_basis: e.target.value })}>
              <option value="">Z ćwiczenia</option>
              {Object.entries(lifts)
                .filter(([key]) => key !== "total")
                .map(([key, label]) => (
                  <option key={key} value={key}>
                    {label}
                  </option>
                ))}
            </select>
          </Field>
        ) : null}
        <Field label={t.note}>
          <input className={fieldClass} value={draft.notes} onChange={(e) => onChange({ notes: e.target.value })} />
        </Field>
      </div>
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
  const [groupId, setGroupId] = useState("");
  const [date, setDate] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }));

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
    const next = await api<Plan>(`/plans/${id}/items`, {
      method: "PUT",
      body: JSON.stringify({
        items: items.map((item) => ({
          exercise_id: item.exercise_id,
          sets: item.sets,
          reps: item.reps,
          load_type: item.load_type,
          load_value: item.load_value,
          percent_basis: item.percent_basis || null,
          rest_seconds: item.rest_seconds,
          notes: item.notes,
        })),
      }),
    });
    setPlan(next);
    setItems(fromPlan(next));
    setInfo(t.saved);
  }

  async function assign() {
    setError(null);
    const result = await api<{ assigned: number }>(`/plans/${id}/assign`, {
      method: "POST",
      body: JSON.stringify({
        date,
        athlete_ids: selected,
        group_id: groupId || null,
      }),
    });
    setInfo(`Przypisano: ${result.assigned}`);
  }

  async function copy() {
    const next = await api<Plan>(`/plans/${id}/copy`, { method: "POST", body: "{}" });
    router.push(`/plans/${next.id}`);
  }

  if (error && !plan) return <Banner kind="error">{error}</Banner>;
  if (!plan) return <Pending />;

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={plan.name} hint={plan.notes} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Card>
        <div className="flex flex-wrap items-end gap-3">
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
                  sets: 3,
                  reps: 3,
                  load_type: "kg",
                  load_value: 0,
                  percent_basis: "",
                  rest_seconds: 120,
                  notes: "",
                },
              ]);
            }}
          >
            {t.add}
          </Button>
        </div>
      </Card>
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={items.map((item) => item.key)} strategy={verticalListSortingStrategy}>
          <div className="flex flex-col gap-3">
            {items.map((draft) => (
              <SortableRow
                key={draft.key}
                draft={draft}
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
