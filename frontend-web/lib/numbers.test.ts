import assert from "node:assert/strict";
import test from "node:test";
import { parseKg, parsePercent, parsePositiveInt, plCount } from "./numbers.ts";

test("serie odrzucają tekst i liczby ujemne", () => {
  assert.equal("error" in parsePositiveInt("abc", "Serie", 1, 50), true);
  assert.equal("error" in parsePositiveInt("-5", "Serie", 1, 50), true);
  assert.equal("error" in parsePositiveInt("0", "Serie", 1, 50), true);
  assert.deepEqual(parsePositiveInt("4", "Serie", 1, 50), { value: 4 });
});

test("procent zależy od ćwiczenia źródłowego", () => {
  assert.equal("error" in parsePercent("150", true), true);
  assert.deepEqual(parsePercent("150", false), { value: 150 });
  assert.equal("error" in parsePercent("201", false), true);
});

test("masa odrzuca tekst", () => {
  assert.equal("error" in parseKg("abc", "Rekord", 0.01, 500), true);
  assert.equal("error" in parseKg("-1", "Rekord", 0.01, 500), true);
});

test("polska odmiana liczebnika", () => {
  assert.equal(plCount(1, "ćwiczenie", "ćwiczenia", "ćwiczeń"), "1 ćwiczenie");
  assert.equal(plCount(2, "ćwiczenie", "ćwiczenia", "ćwiczeń"), "2 ćwiczenia");
  assert.equal(plCount(5, "ćwiczenie", "ćwiczenia", "ćwiczeń"), "5 ćwiczeń");
  assert.equal(plCount(12, "ćwiczenie", "ćwiczenia", "ćwiczeń"), "12 ćwiczeń");
});
