import assert from "node:assert/strict";
import test from "node:test";
import { platesPerSide, readinessScore } from "./stage2.ts";

test("talerze na stronę z zaciskami i bez", () => {
  assert.deepEqual(platesPerSide(100, 20, 0).platesPerSide, [25, 15]);
  const withCollars = platesPerSide(84, 20, 2.5);
  assert.deepEqual(withCollars.platesPerSide, [25, 2.5, 2]);
  assert.equal(withCollars.exact, true);
  const odd = platesPerSide(84.5, 20, 2.5);
  assert.equal(odd.loadedKg, 84);
  assert.equal(odd.remainderKg, 0.5);
  assert.deepEqual(platesPerSide(15, 15, 0).platesPerSide, []);
});

test("gotowość: wynik i alerty", () => {
  assert.equal(readinessScore(8, 5, 1, 1).score, 100);
  const bad = readinessScore(4.5, 2, 4, 5);
  assert.equal(bad.alert, true);
  assert.equal(bad.reasons.length, 3);
  assert.equal(readinessScore(5, 3, 3, 3).alert, false);
});
