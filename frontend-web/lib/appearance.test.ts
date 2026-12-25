import assert from "node:assert/strict";
import test from "node:test";
import { nextTheme, onboardingKey, parseFontScale, parseTheme, themeLabel } from "./appearance.ts";

test("motyw: jasny/ciemny/systemowy, nieznany wraca do ciemnego marki", () => {
  assert.equal(parseTheme("light"), "light");
  assert.equal(parseTheme("dark"), "dark");
  assert.equal(parseTheme("system"), "system");
  assert.equal(parseTheme(null), "dark");
  assert.equal(parseTheme("glass"), "dark");
});

test("przełącznik motywu cykli przez wszystkie trzy", () => {
  assert.equal(nextTheme("dark"), "light");
  assert.equal(nextTheme("light"), "system");
  assert.equal(nextTheme("system"), "dark");
  assert.equal(themeLabel("system"), "Systemowy");
});

test("dynamiczna czcionka: s/m/l/xl, domyślnie standardowa", () => {
  assert.equal(parseFontScale("s"), "s");
  assert.equal(parseFontScale("l"), "l");
  assert.equal(parseFontScale("xl"), "xl");
  assert.equal(parseFontScale(undefined), "m");
});

test("onboarding jest per konto i wersjonowany", () => {
  assert.equal(onboardingKey("u1"), "slavsztanga.onboarding.v2.u1");
});
