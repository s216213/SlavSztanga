import assert from "node:assert/strict";
import test from "node:test";
import {
  confirmationLabel,
  filterSessions,
  locationLabel,
  sessionBadge,
  templatePreviewDates,
} from "./sessions.ts";

test("etykiety miejsca i badge sesji po polsku", () => {
  assert.equal(locationLabel("club"), "Klub");
  assert.equal(locationLabel("public_gym"), "Siłownia publiczna");
  assert.equal(locationLabel(undefined), "Klub");
  assert.equal(
    sessionBadge({
      location_type: "public_gym",
      location_name: "FitPark",
      starts_at_time: "19:30",
    }),
    "Siłownia publiczna · FitPark · 19:30",
  );
  assert.equal(sessionBadge({ location_type: "club", starts_at_time: "15:00" }), "Klub · 15:00");
  assert.equal(confirmationLabel("pending"), "Czeka na potwierdzenie trenera");
  assert.equal(confirmationLabel("confirmed"), null);
});

test("filtr sesji po miejscu i typie", () => {
  const sessions = [
    { location_type: "club", session_type: "club" },
    { location_type: "public_gym", session_type: "additional" },
    { location_type: "public_gym", session_type: "own" },
    {},
  ];
  assert.equal(filterSessions(sessions, "", "").length, 4);
  assert.equal(filterSessions(sessions, "public_gym", "").length, 2);
  assert.equal(filterSessions(sessions, "public_gym", "own").length, 1);
  assert.equal(filterSessions(sessions, "club", "").length, 2);
});

test("podgląd dat szablonu na N tygodni", () => {
  const dates = templatePreviewDates("2026-12-14", 4, [1, 1, 3]);
  assert.equal(dates.length, 12);
  assert.equal(dates[0].date, "2026-12-14");
  assert.equal(dates[2].date, "2026-12-16");
  assert.equal(dates[11].week, 4);
  assert.equal(templatePreviewDates("2026-12-14", 99, [1]).length, 16);
  assert.equal(templatePreviewDates("nie-data", 4, [1]).length, 0);
});
