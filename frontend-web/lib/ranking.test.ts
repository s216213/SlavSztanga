import assert from "node:assert/strict";
import test from "node:test";
import { showRankingPodium } from "./ranking.ts";

test("podium ukryte przy mniej niż 3 sklasyfikowanych", () => {
  assert.equal(showRankingPodium(0), false);
  assert.equal(showRankingPodium(1), false);
  assert.equal(showRankingPodium(2), false);
});

test("podium widoczne od 3 sklasyfikowanych", () => {
  assert.equal(showRankingPodium(3), true);
  assert.equal(showRankingPodium(10), true);
});
