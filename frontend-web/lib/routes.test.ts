import assert from "node:assert/strict";
import test from "node:test";
import { guardPath, pathAllowed } from "./routes.ts";

test("strażnik: zawodnik nie wchodzi na plany, trener nie na admina", () => {
  assert.equal(pathAllowed("athlete", "/plans"), false);
  assert.equal(pathAllowed("athlete", "/today"), true);
  assert.equal(pathAllowed("coach", "/admin"), false);
  assert.equal(pathAllowed("coach", "/dashboard"), true);
  // Karta zawodnika linkuje do historii, rekordów i statystyk tego zawodnika.
  assert.equal(pathAllowed("coach", "/history"), true);
  assert.equal(pathAllowed("coach", "/records"), true);
  assert.equal(pathAllowed("coach", "/progress"), true);
  assert.equal(pathAllowed("admin", "/records"), true);
  assert.equal(pathAllowed("admin", "/progress"), true);
  assert.equal(pathAllowed("admin", "/ranking"), false);
  assert.equal(pathAllowed("admin", "/admin/users"), true);
  assert.equal(pathAllowed("coach", "/readiness"), false);
  assert.equal(guardPath("athlete", "/plans"), "/today");
  assert.equal(guardPath("admin", "/account"), "/account");
});
