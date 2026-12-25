"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { LineChart } from "@/components/charts";
import { BodyMassForm } from "@/components/body-mass-form";
import { PremiumDatePicker } from "@/components/date-picker";
import { Banner, Button, Card, Empty, Field, GroupRow, GroupedList, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg, todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";
import { filterWeightRange, weightForecast, weightRanges, type WeightRange } from "@/lib/weight-goal";
import { lifts, t } from "@/lib/i18n/pl";
import type { RecordsView } from "@/lib/types";
import { useAthleteQuery } from "./shared";

export function RecordsScreen() {
  const query = useAthleteQuery();
  const [data, setData] = useState<RecordsView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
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
    setKgError(null);
    try {
      await api("/records", {
        method: "POST",
        body: JSON.stringify({ lift, weight_kg: parsed.value, achieved_on: achievedOn }),
      });
      setKg("");
      setInfo(t.saved);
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
        body: JSON.stringify({ weight_kg: kg, recorded_on: recordedOn }),
      });
      setInfo(t.saved);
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
      const athleteId = query ? query.split("=")[1] : null;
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

  if (!data && !error) return <Pending />;
  const current = data?.current;
  const official = ["snatch", "clean_and_jerk", "total"] as const;
  const training = ["back_squat", "front_squat", "deadlift"] as const;
  const achievedOnFor = (liftKey: string) =>
    data?.history.filter((row) => row.lift === liftKey).sort((a, b) => b.achieved_on.localeCompare(a.achieved_on))[0]?.achieved_on;
  const hasOfficial = official.some((key) => current?.[key] != null);
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.records} hint="Oficjalne boje dwuboju osobno, rekordy treningowe osobno." />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <GroupedList label="Oficjalne rekordy">
        {hasOfficial ? official.map((key) => (
          <GroupRow
            key={key}
            icon="trophy"
            title={lifts[key]}
            hint={achievedOnFor(key) ? `Ustanowiony ${achievedOnFor(key)}` : "Z rekordów rwania i podrzutu"}
            value={<span className="text-xl font-black text-paper tabular-nums">{formatKg(current?.[key] ?? null)}<span className="ml-1 text-xs font-bold text-mute">kg</span></span>}
          />
        )) : (
          <div className="p-4">
            <Empty icon="trophy" title="Brak oficjalnych rekordów" text="Wpisz rwanie i podrzut poniżej — dwubój i Sinclair policzą się same." />
          </div>
        )}
        <GroupRow
          icon="ranking"
          title={t.sinclair}
          hint={current?.sinclair == null
            ? [!current?.body_weight_kg ? "Wpisz masę ciała poniżej." : "", !current?.sex ? "Brakuje płci w profilu." : "", current?.snatch == null || current?.clean_and_jerk == null ? "Potrzebne rwanie i podrzut." : ""].filter(Boolean).join(" ")
            : `Masa ciała ${formatKg(current?.body_weight_kg)} kg`}
          value={<span className="text-xl font-black text-accent-text tabular-nums">{current?.sinclair == null ? "—" : formatKg(current.sinclair)}<span className="ml-1 text-xs font-bold text-mute">pkt</span></span>}
        />
      </GroupedList>
      <GroupedList label="Rekordy treningowe">
        {training.map((key) => (
          <GroupRow
            key={key}
            icon="progress"
            title={lifts[key]}
            hint={achievedOnFor(key) ? `Ustanowiony ${achievedOnFor(key)}` : "Brak wpisu"}
            value={<span className="text-lg font-black text-paper tabular-nums">{formatKg(current?.[key] ?? null)}<span className="ml-1 text-xs font-bold text-mute">kg</span></span>}
          />
        ))}
        <GroupRow
          icon="target"
          title={t.bodyWeight}
          hint="Ostatni wpis masy"
          value={<span className="text-lg font-black text-paper tabular-nums">{formatKg(current?.body_weight_kg)}<span className="ml-1 text-xs font-bold text-mute">kg</span></span>}
        />
      </GroupedList>
      <Card>
        <h2 className="mb-3 text-lg font-semibold">Masa ciała i cel</h2>
        <div className="mb-3 flex flex-wrap gap-2">
          {weightRanges.map((range) => (
            <button
              key={range.key}
              type="button"
              aria-pressed={weightRange === range.key}
              onClick={() => setWeightRange(range.key)}
              className={`min-h-10 rounded-full px-3 text-sm font-semibold ${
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
        {bodyError ? <p className="mt-2 text-sm text-danger">{bodyError}</p> : null}
      </Card>
      <Card>
        <form onSubmit={addRecord} className="flex flex-wrap items-end gap-3">
          <Field label={t.records}>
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
          <Field label={t.date}>
            <PremiumDatePicker value={achievedOn} onChange={setAchievedOn} />
          </Field>
          <Field label={t.kg} error={kgError}>
            <input className={fieldClass} inputMode="decimal" value={kg} onChange={(e) => setKg(e.target.value)} />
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
                <PremiumDatePicker value={editDate} onChange={setEditDate} />
                <input className={fieldClass} inputMode="decimal" value={editKg} onChange={(e) => setEditKg(e.target.value)} />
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
                <Button tone="danger" onClick={() => void removeRecord(row.id)}>
                  {t.archive}
                </Button>
              </div>
            ) : null}
          </div>
        ))}
      </div>
    </div>
  );
}
