import assert from "node:assert/strict";
import test from "node:test";
import {
  IMPORT_TEMPLATE_CSV,
  canImport,
  importLoadLabel,
  isImportFileName,
  type ImportPreview,
} from "./transfer.ts";

test("szablon importu ma polskie nagłówki i przykłady", () => {
  assert.match(IMPORT_TEMPLATE_CSV, /^plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi/m);
  assert.match(IMPORT_TEMPLATE_CSV, /Ciągi rwaniowe;4;3;120;procent;rwanie/);
});

test("rozszerzenia importu: csv, xlsx, txt", () => {
  assert.equal(isImportFileName("plan.csv"), true);
  assert.equal(isImportFileName("PLAN.XLSX"), true);
  assert.equal(isImportFileName("plan.txt"), true);
  assert.equal(isImportFileName("plan.pdf"), false);
  assert.equal(isImportFileName("plan.xls"), false);
});

test("etykieta obciążenia procentowego i kg", () => {
  const base = {
    exercise_name: "Rwanie",
    sets: 5,
    reps: 2,
    load_value: 70,
    percent_basis: "snatch",
    percent_basis_label: "rwanie",
    rest_seconds: 120,
    notes: "",
  };
  assert.equal(importLoadLabel({ ...base, load_type: "percent" }), "70% (rwanie)");
  assert.equal(
    importLoadLabel({ ...base, load_type: "kg", load_value: 100.5, percent_basis: null, percent_basis_label: null }),
    "100,5 kg",
  );
});

test("canImport wymaga planów bez błędów", () => {
  const preview: ImportPreview = {
    plans: [{ name: "Poniedziałek", items: [] }],
    errors: [],
    total_rows: 1,
    valid_rows: 1,
  };
  assert.equal(canImport(preview), true);
  assert.equal(canImport({ ...preview, errors: [{ row: 2, message: "błąd" }] }), false);
  assert.equal(canImport({ ...preview, plans: [] }), false);
  assert.equal(canImport(null), false);
});
