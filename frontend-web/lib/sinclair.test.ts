import assert from "node:assert/strict";
import test from "node:test";
import {
  SINCLAIR_COEFFICIENTS,
  sinclairCoefficient,
  sinclairPoints,
  sinclairScenarios,
  sinclairTotal,
} from "./sinclair.ts";

// Wartości z testu backendu `sinclair_matches_published_tables`
// (backend/src/rules/achievements.rs) — web ma liczyć identycznie.
test("współczynniki zgodne z tabelami 2025-2028 (jak backend)", () => {
  assert.ok(Math.abs(sinclairCoefficient(81, "male") - 1.286375) < 0.00002);
  assert.ok(Math.abs(sinclairCoefficient(32, "male") - 2.796968) < 0.00002);
  assert.ok(Math.abs(sinclairCoefficient(28, "female") - 2.494911) < 0.00002);
  assert.equal(sinclairCoefficient(SINCLAIR_COEFFICIENTS.male.b, "male"), 1);
  assert.equal(sinclairCoefficient(SINCLAIR_COEFFICIENTS.male.b + 10, "male"), 1);
  assert.equal(sinclairCoefficient(SINCLAIR_COEFFICIENTS.female.b, "female"), 1);
});

test("punkty: dwubój * współczynnik, zaokrąglenie do 3 miejsc", () => {
  assert.equal(sinclairTotal(250, 81, "male"), 321.594);
  assert.equal(sinclairPoints({ sex: "male", bodyWeightKg: 65, totalKg: 182 }), 268.384);
  assert.equal(sinclairPoints({ sex: "female", bodyWeightKg: 59, totalKg: 150 }), 203.633);
});

test("niepoprawne dane dają null zamiast punktów", () => {
  assert.equal(sinclairPoints({ sex: "male", bodyWeightKg: 0, totalKg: 182 }), null);
  assert.equal(sinclairPoints({ sex: "male", bodyWeightKg: 65, totalKg: 0 }), null);
  assert.equal(sinclairPoints({ sex: "female", bodyWeightKg: Number.NaN, totalKg: 150 }), null);
  assert.equal(sinclairScenarios({ sex: "male", bodyWeightKg: -65, totalKg: 182 }), null);
});

test("scenariusze co-jeśli: +kg dwuboju i zmiana masy ciała", () => {
  const scenarios = sinclairScenarios({ sex: "male", bodyWeightKg: 65, totalKg: 182 });
  assert.ok(scenarios);
  assert.equal(scenarios.basePoints, 268.384);
  assert.deepEqual(
    scenarios.total.map((scenario) => scenario.deltaKg),
    [1, 5, 10],
  );
  // Większy dwubój = więcej punktów, proporcjonalnie do współczynnika.
  assert.ok(scenarios.total.every((scenario) => scenario.pointsDelta > 0));
  assert.ok(scenarios.total[2].points > scenarios.total[0].points);
  assert.deepEqual(
    scenarios.bodyWeight.map((scenario) => scenario.deltaKg),
    [-2, -1, 1, 2],
  );
  // Lżejsza masa przy tym samym dwuboju = więcej punktów, cięższa = mniej.
  assert.ok(scenarios.bodyWeight[0].pointsDelta > 0);
  assert.ok(scenarios.bodyWeight[3].pointsDelta < 0);
});

test("scenariusz masy nie schodzi do zera ani poniżej", () => {
  const scenarios = sinclairScenarios({ sex: "female", bodyWeightKg: 1.5, totalKg: 50 });
  assert.ok(scenarios);
  assert.deepEqual(
    scenarios.bodyWeight.map((scenario) => scenario.deltaKg),
    [-1, 1, 2],
  );
});
