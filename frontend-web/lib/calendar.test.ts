import assert from "node:assert/strict";
import test from "node:test";
import { mondayOf, monthGrid, weekLabel } from "./calendar.ts";

test("siatka grudnia 2026 zaczyna się w poniedziałek 30 listopada", () => {
  const grid = monthGrid(2026, 11);
  assert.equal(grid.length, 42);
  assert.equal(grid[0].key, "2026-11-30");
  assert.equal(grid[0].inMonth, false);
  assert.equal(grid[1].key, "2026-12-01");
  assert.equal(grid[1].inMonth, true);
  assert.ok(grid.some((day) => day.key === "2026-12-31" && day.inMonth));
});

test("poniedziałek tygodnia", () => {
  assert.equal(mondayOf("2026-12-16"), "2026-12-14"); // środa
  assert.equal(mondayOf("2026-12-14"), "2026-12-14"); // poniedziałek
  assert.equal(mondayOf("2026-12-20"), "2026-12-14"); // niedziela
});

test("etykieta tygodnia po polsku", () => {
  assert.match(weekLabel("2026-12-14"), /14–20 grudnia 2026/);
  assert.match(weekLabel("2026-11-30"), /30 listopada – 6 grudnia 2026/);
});
