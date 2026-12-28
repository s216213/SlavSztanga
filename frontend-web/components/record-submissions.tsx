"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { PremiumDatePicker } from "@/components/date-picker";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, CardHead, Field, fieldClass } from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import { formatKg, futureDateError, todayIso } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import { parseKg } from "@/lib/numbers";
import {
  normalizeRecordSubmissions,
  recordSubmissionPayload,
  recordSubmissionStatusMeta,
  type RecordSubmission,
  type RecordSubmissionStatus,
} from "@/lib/record-submissions";
import { useSession } from "@/lib/session";

/**
 * Zgłoszenia rekordów (GET/POST /record-submissions,
 * PATCH /record-submissions/{id} { status }).
 * - variant="athlete": formularz zgłoszenia + własne zgłoszenia (ekran Rekordy).
 * - variant="review": kolejka akceptacji trenera/superadmina (pulpit) —
 *   renderuje się tylko, gdy są oczekujące zgłoszenia.
 * Brak endpointu (404/501, backend jeszcze nie wdrożony) nie psuje ekranu:
 * zawodnik widzi spokojny komunikat, pulpit trenera nic nie pokazuje.
 */
export function RecordSubmissions({ variant }: { variant: "athlete" | "review" }) {
  const session = useSession();
  const feedback = useFeedback();
  const [rows, setRows] = useState<RecordSubmission[] | null>(null);
  const [unavailable, setUnavailable] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lift, setLift] = useState("snatch");
  const [kg, setKg] = useState("");
  const [achievedOn, setAchievedOn] = useState(todayIso());
  const [kgError, setKgError] = useState<string | null>(null);
  const [dateError, setDateError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const canReview = session.mode === "coach" || session.mode === "admin";

  const reload = useCallback(async () => {
    try {
      const data = await api<unknown>("/record-submissions");
      setRows(normalizeRecordSubmissions(data));
      setUnavailable(false);
    } catch (err) {
      if (err instanceof ApiError && (err.status === 404 || err.status === 501)) {
        setUnavailable(true);
        setRows([]);
        return;
      }
      throw err;
    }
  }, []);

  useEffect(() => {
    let live = true;
    api<unknown>("/record-submissions")
      .then((data) => {
        if (!live) return;
        setRows(normalizeRecordSubmissions(data));
        setUnavailable(false);
      })
      .catch((err: unknown) => {
        if (!live) return;
        if (err instanceof ApiError && (err.status === 404 || err.status === 501)) {
          setUnavailable(true);
          setRows([]);
        } else {
          setError(err instanceof Error ? err.message : t.error);
        }
      });
    return () => {
      live = false;
    };
  }, []);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const parsed = parseKg(kg, "Rekord", 0.5, 500);
    if ("error" in parsed) {
      setKgError(parsed.error);
      return;
    }
    const badDate = futureDateError(achievedOn, "Data rekordu");
    if (badDate) {
      setDateError(badDate);
      return;
    }
    setKgError(null);
    setDateError(null);
    setError(null);
    try {
      await api("/record-submissions", {
        method: "POST",
        body: JSON.stringify(recordSubmissionPayload(lift, parsed.value, achievedOn)),
      });
      setKg("");
      feedback.toast("Zgłoszono rekord do akceptacji trenera");
      await reload();
    } catch (err) {
      if (err instanceof ApiError && (err.status === 404 || err.status === 501)) {
        setUnavailable(true);
        return;
      }
      setKgError(err instanceof Error ? err.message : t.error);
    }
  }

  async function decide(row: RecordSubmission, status: Exclude<RecordSubmissionStatus, "pending">) {
    const ok = await feedback.confirm(
      status === "approved"
        ? `Zaakceptować rekord ${lifts[row.lift] ?? row.lift} ${formatKg(row.weightKg)} kg?`
        : `Odrzucić zgłoszenie ${lifts[row.lift] ?? row.lift} ${formatKg(row.weightKg)} kg?`,
    );
    if (!ok) return;
    setBusyId(row.id);
    setError(null);
    try {
      await api(`/record-submissions/${row.id}`, {
        method: "PATCH",
        body: JSON.stringify({ status }),
      });
      feedback.toast(status === "approved" ? "Rekord zaakceptowany" : "Zgłoszenie odrzucone");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setBusyId(null);
    }
  }

  if (variant === "review") {
    const pending = (rows ?? []).filter((row) => row.status === "pending");
    if (error && pending.length === 0) {
      return (
        <Card>
          <CardHead kicker="Rekordy" title="Zgłoszenia do akceptacji" hint="Nie udało się wczytać zgłoszeń — to nie znaczy, że kolejka jest pusta." />
          <Banner kind="error">{error}</Banner>
        </Card>
      );
    }
    if (unavailable || pending.length === 0) return null;
    return (
      <Card>
        <CardHead
          kicker="Rekordy"
          title={`Zgłoszenia do akceptacji (${pending.length})`}
          hint="Zaakceptowany rekord trafia do oficjalnych rekordów zawodnika."
        />
        {error ? <Banner kind="error">{error}</Banner> : null}
        <SubmissionList rows={pending} canReview={canReview} busyId={busyId} onDecide={decide} />
      </Card>
    );
  }

  return (
    <Card>
      <CardHead
        kicker="Rekordy"
        title="Zgłoś rekord do akceptacji"
        hint="Trener zatwierdza zgłoszenie, zanim stanie się oficjalnym rekordem."
      />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {unavailable ? (
        <p className="rounded-[24px] bg-raised px-5 py-4 text-[15px] leading-relaxed text-mute">
          Zgłoszenia rekordów będą dostępne po wdrożeniu tej funkcji na serwerze.
          Na razie wpisuj rekordy formularzem poniżej.
        </p>
      ) : (
        <>
          <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
            <Field label="Bój">
              <select className={fieldClass} value={lift} onChange={(e) => setLift(e.target.value)}>
                {Object.entries(lifts)
                  .filter(([key]) => key !== "total")
                  .map(([key, label]) => (
                    <option key={key} value={key}>
                      {label}
                    </option>
                  ))}
              </select>
            </Field>
            <Field label={t.date} error={dateError}>
              <PremiumDatePicker value={achievedOn} onChange={(value) => { setAchievedOn(value); setDateError(null); }} />
            </Field>
            <Field label={t.kg} error={kgError}>
              <input
                className={fieldClass}
                inputMode="decimal"
                placeholder="np. 84"
                aria-invalid={Boolean(kgError)}
                value={kg}
                onChange={(e) => { setKg(e.target.value); setKgError(null); }}
              />
            </Field>
            <Button type="submit">Zgłoś rekord</Button>
          </form>
          {rows && rows.length > 0 ? (
            <div className="mt-6">
              <h3 className="mb-3 text-sm font-black tracking-wide text-mute uppercase">
                Twoje zgłoszenia
              </h3>
              <SubmissionList rows={rows} canReview={canReview} busyId={busyId} onDecide={decide} />
            </div>
          ) : null}
        </>
      )}
    </Card>
  );
}

function SubmissionList({
  rows,
  canReview,
  busyId,
  onDecide,
}: {
  rows: RecordSubmission[];
  canReview: boolean;
  busyId: string | null;
  onDecide: (row: RecordSubmission, status: "approved" | "rejected") => Promise<void>;
}) {
  return (
    <ul className="grid gap-3">
      {rows.map((row) => {
        const meta = recordSubmissionStatusMeta[row.status];
        return (
          <li
            key={row.id}
            className="flex flex-wrap items-center gap-3 rounded-[24px] border border-line bg-ink px-5 py-4"
          >
            <div className="min-w-0 flex-1">
              <p className="text-[15px] font-bold">
                {row.athleteName ? `${row.athleteName} · ` : ""}
                {lifts[row.lift] ?? row.lift} · {formatKg(row.weightKg)} kg
              </p>
              <p className="mt-0.5 text-sm text-mute">
                {row.achievedOn ?? "—"}
                {row.note ? ` · ${row.note}` : ""}
              </p>
            </div>
            <Badge tone={meta.tone}>{meta.label}</Badge>
            {canReview && row.status === "pending" ? (
              <div className="flex gap-2">
                <Button disabled={busyId === row.id} onClick={() => void onDecide(row, "approved")}>
                  Akceptuj
                </Button>
                <Button
                  tone="danger"
                  disabled={busyId === row.id}
                  onClick={() => void onDecide(row, "rejected")}
                >
                  Odrzuć
                </Button>
              </div>
            ) : null}
          </li>
        );
      })}
    </ul>
  );
}
