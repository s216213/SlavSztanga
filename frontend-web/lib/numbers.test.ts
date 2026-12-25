import assert from "node:assert/strict";
import test from "node:test";
import { ageGroupFor, categoriesFor, parseKg, parsePercent, parsePositiveInt, plCount } from "./numbers.ts";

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

test("kategorie wagowe PZPC 2026 wg płci i grupy wiekowej", () => {
  assert.deepEqual(categoriesFor("female", "2006-06-01", 2026),
    ["49", "53", "57", "61", "69", "77", "86", "+86"]);
  assert.deepEqual(categoriesFor("male", "2000-06-01", 2026),
    ["60", "65", "70", "75", "85", "95", "110", "+110"]);
  assert.deepEqual(categoriesFor("female", "2010-06-01", 2026),
    ["45", "49", "53", "57", "61", "69", "77", "+77"]);
  assert.deepEqual(categoriesFor("male", "2009-06-01", 2026),
    ["55", "60", "65", "70", "75", "85", "95", "+95"]);
  assert.deepEqual(categoriesFor("female", "2011-06-01", 2026),
    ["41", "45", "49", "53", "57", "61", "69", "+69"]);
  assert.deepEqual(categoriesFor("male", "2012-06-01", 2026),
    ["51", "55", "60", "65", "70", "75", "85", "+85"]);
  assert.equal(ageGroupFor("2011-01-01", 2026), "u15");
  assert.equal(ageGroupFor("2010-01-01", 2026), "u17");
  assert.equal(ageGroupFor("2008-01-01", 2026), "senior");
  assert.equal(ageGroupFor(null, 2026), null);
  assert.equal(categoriesFor("female", null, 2026).includes("41"), true);
  assert.equal(categoriesFor("female", null, 2026).includes("51"), false);
});
