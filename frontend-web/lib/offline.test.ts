import assert from "node:assert/strict";
import test from "node:test";
import {
  entryVisible,
  offlineKey,
  parseEntry,
  shouldCacheGet,
} from "./offline.ts";

/** Cache offline weba: tylko odczyty, tylko właściciel konta. */

test("cache'ujemy odczyty danych, nie auth", () => {
  assert.equal(shouldCacheGet("/schedule?from=2026-12-14&to=2026-12-21"), true);
  assert.equal(shouldCacheGet("/logs"), true);
  assert.equal(shouldCacheGet("/me"), true);
  assert.equal(shouldCacheGet("/auth/login"), false);
  assert.equal(shouldCacheGet("/auth/refresh"), false);
  assert.equal(shouldCacheGet("/ws"), false);
  // Endpointy admina nigdy offline.
  assert.equal(shouldCacheGet("/admin/users"), false);
  assert.equal(shouldCacheGet("/admin/logs?limit=100"), false);
});

test("klucz cache rozdziela konto podglądu i ścieżkę", () => {
  assert.notEqual(offlineKey("/logs", null), offlineKey("/logs", "athlete-1"));
  assert.notEqual(offlineKey("/logs", null), offlineKey("/records", null));
});

test("wpis widzi tylko właściciel; /me ustala właściciela", () => {
  const entry = { owner: "u1", at: 123, data: { ok: true } };
  assert.equal(entryVisible(entry, "u1", "/logs"), true);
  assert.equal(entryVisible(entry, "u2", "/logs"), false);
  assert.equal(entryVisible(entry, null, "/logs"), false);
  assert.equal(entryVisible(entry, null, "/me"), true);
  assert.equal(entryVisible(null, "u1", "/logs"), false);
});

test("uszkodzony wpis cache jest ignorowany", () => {
  assert.equal(parseEntry(null), null);
  assert.equal(parseEntry("nie-json"), null);
  assert.equal(parseEntry(JSON.stringify({ at: 1 })), null);
  assert.deepEqual(parseEntry(JSON.stringify({ owner: "u1", at: 5, data: [1] })), {
    owner: "u1",
    at: 5,
    data: [1],
  });
});
