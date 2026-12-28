import assert from "node:assert/strict";
import test from "node:test";
import { draftsFromLog, logForSession } from "./today-drafts.ts";
import type { ScheduleItem, WorkoutLog } from "./types.ts";

const item: ScheduleItem = {
  item_id: "i1",
  exercise_id: "ex1",
  exercise_name: "Rwanie",
  category: "rwanie",
  sets: 2,
  reps: 3,
  load_type: "kg",
  load_value: 60,
  resolved_kg: 60,
  notes: "",
};

const log: WorkoutLog = {
  id: "log1",
  athlete_id: "a1",
  date: "2026-12-27",
  assignment_id: "as1",
  wellbeing: 4,
  notes: "dobrze",
  sets: [
    { id: "s1", exercise_id: "ex1", exercise_name: "Rwanie", set_index: 1, reps: 3, weight_kg: 62.5, rpe: 8, rir: 2, skipped: false, success: true, notes: "" },
    { id: "s2", exercise_id: "ex1", exercise_name: "Rwanie", set_index: 2, reps: 2, weight_kg: 65, rpe: 9.5, rir: 0, skipped: false, success: false, notes: "spalona" },
    { id: "s3", exercise_id: "ex2", exercise_name: "Przysiad tylny", set_index: 1, reps: 5, weight_kg: 100, rpe: null, skipped: false, success: true, notes: "" },
  ],
};

test("ponowne wejście na Dziś: drafty z logu, nie z planu", () => {
  const drafts = draftsFromLog([item], log);
  assert.equal(drafts[0].sets[0].weight, "62,5");
  assert.equal(drafts[0].sets[1].weight, "65");
  assert.equal(drafts[0].sets[1].success, false);
  assert.equal(drafts[0].sets[1].rpe, "9,5");
  // Seria spoza planu nie ginie przy ponownym zapisie.
  assert.equal(drafts.length, 2);
  assert.equal(drafts[1].item.exercise_name, "Przysiad tylny");
});

test("bez logu drafty z planu; log dobierany po przypisaniu", () => {
  assert.equal(draftsFromLog([item], null)[0].sets[0].weight, "60");
  assert.equal(logForSession([log], "2026-12-27", "as1")?.id, "log1");
  assert.equal(logForSession([log], "2026-12-27", "inne"), null);
  assert.equal(logForSession([log], "2026-12-26", "as1"), null);
});
