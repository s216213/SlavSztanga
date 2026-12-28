"use client";

import { DndContext, PointerSensor, closestCenter, useSensor, useSensors, type DragEndEvent } from "@dnd-kit/core";
import { SortableContext, arrayMove, verticalListSortingStrategy } from "@dnd-kit/sortable";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { PremiumDatePicker } from "@/components/date-picker";
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { SessionFieldsPicker, defaultSessionFields, sessionFieldsBody, type SessionFieldsValue } from "@/components/sessions";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { categories, t } from "@/lib/i18n/pl";
import { parseKg, parsePercent, parsePositiveInt } from "@/lib/numbers";
import type { Athlete, Exercise, Group, Plan, RecordsView } from "@/lib/types";
import { planHidden, fromPlan, previewKg, SortableRow } from "./row";
import type { Draft } from "./row";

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
  const [undo, setUndo] = useState<Draft[] | null>(null);
  const [baseline, setBaseline] = useState<string | null>(null);
  const dirty = baseline != null && JSON.stringify(items) !== baseline;
  const [athletePreview, setAthletePreview] = useState(false);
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
        const loaded = fromPlan(nextPlan);
        setItems(loaded);
        setBaseline(JSON.stringify(loaded));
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

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => {
      event.preventDefault();
    };
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  async function confirmDiscard(action: string): Promise<boolean> {
    if (!dirty) return true;
    return feedback.confirm(
      `Masz niezapisane zmiany w planie. ${action} użyje ostatniej zapisanej wersji — zmiany zostaną utracone. Kontynuować?`,
    );
  }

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
      const same = !item.percent_exercise_id || item.percent_exercise_id === item.exercise_id;
      const load =
        item.load_type === "percent"
          ? parsePercent(item.load_value, same)
          : parseKg(item.load_value, "Obciążenie", 0.5, 500);
      if ("error" in sets) errors.sets = sets.error;
      if ("error" in reps) errors.reps = reps.error;
      if ("error" in load) errors.load = load.error;
      const setLoads = item.set_loads.map((set) =>
        set.type === "percent" ? parsePercent(set.value, same) : parseKg(set.value, "Ciężar serii", 0.5, 500));
      if (item.set_loads.length && !("error" in sets) && item.set_loads.length !== sets.value) errors.load = "Ustaw ciężar dla każdej serii.";
      if (setLoads.some((row) => "error" in row)) errors.load = "Popraw ciężary poszczególnych serii.";
      if (item.set_loads.some((set) => !/^\d+$/.test(set.reps) || Number(set.reps) < 1 || Number(set.reps) > 100)) errors.load = "Powtórzenia serii: 1–100.";
      if (Object.keys(errors).length) nextErrors[item.key] = errors;
      else if (!("error" in sets) && !("error" in reps) && !("error" in load)) {
        payload.push({ item, sets: sets.value, reps: reps.value, load: load.value, same, setLoads: setLoads.map((row) => "value" in row ? row.value : 0) });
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
            percent_exercise_id: row.item.load_type === "percent" || row.item.set_loads.some((set) => set.type === "percent") ? row.item.percent_exercise_id : null,
            set_loads: row.item.set_loads.length ? row.setLoads : null,
            set_load_types: row.item.set_loads.length ? row.item.set_loads.map((set) => set.type) : null,
            set_reps: row.item.set_loads.length ? row.item.set_loads.map((set) => Number(set.reps)) : null,
            notes: row.item.notes,
            tempo: row.item.tempo,
            complex_key: row.item.complex_key,
            section: row.item.section,
          })),
        }),
      });
      setPlan(next);
      const savedItems = fromPlan(next);
      setItems(savedItems);
      setBaseline(JSON.stringify(savedItems));
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function assign() {
    if (!(await confirmDiscard("Przypisanie"))) return;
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
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function copy() {
    if (!(await confirmDiscard("Kopia"))) return;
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
      {dirty ? (
        <Banner kind="warn">
          Niezapisane zmiany w planie — zapisz je przyciskiem „Zapisz zmiany”, zanim przypiszesz plan
          zawodnikom albo wyjdziesz z edytora.
        </Banner>
      ) : null}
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
              setUndo(items);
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
                  notes: "",
                  tempo: "",
                  complex_key: "",
                  section: "main",
                  set_loads: [],
                },
              ]);
            }}
          >
            {t.add}
          </Button>
        </div>
      </Card>
      <p className="text-sm text-faint">Przeciągnij ⋮⋮, aby zmienić kolejność ćwiczeń.</p>
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={items.map((item) => item.key)} strategy={verticalListSortingStrategy}>
          <div className="flex flex-col gap-3">
            {items.map((draft) => (
              <SortableRow
                key={draft.key}
                draft={draft}
                exercises={exercises}
                preview={previewKg(draft, exercises, prs)}
                errors={fieldErrors[draft.key] ?? {}}
                onChange={(patch) =>
                  setItems((current) => current.map((item) => (item.key === draft.key ? { ...item, ...patch } : item)))
                }
                onRemove={() => {
                  setUndo(items);
                  setItems((current) => current.filter((item) => item.key !== draft.key));
                }}
              />
            ))}
          </div>
        </SortableContext>
      </DndContext>
      <div className="flex flex-wrap gap-2">
        <Button
          tone="line"
          onClick={() => {
            const snatch = exercises.find((item) => /rwanie|snatch/i.test(item.name));
            const squat = exercises.find((item) => /przysiad tylny|back squat/i.test(item.name));
            if (!snatch) return;
            setUndo(items);
            const block = [snatch, squat].filter(Boolean).map((exercise) => ({
              key: crypto.randomUUID(),
              exercise_id: exercise!.id,
              exercise_name: exercise!.name,
              sets: exercise === snatch ? "5" : "4",
              reps: "2",
              load_type: "percent" as const,
              load_value: "70",
              percent_exercise_id: exercise!.id,
              notes: "",
              tempo: "",
              complex_key: "",
              section: "main" as const,
              set_loads: [],
            }));
            setItems((current) => [...current, ...block]);
          }}
        >
          Blok: rwanie + przysiad
        </Button>
        <Button tone="line" disabled={!undo} onClick={() => { if (undo) { setItems(undo); setUndo(null); } }}>
          Cofnij
        </Button>
        <Button tone="line" onClick={() => setAthletePreview((value) => !value)}>
          {athletePreview ? "Ukryj podgląd zawodnika" : "Podgląd jak u zawodnika"}
        </Button>
      </div>
      {athletePreview ? (
        <Card>
          <h2 className="mb-3 text-lg font-bold">Tak zobaczy zawodnik</h2>
          <ol className="grid gap-2">
            {items.map((item, index) => (
              <li key={item.key} className="rounded-xl border border-line px-3 py-2 text-sm">
                {index + 1}. {item.exercise_name} · {item.sets}×{item.reps}
                {item.set_loads.length ? ` · ${item.set_loads.map((set) => set.type === "percent" ? `${set.reps}×${set.value}%` : `${set.reps}×${set.value} kg`).join(" / ")}` : item.load_type === "percent" ? ` · ${item.load_value}%` : ` · ${item.load_value} kg`}
              </li>
            ))}
          </ol>
        </Card>
      ) : null}
      <div className="sticky bottom-20 z-10 flex flex-wrap gap-3 bg-ink py-2 md:bottom-4">
        <Button onClick={() => void save()}>{dirty ? "Zapisz zmiany" : t.save}</Button>
        <Button tone="line" onClick={() => void copy()}>
          {t.copy}
        </Button>
        <Button
          tone="ghost"
          onClick={() => {
            void confirmDiscard("Wyjście").then((ok) => {
              if (ok) router.push("/plans");
            });
          }}
        >
          Wróć do planów
        </Button>
      </div>
      <Card>
        <h2 className="mb-3 text-xl font-semibold">{t.assign}</h2>
        <div className="flex flex-col gap-3">
          <Field label={t.date}>
            <PremiumDatePicker value={date} onChange={setDate} />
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
              {athletes.filter((athlete) => !athlete.hidden).map((athlete) => (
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
