import assert from "node:assert/strict";
import test from "node:test";
import { filterWeightRange, weightForecast } from "./weight-goal.ts";

test("prognoza liniowa: spadek do celu", () => {
  const entries = [
    { recorded_on: "2026-11-21", weight_kg: 68 },
    { recorded_on: "2026-12-21", weight_kg: 66 },
  ];
  const forecast = weightForecast(entries, 65, "2026-12-21");
  assert.equal(forecast?.remainingKg, -1);
  // -2 kg / 30 dni => kolejny -1 kg za 15 dni.
  assert.equal(forecast?.etaIso, "2027-01-05");
});

test("trend od celu: brak prognozy", () => {
  const entries = [
    { recorded_on: "2026-11-21", weight_kg: 66 },
    { recorded_on: "2026-12-21", weight_kg: 67 },
  ];
  const forecast = weightForecast(entries, 65, "2026-12-21");
  assert.equal(forecast?.etaIso, null);
  assert.equal(forecast?.remainingKg, -2);
});

test("zakres 1 miesiąc odcina starsze wpisy", () => {
  const entries = [
    { recorded_on: "2026-09-01", weight_kg: 70 },
    { recorded_on: "2026-12-10", weight_kg: 66 },
  ];
  assert.equal(filterWeightRange(entries, "1m", "2026-12-21").length, 1);
  assert.equal(filterWeightRange(entries, "all", "2026-12-21").length, 2);
});
