import assert from "node:assert/strict";
import test from "node:test";
import { collapseAchievements, groupNotes, relativeTimePl, warsawDayKey } from "./notifications.ts";

// Środa 16 grudnia 2026, 17:00 czasu warszawskiego (UTC+1).
const now = new Date("2026-12-16T16:00:00Z");

test("klucz dnia liczony w strefie Europe/Warsaw", () => {
  assert.equal(warsawDayKey(new Date("2026-12-16T23:30:00Z")), "2026-12-17");
  assert.equal(warsawDayKey(now), "2026-12-16");
});

test("grupowanie Dziś / Wczoraj / Wcześniejsze", () => {
  const notes = [
    { id: "a", created_at: "2026-12-16T15:00:00Z" },
    { id: "b", created_at: "2026-12-15T10:00:00Z" },
    { id: "c", created_at: "2026-12-10T10:00:00Z" },
    { id: "d", created_at: "2026-12-16T08:00:00Z" },
  ];
  const groups = groupNotes(notes, now);
  assert.deepEqual(
    groups.map((group) => [group.label, group.notes.map((note) => note.id)]),
    [
      ["Dziś", ["a", "d"]],
      ["Wczoraj", ["b"]],
      ["Wcześniejsze", ["c"]],
    ],
  );
});

test("zwija kolejne osiągnięcia z tego samego dnia", () => {
  const collapsed = collapseAchievements([
    { id: "1", kind: "achievement", created_at: "2026-12-16T10:00:00Z", title: "A" },
    { id: "2", kind: "achievement", created_at: "2026-12-16T11:00:00Z", title: "B" },
    { id: "3", kind: "plan", created_at: "2026-12-16T12:00:00Z", title: "Plan" },
  ]);
  assert.equal(collapsed.length, 2);
  assert.equal(collapsed[0].group_count, 2);
  assert.equal(collapsed[0].title, "2 nowych osiągnięć");
});

test("względny czas po polsku", () => {
  assert.equal(relativeTimePl("2026-12-16T15:59:40Z", now), "przed chwilą");
  assert.equal(relativeTimePl("2026-12-16T15:55:00Z", now), "5 min temu");
  assert.equal(relativeTimePl("2026-12-16T14:44:00Z", now), "dziś 15:44");
  assert.equal(relativeTimePl("2026-12-15T08:05:00Z", now), "wczoraj 09:05");
  assert.match(relativeTimePl("2026-12-10T17:20:00Z", now), /10 gru, 18:20/);
});
