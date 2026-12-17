import assert from "node:assert/strict";
import test from "node:test";
import { deltaLabel, monthLabel, monthOptions, percentLabel } from "./report.ts";

test("opcje miesięcy: bieżący pierwszy, polskie nazwy", () => {
  const options = monthOptions(3, new Date(2026, 11, 17));
  assert.deepEqual(
    options.map((option) => option.key),
    ["2026-12", "2026-11", "2026-10"],
  );
  assert.equal(monthLabel("2027-01"), "styczeń 2027");
  assert.equal(options[0].label, "grudzień 2026");
});

test("etykiety zmian i procentów", () => {
  assert.equal(deltaLabel(4, " kg"), "+4 kg w miesiącu");
  assert.equal(deltaLabel(-0.4, " kg"), "−0,4 kg w miesiącu");
  assert.equal(deltaLabel(0, " kg"), "bez zmian kg");
  assert.equal(deltaLabel(null, " kg"), "—");
  assert.equal(percentLabel(0.916), "92%");
  assert.equal(percentLabel(null), "—");
});
