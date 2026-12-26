/**
 * Zgłoszenia rekordów do akceptacji trenera (Redesign 2026).
 * Endpointy backendu: GET/POST /record-submissions,
 * PATCH /record-submissions/{id} z ciałem { status }.
 * Parsowanie jest tolerancyjne (tablica albo { submissions | items }),
 * żeby UI działało niezależnie od dokładnego kształtu odpowiedzi.
 */

export type RecordSubmissionStatus = "pending" | "approved" | "rejected";

export type RecordSubmission = {
  id: string;
  athleteId: string | null;
  athleteName: string | null;
  lift: string;
  weightKg: number | null;
  achievedOn: string | null;
  status: RecordSubmissionStatus;
  note: string | null;
  createdAt: string | null;
};

export const recordSubmissionStatusMeta: Record<
  RecordSubmissionStatus,
  { label: string; tone: "warn" | "good" | "danger" }
> = {
  pending: { label: "Oczekuje na akceptację", tone: "warn" },
  approved: { label: "Zaakceptowany", tone: "good" },
  rejected: { label: "Odrzucony", tone: "danger" },
};

function asRecord(value: unknown): Record<string, unknown> | null {
  return value && typeof value === "object" && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : null;
}

function text(row: Record<string, unknown>, ...keys: string[]): string | null {
  for (const key of keys) {
    const value = row[key];
    if (typeof value === "string" && value.trim()) return value;
    if (typeof value === "number") return String(value);
  }
  return null;
}

function num(row: Record<string, unknown>, ...keys: string[]): number | null {
  for (const key of keys) {
    const value = row[key];
    if (typeof value === "number" && Number.isFinite(value)) return value;
    if (typeof value === "string" && value.trim() && Number.isFinite(Number(value))) {
      return Number(value);
    }
  }
  return null;
}

export function normalizeStatus(raw: unknown): RecordSubmissionStatus {
  const value = String(raw ?? "").toLowerCase();
  if (["approved", "accepted", "zaakceptowany", "zatwierdzony"].includes(value)) return "approved";
  if (["rejected", "declined", "odrzucony"].includes(value)) return "rejected";
  return "pending";
}

export function normalizeRecordSubmission(raw: unknown): RecordSubmission | null {
  const row = asRecord(raw);
  if (!row) return null;
  const id = text(row, "id");
  const lift = text(row, "lift", "exercise", "boj");
  if (!id || !lift) return null;
  return {
    id,
    athleteId: text(row, "athlete_id", "user_id"),
    athleteName: text(row, "athlete_name", "display_name", "athlete"),
    lift,
    weightKg: num(row, "weight_kg", "kg", "weight"),
    achievedOn: text(row, "achieved_on", "date", "recorded_on"),
    status: normalizeStatus(row.status),
    note: text(row, "note", "notes"),
    createdAt: text(row, "created_at", "submitted_at"),
  };
}

export function normalizeRecordSubmissions(raw: unknown): RecordSubmission[] {
  const list = Array.isArray(raw)
    ? raw
    : (() => {
        const row = asRecord(raw);
        if (!row) return [];
        for (const key of ["submissions", "items", "record_submissions", "data"]) {
          if (Array.isArray(row[key])) return row[key] as unknown[];
        }
        return [];
      })();
  return list
    .map(normalizeRecordSubmission)
    .filter((row): row is RecordSubmission => row !== null)
    .sort((a, b) => {
      const rank = (row: RecordSubmission) => (row.status === "pending" ? 0 : 1);
      return rank(a) - rank(b) || String(b.createdAt ?? "").localeCompare(String(a.createdAt ?? ""));
    });
}

/** Ciało POST zgodne z istniejącym POST /records. */
export function recordSubmissionPayload(lift: string, weightKg: number, achievedOn: string) {
  return { lift, weight_kg: weightKg, achieved_on: achievedOn };
}
