import type { LogSet, ScheduleItem, WorkoutLog } from "./types";

export type SetDraft = { reps: string; weight: string; rpe: string; rir: string; success: boolean; skipped: boolean; note: string };

export type ItemDraft = { item: ScheduleItem; sets: SetDraft[]; skipped: boolean };

function kgText(value: number | null | undefined): string {
  return value == null ? "" : String(value).replace(".", ",");
}

export function draftsFrom(items: ScheduleItem[]): ItemDraft[] {
  return items.map((item) => ({
    item,
    skipped: false,
    sets: Array.from({ length: item.sets }, (_, index) => ({
      reps: String(item.set_reps?.[index] ?? item.reps),
      weight: kgText(item.set_resolved_kg?.[index] ?? item.resolved_kg ?? (item.load_type === "kg" ? item.load_value : null)),
      rpe: "",
      rir: "",
      success: true,
      skipped: false,
      note: "",
    })),
  }));
}

function setDraftFromLog(set: LogSet): SetDraft {
  return {
    reps: String(set.reps),
    weight: kgText(set.weight_kg),
    rpe: set.rpe == null ? "" : kgText(set.rpe),
    rir: set.rir == null ? "" : kgText(set.rir),
    success: set.success ?? true,
    skipped: set.skipped,
    note: set.notes ?? "",
  };
}

/**
 * Drafty z zapisanego treningu (logu), nie z planu: ponowne wejście na
 * Dziś pokazuje faktycznie zapisane serie, a ponowny zapis ich nie
 * nadpisuje planem. Ćwiczenia z planu bez wpisu dostają draft planu;
 * serie z logu spoza planu (dodatkowe) dokładamy na końcu, żeby zapis
 * replace_all_sets ich nie zgubił. To samo ćwiczenie kilka razy w
 * planie: serie logu rozdzielamy kolejno według liczby serii pozycji.
 */
export function draftsFromLog(items: ScheduleItem[], log: WorkoutLog | null): ItemDraft[] {
  if (!log || log.sets.length === 0) return draftsFrom(items);
  const queue = new Map<string, LogSet[]>();
  for (const set of [...log.sets].sort((a, b) => a.set_index - b.set_index)) {
    const list = queue.get(set.exercise_id) ?? [];
    list.push(set);
    queue.set(set.exercise_id, list);
  }
  const planDrafts = draftsFrom(items);
  const drafts = items.map((item, index) => {
    const available = queue.get(item.exercise_id) ?? [];
    const isLastOfExercise = !items.slice(index + 1).some((row) => row.exercise_id === item.exercise_id);
    const take = isLastOfExercise ? available.length : Math.min(item.sets, available.length);
    const logged = available.splice(0, take);
    if (logged.length === 0) return planDrafts[index];
    const sets = logged.map(setDraftFromLog);
    // Plan mógł mieć więcej serii niż zapisano — brakujące dokładamy z planu.
    while (sets.length < item.sets) sets.push(planDrafts[index].sets[sets.length]);
    return { item, sets, skipped: sets.every((set) => set.skipped) };
  });
  for (const [exerciseId, leftovers] of queue) {
    if (leftovers.length === 0) continue;
    const first = leftovers[0];
    drafts.push({
      item: {
        item_id: `log-${exerciseId}`,
        exercise_id: exerciseId,
        exercise_name: first.exercise_name,
        category: "",
        sets: leftovers.length,
        reps: first.reps,
        load_type: "kg",
        load_value: first.weight_kg,
        resolved_kg: first.weight_kg,
        notes: "",
      },
      sets: leftovers.map(setDraftFromLog),
      skipped: leftovers.every((set) => set.skipped),
    });
  }
  return drafts;
}

/** Log pasujący do sesji: ta sama data i przypisanie (starsze bez assignment_id też). */
export function logForSession(
  logs: WorkoutLog[],
  date: string,
  assignmentId: string | null,
): WorkoutLog | null {
  const sameDay = logs.filter((log) => log.date === date);
  return (
    sameDay.find((log) => assignmentId != null && log.assignment_id === assignmentId) ??
    sameDay.find((log) => !log.assignment_id) ??
    null
  );
}
