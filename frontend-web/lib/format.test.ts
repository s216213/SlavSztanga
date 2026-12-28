import assert from "node:assert/strict";
import test from "node:test";
import { adjustKg, futureDateError, shiftDate, todayIso } from "./format.ts";

test("krok 2,5 kg nie schodzi poniżej zera", () => {
  assert.equal(adjustKg(60, 1), 62.5);
  assert.equal(adjustKg(60, -2), 55);
  assert.equal(adjustKg(2, -1), 0);
});

test("data rekordu z przyszłości jest odrzucana", () => {
  assert.equal(futureDateError(todayIso(), "Data rekordu"), null);
  assert.match(futureDateError(shiftDate(todayIso(), 1), "Data rekordu") ?? "", /przyszłości/);
  assert.match(futureDateError("27.12.2026") ?? "", /RRRR-MM-DD/);
});
