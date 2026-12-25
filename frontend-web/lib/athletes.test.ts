import assert from "node:assert/strict";
import test from "node:test";
import { athleteHref, isUuid } from "./athletes.ts";

test("link zawodnika używa sluga, bez sluga spada na id", () => {
  assert.equal(athleteHref("jakub-gawron", "abc"), "/athletes/jakub-gawron");
  assert.equal(athleteHref(null, "abc"), "/athletes/abc");
  assert.equal(athleteHref(undefined, "abc"), "/athletes/abc");
  assert.equal(athleteHref("  ", "abc"), "/athletes/abc");
});

test("rozpoznawanie UUID w parametrze trasy", () => {
  assert.equal(isUuid("123e4567-e89b-12d3-a456-426614174000"), true);
  assert.equal(isUuid("jakub-gawron"), false);
  assert.equal(isUuid("new"), false);
});
