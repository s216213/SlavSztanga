import assert from "node:assert/strict";
import test from "node:test";
import { DEFAULT_FLAGS, normalizeFlags } from "./flags.ts";

test("flagi: mapa z kontraktu, braki z domyślnych, antispam zostaje", () => {
  const flags = normalizeFlags({ modals: false, maintenance_mode: true, maintenance_message: "Przerwa", plan_tomorrow_hour: "17", antispam_question: 5 });
  assert.equal(flags.modals, false);
  assert.equal(flags.maintenance_mode, true);
  assert.equal(flags.maintenance_message, "Przerwa");
  assert.equal(flags.plan_tomorrow_hour, 17);
  assert.equal(flags.antispam_question, 5);
  assert.equal(flags.stats, DEFAULT_FLAGS.stats);
});
test("flagi: kształty {flags:{}} i lista oraz śmieci", () => {
  assert.equal(normalizeFlags({ flags: { stats: false } }).stats, false);
  assert.equal(normalizeFlags([{ key: "start_history", value: false }]).start_history, false);
  assert.deepEqual(normalizeFlags(null), DEFAULT_FLAGS);
  assert.equal(normalizeFlags({ modals: "nie" }).modals, true);
});
test("flagi: wycofane/nieznane klucze ze starego backendu odpadają", () => {
  const flags = normalizeFlags({ stats: false, wycofana_flaga: true, antispam_question: 7 });
  assert.equal(flags.stats, false);
  assert.equal("wycofana_flaga" in flags, false);
  assert.equal(flags.antispam_question, 7);
});
