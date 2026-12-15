import assert from "node:assert/strict";
import test from "node:test";
import { adjustKg } from "./format.ts";

test("krok 2,5 kg nie schodzi poniżej zera", () => {
  assert.equal(adjustKg(60, 1), 62.5);
  assert.equal(adjustKg(60, -2), 55);
  assert.equal(adjustKg(2, -1), 0);
});
