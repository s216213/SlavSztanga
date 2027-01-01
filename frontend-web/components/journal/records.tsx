"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { LineChart } from "@/components/charts";
import { BodyMassForm } from "@/components/body-mass-form";
import { RecordSubmissions } from "@/components/record-submissions";
import { PremiumDatePicker } from "@/components/date-picker";
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg, futureDateError, todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";
import { filterWeightRange, weightForecast, weightRanges, type WeightRange } from "@/lib/weight-goal";
import { lifts, t } from "@/lib/i18n/pl";
import type { RecordsView } from "@/lib/types";
import { useAthleteId, useAthleteQuery } from "./shared";

export function RecordsScreen() {
  const athleteId = useAthleteId();
  const query = useAthleteQuery();
  const [data, setData] = useState<RecordsView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [kg, setKg] = useState("");
  const [achievedOn, setAchievedOn] = useState(todayIso());
  const [weights, setWeights] = useState<{ recorded_on: string; weight_kg: number }[]>([]);
  const [weightTarget, setWeightTarget] = useState<number | null>(null);
  const [weightTargetInput, setWeightTargetInput] = useState("");
  const [weightRange, setWeightRange] = useState<WeightRange>("all");
  const [editId, setEditId] = useState<string | null>(null);
  const [editKg, setEditKg] = useState("");
  const [editDate, setEditDate] = useState("");
  const [lift, setLift] = useState("snatch");
  const [kgError, setKgError] = useState<string | null>(null);
  const [dateError, setDateError] = useState<string | null>(null);
  const [bodyError, setBodyError] = useState<string | null>(null);
  const feedback = useFeedback();

  const reload = useCallback(() => {
    const suffix = query ? `?${query}` : "";
    return Promise.all([
      api<RecordsView>(`/records${suffix}`),
      api<{
        entries: { recorded_on: string; weight_kg: number }[];
        target_weight_kg: number | null;
      }>(`/body-weight${suffix}`),
    ]).then(([records, weight]) => {
      setData(records);
      setWeights(weight.entries);
      setWeightTarget(weight.target_weight_kg ?? null);
      setWeightTargetInput(
        weight.target_weight_kg != null ? String(weight.target_weight_kg).replace(".", ",") : "",
      );
    });
  }, [query]);

  useEffect(() => {
    reload().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [reload]);

  async function addRecord(event: FormEvent) {
    event.preventDefault();
    setError(null);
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
    try {
      await api("/records", {
        method: "POST",
        body: JSON.stringify({
          athlete_id: athleteId,
          lift,
          weight_kg: parsed.value,
          achieved_on: achievedOn,
        }),
      });
      setKg("");
      feedback.toast(t.saved);
      await reload();
    } catch (err) {
      setKgError(err instanceof Error ? err.message : t.error);
    }
  }

  async function addBody(kg: number, recordedOn: string) {
    setError(null);
    setBodyError(null);
    try {
      await api("/body-weight", {
        method: "POST",
        body: JSON.stringify({ athlete_id: athleteId, weight_kg: kg, recorded_on: recordedOn }),
      });
      feedback.toast(t.saved);
      await reload();
    } catch (err) {
      setBodyError(err instanceof Error ? err.message : t.error);
    }
  }

  async function saveWeightTarget(event: FormEvent) {
    event.preventDefault();
    const raw = weightTargetInput.trim();
    const parsed = raw === "" ? null : parseKg(raw, "Cel masy", 20, 300);
    if (parsed && "error" in parsed) {
      setBodyError(parsed.error);
      return;
    }
    setBodyError(null);
    try {
      await api("/body-weight/target", {
        method: "POST",
        body: JSON.stringify({
          athlete_id: athleteId,
          target_weight_kg: parsed ? parsed.value : null,
        }),
      });
      feedback.toast("Zapisano cel masy ciała");
      await reload();
    } catch (err) {
      setBodyError(err instanceof Error ? err.message : t.error);
    }
  }

  async function removeRecord(id: string) {
    const ok = await feedback.confirm("Zarchiwizować ten rekord?");
    if (!ok) return;
    try {
      await api(`/records/${id}`, { method: "DELETE" });
      feedback.toast("Zarchiwizowano rekord", () => void api(`/records/${id}/restore`, { method: "POST" }).then(() => reload()));
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function deleteRecord(row: { id: string; lift: string; weight_kg: number; achieved_on: string }) {
    const label = `${lifts[row.lift] ?? row.lift} ${formatKg(row.weight_kg)} kg z ${row.achieved_on}`;
    const ok = await feedback.confirm(
      `Usunąć na stałe rekord ${label}? Tego nie da się cofnąć, a bieżący rekord przeliczy się z pozostałej historii.`,
    );
    if (!ok) return;
    try {
      await api(`/records/${row.id}/permanent`, { method: "DELETE" });
      feedback.toast("Usunięto rekord");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (!data && !error) return <Pending />;
  const current = data?.current;
  const cards = ["snatch", "clean_and_jerk", "total", "back_squat", "front_squat", "deadlift"] as const;
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.records} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {cards.map((key) => (
          <Card key={key}>
            <p className="text-xs font-semibold tracking-wide text-faint uppercase">{lifts[key]}</p>
            <p className="mt-2 text-[30px] leading-none font-semibold">{formatKg(current?.[key] ?? null)}</p>
          </Card>
        ))}
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.bodyWeight}</p>
          <p className="mt-2 text-[30px] leading-none font-semibold">{formatKg(current?.body_weight_kg)}</p>
        </Card>
        <Card>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">{t.sinclair}</p>
          <p className="mt-2 text-[30px] leading-none font-semibold">{current?.sinclair == null ? "—" : formatKg(current.sinclair)}</p>
          {current?.sinclair == null ? (
            <p className="mt-2 text-sm text-mute">
              {!current?.body_weight_kg ? "Wpisz masę ciała poniżej. " : ""}
              {!current?.sex ? "Brakuje płci w profilu. " : ""}
              {current?.snatch == null || current?.clean_and_jerk == null ? "Potrzebny rwanie i podrzut." : ""}
            </p>
          ) : null}
        </Card>
      </div>
      <Card>
        <h2 className="mb-3 text-lg font-semibold">Masa ciała i cel</h2>
        <div className="mb-3 flex flex-wrap gap-2">
          {weightRanges.map((range) => (
            <button
              key={range.key}
              type="button"
              aria-pressed={weightRange === range.key}
              onClick={() => setWeightRange(range.key)}
              className={`min-h-11 rounded-full px-3 text-sm font-semibold ${
                weightRange === range.key ? "bg-accent text-on-accent" : "border border-line"
              }`}
            >
              {range.label}
            </button>
          ))}
        </div>
        {(() => {
          const ranged = filterWeightRange(weights, weightRange, todayIso());
          const forecast =
            weightTarget != null ? weightForecast(ranged, weightTarget, todayIso()) : null;
          return (
            <>
              <LineChart
                points={ranged.map((row) => ({ x: row.recorded_on, y: row.weight_kg }))}
                label={t.bodyWeight}
                targetValue={weightTarget}
                targetLabel={
                  weightTarget != null ? `Cel ${formatKg(weightTarget)} kg` : undefined
                }
                emptyText="Brak wpisów masy w wybranym zakresie."
              />
              {weightTarget != null && forecast ? (
                <div className="mt-3 rounded-2xl bg-[var(--raised)] p-4">
                  <p className="font-bold">Cel: {formatKg(weightTarget)} kg</p>
                  <p className="mt-1 text-sm text-mute">
                    {forecast.remainingKg === 0
                      ? "Cel osiągnięty."
                      : `Do celu pozostało: ${forecast.remainingKg > 0 ? "+" : ""}${formatKg(forecast.remainingKg)} kg`}
                  </p>
                  <p className="text-sm text-mute">
                    {forecast.etaIso
                      ? `Prognoza osiągnięcia celu: ${forecast.etaIso} (tempo ${formatKg(forecast.kgPerWeek)} kg/tydz.)`
                      : "Brak prognozy — trend z wybranego zakresu nie prowadzi do celu."}
                  </p>
                </div>
              ) : null}
            </>
          );
        })()}
        <form onSubmit={saveWeightTarget} className="mt-4 flex flex-wrap items-end gap-3">
          <Field label="Cel masy (kg)" error={bodyError}>
            <input
              className={fieldClass}
              inputMode="decimal"
              placeholder="np. 65"
              value={weightTargetInput}
              onChange={(e) => setWeightTargetInput(e.target.value)}
            />
          </Field>
          <Button type="submit" tone="line">
            Zapisz cel
          </Button>
          <span className="text-sm text-mute">Puste pole usuwa cel.</span>
        </form>
      </Card>
      <Card>
        <BodyMassForm
          showDate
          hint="Jeden wpis masy: w dniu ważenia przed zawodami (14/7/1 dzień) zalicza też checkpoint."
          onSave={addBody}
        />
      </Card>
      {athleteId ? null : <RecordSubmissions variant="athlete" />}
      <Card>
        <form onSubmit={addRecord} className="flex flex-wrap items-end gap-3">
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
            <input className={fieldClass} inputMode="decimal" aria-invalid={Boolean(kgError)} value={kg} onChange={(e) => { setKg(e.target.value); setKgError(null); }} />
          </Field>
          <Button type="submit">{t.add}</Button>
        </form>
      </Card>
      <Card>
        <h2 className="mb-2 text-lg font-semibold">Historia masy</h2>
        {weights.length === 0 ? <p className="text-mute">Brak wpisów masy ciała.</p> : null}
        {weights.map((row) => (
          <div key={row.recorded_on} className="flex items-center justify-between gap-3">
            <p className="text-sm text-mute">
              {row.recorded_on} · {formatKg(row.weight_kg)} kg
            </p>
            <Button
              tone="danger"
              onClick={() => {
                void (async () => {
                  const ok = await feedback.confirm(`Usunąć wpis masy z ${row.recorded_on}?`);
                  if (!ok) return;
                  try {
                    const suffix = query ? `&${query}` : "";
                    await api(`/body-weight?recorded_on=${row.recorded_on}${suffix}`, { method: "DELETE" });
                    feedback.toast("Usunięto wpis masy");
                    await reload();
                  } catch (err) {
                    setError(err instanceof Error ? err.message : t.error);
                  }
                })();
              }}
            >
              Usuń
            </Button>
          </div>
        ))}
      </Card>
      <div className="grid gap-2">
        {data?.history.map((row) => (
          <div key={row.id} className="flex flex-wrap items-center justify-between gap-3">
            {editId === row.id ? (
              <form
                className="flex flex-wrap items-end gap-2"
                onSubmit={(event) => {
                  event.preventDefault();
                  const parsed = parseKg(editKg, "Rekord", 0.5, 500);
                  if ("error" in parsed) {
                    setKgError(parsed.error);
                    return;
                  }
                  const badDate = futureDateError(editDate, "Data rekordu");
                  if (badDate) {
                    setDateError(badDate);
                    return;
                  }
                  setDateError(null);
                  void api(`/records/${row.id}`, {
                    method: "PATCH",
                    body: JSON.stringify({ weight_kg: parsed.value, achieved_on: editDate }),
                  })
                    .then(() => {
                      setEditId(null);
                      feedback.toast(t.saved);
                      return reload();
                    })
                    .catch((err: unknown) => setKgError(err instanceof Error ? err.message : t.error));
                }}
              >
                <Field label={t.date} error={dateError}>
                  <PremiumDatePicker value={editDate} onChange={(value) => { setEditDate(value); setDateError(null); }} />
                </Field>
                <Field label={t.kg} error={kgError}>
                  <input className={fieldClass} inputMode="decimal" aria-invalid={Boolean(kgError)} value={editKg} onChange={(e) => { setEditKg(e.target.value); setKgError(null); }} />
                </Field>
                <Button type="submit">{t.save}</Button>
              </form>
            ) : (
              <p className="text-mute">
                {row.achieved_on} · {lifts[row.lift] ?? row.lift} · {formatKg(row.weight_kg)} kg
              </p>
            )}
            {row.lift !== "total" ? (
              <div className="flex gap-2">
                <Button
                  tone="line"
                  onClick={() => {
                    setEditId(row.id);
                    setEditKg(String(row.weight_kg));
                    setEditDate(row.achieved_on);
                  }}
                >
                  Edytuj
                </Button>
                <Button tone="line" onClick={() => void removeRecord(row.id)}>
                  {t.archive}
                </Button>
                <Button tone="danger" onClick={() => void deleteRecord(row)}>
                  Usuń
                </Button>
              </div>
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}
