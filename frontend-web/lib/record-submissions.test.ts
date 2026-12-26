import assert from "node:assert/strict";
import test from "node:test";
import {
  normalizeRecordSubmissions,
  normalizeStatus,
  recordSubmissionPayload,
} from "./record-submissions.ts";

test("zgłoszenia rekordów: tablica i koperta { submissions }", () => {
  const row = {
    id: "1",
    athlete_name: "Jan Kowalski",
    lift: "snatch",
    weight_kg: 84,
    achieved_on: "2026-12-20",
    status: "pending",
    created_at: "2026-12-20T10:00:00Z",
  };
  assert.equal(normalizeRecordSubmissions([row])[0]?.weightKg, 84);
  assert.equal(normalizeRecordSubmissions({ submissions: [row] })[0]?.athleteName, "Jan Kowalski");
  assert.deepEqual(normalizeRecordSubmissions(null), []);
  assert.deepEqual(normalizeRecordSubmissions([{ lift: "snatch" }]), []);
});

test("zgłoszenia rekordów: oczekujące na górze, statusy po polsku też działają", () => {
  const rows = normalizeRecordSubmissions({
    items: [
      { id: "a", lift: "snatch", weight_kg: "80", status: "approved" },
      { id: "b", lift: "clean_and_jerk", kg: 98, status: "oczekuje" },
    ],
  });
  assert.equal(rows[0]?.id, "b");
  assert.equal(rows[1]?.weightKg, 80);
  assert.equal(normalizeStatus("zaakceptowany"), "approved");
  assert.equal(normalizeStatus("odrzucony"), "rejected");
  assert.equal(normalizeStatus(undefined), "pending");
});

test("zgłoszenia rekordów: payload POST jak /records", () => {
  assert.deepEqual(recordSubmissionPayload("snatch", 84.5, "2026-12-20"), {
    lift: "snatch",
    weight_kg: 84.5,
    achieved_on: "2026-12-20",
  });
});
