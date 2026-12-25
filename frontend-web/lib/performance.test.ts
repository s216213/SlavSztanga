import assert from "node:assert/strict";
import test from "node:test";
import { categoryDelta, checkpointFor, normalizeStarts, normalizeStats, normalizeWeighIns } from "./performance.ts";

test("starty: próby, wynik liczony, sortowanie malejąco", () => {
  const rows = normalizeStarts({ starts: [
    { id: "a", date: "2025-01-01", competition_name: "Stare", snatch_attempts: [80, 84, null], clean_and_jerk_attempts: [95, 98, 100], weight_category: "65", body_weight_kg: 64.8, place: 2 },
    { id: "b", date: "2026-01-01", name: "Nowe", snatch_kg: 86, clean_and_jerk_kg: 101 },
  ] });
  assert.equal(rows[0].id, "b");
  assert.equal(rows[0].totalKg, 187);
  assert.equal(rows[1].snatchKg, 84);
  assert.equal(rows[1].totalKg, 184);
});
test("statystyki: serie z trendu i obecność", () => {
  const stats = normalizeStats({ trend: [{ month: "2026-01", total: 180, sinclair: 270 }], attendance: { summary: { present: 8, total: 10, streak: 3 } }, records: { snatch: 84 } });
  assert.equal(stats.sinclair[0].value, 270);
  assert.equal(stats.attendance.percent, 80);
  assert.equal(stats.records.snatch, 84);
});
test("ważenie: checkpointy i delta kategorii", () => {
  assert.equal(checkpointFor("2026-01-15", "2026-01-01"), 14);
  assert.equal(checkpointFor("2026-01-08", "2026-01-01"), 7);
  assert.equal(checkpointFor("2026-01-02", "2026-01-01"), 1);
  assert.equal(checkpointFor("2026-02-01", "2026-01-01"), null);
  assert.equal(categoryDelta(66.2, "65"), 1.2);
  assert.equal(categoryDelta(90, "+87"), null);
  assert.equal(normalizeWeighIns([{ weight_kg: 64.5, checkpoint_days: 7 }])[0].status, "recorded");
});
