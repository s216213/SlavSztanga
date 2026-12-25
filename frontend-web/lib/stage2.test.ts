import assert from "node:assert/strict";
import test from "node:test";
import { platesPerSide } from "./stage2.ts";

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
