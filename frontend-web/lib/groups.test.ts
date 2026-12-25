import assert from "node:assert/strict";
import test from "node:test";
import {
  athleteGroupIds,
  athleteGroupNames,
  athleteGroupsLabel,
  toggleGroupId,
} from "./groups.ts";

test("group_ids/group_names: główna pierwsza, bez duplikatów", () => {
  const row = {
    group_id: "a",
    group_name: "Cały klub",
    group_ids: ["a", "b", "b"],
    group_names: ["Cały klub", "65 kg"],
  };
  assert.deepEqual(athleteGroupIds(row), ["a", "b"]);
  assert.deepEqual(athleteGroupNames(row), ["Cały klub", "65 kg"]);
  assert.equal(athleteGroupsLabel(row), "Cały klub · 65 kg");
});

test("stara odpowiedź API tylko z grupą główną", () => {
  const row = { group_id: "a", group_name: "Seniorzy" };
  assert.deepEqual(athleteGroupIds(row), ["a"]);
  assert.deepEqual(athleteGroupNames(row), ["Seniorzy"]);
  assert.deepEqual(athleteGroupIds({ group_id: null, group_name: null }), []);
  assert.equal(athleteGroupsLabel({}), "");
});

test("toggle multi-wyboru zachowuje kolejność wyboru", () => {
  assert.deepEqual(toggleGroupId([], "a"), ["a"]);
  assert.deepEqual(toggleGroupId(["a"], "b"), ["a", "b"]);
  assert.deepEqual(toggleGroupId(["a", "b"], "a"), ["b"]);
});
