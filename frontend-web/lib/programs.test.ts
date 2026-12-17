import assert from "node:assert/strict";
import test from "node:test";
import {
  blockForWeek,
  currentWeekNo,
  defaultBlocks,
  defaultWeeks,
  progressionLabel,
} from "./programs.ts";

test("domyślne bloki programu 12 tygodni", () => {
  const blocks = defaultBlocks(12);
  assert.deepEqual(
    blocks.map((block) => [block.kind, block.start_week, block.end_week]),
    [
      ["accumulation", 1, 5],
      ["intensification", 6, 10],
      ["deload", 11, 11],
      ["competition", 12, 12],
    ],
  );
  assert.equal(blockForWeek(blocks, 11)?.kind, "deload");
  assert.equal(blockForWeek(blocks, 13), null);
  assert.equal(defaultBlocks(1).length, 1);
});

test("domyślna progresja tygodni: % rośnie, deload, sprawdzian", () => {
  const weeks = defaultWeeks(12, defaultBlocks(12));
  assert.equal(weeks[0].percent_delta, 0);
  assert.equal(weeks[1].percent_delta, 2.5);
  assert.equal(weeks[9].percent_delta, 22.5);
  assert.equal(weeks[10].deload_factor, 0.7);
  assert.equal(weeks[10].sets_delta, -1);
  assert.equal(weeks[11].is_test, true);
  assert.equal(progressionLabel(weeks[1]), "+2,5 pkt proc.");
  assert.match(progressionLabel(weeks[10]), /deload/);
  assert.match(progressionLabel(weeks[11]), /sprawdzian/);
});

test("bieżący tydzień programu", () => {
  assert.equal(currentWeekNo("2026-12-14", "2026-12-14"), 1);
  assert.equal(currentWeekNo("2026-12-14", "2026-12-20"), 1);
  assert.equal(currentWeekNo("2026-12-14", "2026-12-21"), 2);
  assert.equal(currentWeekNo("2026-12-14", "2026-12-13"), null);
});
