"use client";

import { useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { Field, fieldClass } from "@/components/ui";
import { Barbell } from "@/components/premium";
import { formatKg, shiftDate, todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { Exercise, Plan } from "@/lib/types";

export function planHidden(visibility: string, date: string) {
  const today = todayIso();
  if (visibility === "full_week" || date === today) return false;
  if (visibility === "today_only") return true;
  if (date !== shiftDate(today, 1)) return true;
  const hour = Number(
    new Intl.DateTimeFormat("en-GB", { timeZone: "Europe/Warsaw", hour: "2-digit", hourCycle: "h23" }).format(new Date()),
  );
  return hour < 18;
}

export type Draft = {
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

export function fromPlan(plan: Plan): Draft[] {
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

export function previewKg(draft: Draft, exercises: Exercise[], prs: Record<string, number> | null) {
  if (!prs || draft.load_type !== "percent") return null;
  const percent = Number(draft.load_value.replace(",", "."));
  const source = exercises.find((exercise) => exercise.id === draft.percent_exercise_id);
  const lift = source?.record_lift;
  if (!lift || prs[lift] == null || !Number.isFinite(percent)) return "Brak rekordu tego boju u wybranego zawodnika";
  const kg = Math.round(((prs[lift] * percent) / 100) / 2.5) * 2.5;
  return `= ${formatKg(kg)} kg`;
}

export function SortableRow({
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
