"use client";

/**
 * Raport miesięczny zawodnika (pozycja 8): podgląd frekwencji, rekordów,
 * Sinclair i wykresów oraz pobranie PDF generowanego na backendzie.
 * Trener wybiera zawodnika, zawodnik widzi własny raport.
 */

import { useCallback, useEffect, useMemo, useState } from "react";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { LineChart } from "@/components/charts";
import { useFeedback } from "@/components/feedback";
import { api, apiDownload, readView, saveBlob } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { deltaLabel, monthOptions, percentLabel } from "@/lib/report";
import { useSession } from "@/lib/session";
import type { Athlete, MonthlyReport } from "@/lib/types";

function kgText(value: number | null | undefined): string {
  if (value == null) return "—";
  return `${formatKg(value).replace(".", ",")} kg`;
}

function Kpi({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <div className="rounded-2xl border border-line bg-card p-4">
      <span className="mb-2 block h-[3px] w-5 rounded bg-accent" aria-hidden />
      <p className="text-xs text-mute">{label}</p>
      <p className="mt-1 text-2xl font-extrabold tracking-tight">{value}</p>
      <p className="mt-1 text-xs text-mute">{hint}</p>
    </div>
  );
}

export function MonthlyReportScreen() {
  const { mode, user } = useSession();
  const feedback = useFeedback();
  const months = useMemo(() => monthOptions(12), []);
  const [month, setMonth] = useState(months[0]?.key ?? "");
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [selectedId, setSelectedId] = useState<string>("");
  const [report, setReport] = useState<MonthlyReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const staff = mode === "coach" || mode === "admin";
  const previewId = readView();

  const athleteId = previewId ?? (staff ? selectedId : (user?.id ?? ""));

  useEffect(() => {
    if (!staff || previewId) return;
    api<Athlete[]>("/athletes")
      .then((rows) => {
        setAthletes(rows);
        setSelectedId((current) => current || rows[0]?.user_id || "");
      })
      .catch(() => setAthletes([]));
  }, [staff, previewId]);

  const load = useCallback(() => {
    if (!athleteId || !month) return;
    api<MonthlyReport>(`/athletes/${athleteId}/monthly-report/summary?month=${month}`)
      .then((data) => {
        setReport(data);
        setError(null);
      })
      .catch((err: unknown) => {
        setReport(null);
        setError(err instanceof Error ? err.message : "Nie udało się wczytać raportu");
      })
      .finally(() => setLoading(false));
  }, [athleteId, month]);

  useEffect(load, [load]);

  const download = async () => {
    if (!athleteId || downloading) return;
    setDownloading(true);
    try {
      const { blob, filename } = await apiDownload(
        `/athletes/${athleteId}/monthly-report?month=${month}`,
      );
      saveBlob(filename, blob);
      feedback.toast("Raport PDF pobrany.");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się pobrać raportu PDF");
    } finally {
      setDownloading(false);
    }
  };

  const maxVolume = Math.max(1, ...(report?.weeks.map((week) => week.volume_kg) ?? [1]));

  return (
    <div className="flex flex-col gap-5">
      <PageTitle
        title="Raport miesięczny"
        hint="Frekwencja, rekordy, Sinclair i wykresy miesiąca — do pobrania jako PDF."
      />
      <Card>
        <div className="grid gap-3 sm:grid-cols-3">
          {staff && !previewId ? (
            <Field label="Zawodnik">
              <select
                className={fieldClass}
                value={athleteId}
                onChange={(event) => { setSelectedId(event.target.value); setReport(null); setLoading(true); }}
              >
                {athletes.map((athlete) => (
                  <option key={athlete.user_id} value={athlete.user_id}>
                    {athlete.display_name}
                    {athlete.group_name ? ` · ${athlete.group_name}` : ""}
                  </option>
                ))}
              </select>
            </Field>
          ) : null}
          <Field label="Miesiąc">
            <select
              className={fieldClass}
              value={month}
              onChange={(event) => { setMonth(event.target.value); setReport(null); setLoading(true); }}
            >
              {months.map((option) => (
                <option key={option.key} value={option.key}>
                  {option.label}
                </option>
              ))}
            </select>
          </Field>
          <div className="flex items-end">
            <Button disabled={!report || downloading} onClick={() => void download()}>
              {downloading ? "Generuję PDF…" : "Pobierz raport PDF"}
            </Button>
          </div>
        </div>
      </Card>

      {error ? <Banner kind="error">{error}</Banner> : null}
      {loading && !report ? <Pending /> : null}
      {!loading && !report && !error ? (
        <Empty title="Brak danych" text="Wybierz zawodnika i miesiąc, aby zobaczyć raport." />
      ) : null}

      {report ? (
        <>
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-lg font-bold">
              {report.athlete_name} · {report.month_label}
            </h2>
            {report.group_name ? <Badge>{report.group_name}</Badge> : null}
            {report.weight_category ? <Badge>kategoria {report.weight_category} kg</Badge> : null}
            {report.readiness_alerts > 0 ? (
              <Badge tone="warn">alerty gotowości: {report.readiness_alerts}</Badge>
            ) : null}
          </div>

          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <Kpi
              label="Frekwencja"
              value={percentLabel(report.attendance_rate)}
              hint={`${report.present + report.late} obecności · ${report.planned_sessions} planów`}
            />
            <Kpi
              label="Dwubój"
              value={kgText(report.total_kg)}
              hint={deltaLabel(report.total_delta_kg, " kg")}
            />
            <Kpi
              label="Sinclair"
              value={
                report.sinclair == null
                  ? "—"
                  : report.sinclair.toLocaleString("pl-PL", { maximumFractionDigits: 2 })
              }
              hint={deltaLabel(report.sinclair_delta, " pkt")}
            />
            <Kpi
              label="Objętość"
              value={`${report.volume_kg.toLocaleString("pl-PL")} kg`}
              hint={`${report.logged_sessions} sesji · ${report.sets} serii`}
            />
          </div>

          <div className="grid gap-5 lg:grid-cols-2">
            <Card>
              <h3 className="font-bold">Frekwencja i rekordy</h3>
              <dl className="mt-3 flex flex-col gap-2 text-sm">
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Obecności (w tym spóźnienia)</dt>
                  <dd className="font-semibold">
                    {report.present + report.late} ({report.late} spóźnień)
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Nieobecności usprawiedliwione</dt>
                  <dd className="font-semibold">{report.excused}</dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Nieobecności</dt>
                  <dd className="font-semibold">{report.absent}</dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Zaliczone serie</dt>
                  <dd className="font-semibold">
                    {percentLabel(report.success_rate)} z {report.sets} serii
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Rwanie / podrzut</dt>
                  <dd className="font-semibold">
                    {kgText(report.snatch_kg)} / {kgText(report.clean_and_jerk_kg)}
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Masa ciała</dt>
                  <dd className="font-semibold">
                    {kgText(report.body_weight_kg)} ·{" "}
                    {deltaLabel(report.body_weight_delta_kg, " kg")}
                  </dd>
                </div>
              </dl>
              <div
                className="mt-4 h-2 overflow-hidden rounded-full bg-line"
                role="img"
                aria-label={`Frekwencja ${percentLabel(report.attendance_rate)}`}
              >
                <div
                  className="h-full rounded-full bg-accent transition-all"
                  style={{ width: `${Math.round((report.attendance_rate ?? 0) * 100)}%` }}
                />
              </div>
              <h4 className="mt-5 font-semibold">Nowe rekordy w miesiącu</h4>
              {report.records_in_month.length === 0 ? (
                <p className="mt-1 text-sm text-mute">
                  W tym miesiącu nie zapisano nowych rekordów.
                </p>
              ) : (
                <ul className="mt-2 flex flex-col gap-1.5 text-sm">
                  {report.records_in_month.map((record, index) => (
                    <li key={index} className="flex justify-between gap-3">
                      <span>
                        <span className="mr-2 inline-block h-2 w-2 rounded-full bg-accent" aria-hidden />
                        {record.lift_label}
                      </span>
                      <span className="font-semibold">
                        {kgText(record.weight_kg)}
                        <span className="ml-2 font-normal text-mute">{record.achieved_on}</span>
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>

            <Card>
              <h3 className="font-bold">Objętość tygodniowa</h3>
              <div className="mt-4 flex h-36 items-end gap-3" role="img"
                aria-label={`Objętość tygodniowa: ${report.weeks.map((w) => `${w.label}: ${w.volume_kg} kg`).join(", ")}`}>
                {report.weeks.map((week) => (
                  <div key={week.label} className="flex flex-1 flex-col items-center gap-1">
                    <span className="text-xs text-mute">
                      {week.volume_kg.toLocaleString("pl-PL")}
                    </span>
                    <div
                      className="w-full max-w-14 rounded-t-lg bg-accent/80"
                      style={{ height: `${Math.max(3, (week.volume_kg / maxVolume) * 96)}px` }}
                    />
                    <span className="text-xs text-mute">{week.label}</span>
                  </div>
                ))}
              </div>
              <div className="mt-5">
                <LineChart
                  label="Dwubój (kg)"
                  points={report.sinclair_points.map((point) => ({
                    x: point.date,
                    y: point.total_kg,
                  }))}
                  emptyText="Brak rekordów dwuboju do końca tego miesiąca."
                />
              </div>
            </Card>
          </div>

          <div className="grid gap-5 lg:grid-cols-2">
            <Card>
              <h3 className="font-bold">Gotowość</h3>
              <dl className="mt-3 flex flex-col gap-2 text-sm">
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Check-inów</dt>
                  <dd className="font-semibold">{report.readiness_checkins}</dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Średni wynik</dt>
                  <dd className="font-semibold">
                    {report.readiness_avg_score == null
                      ? "—"
                      : `${Math.round(report.readiness_avg_score)}/100`}
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Średni sen</dt>
                  <dd className="font-semibold">
                    {report.readiness_avg_sleep_hours == null
                      ? "—"
                      : `${String(report.readiness_avg_sleep_hours).replace(".", ",")} h`}
                  </dd>
                </div>
                <div className="flex justify-between gap-3">
                  <dt className="text-mute">Dni z alertem</dt>
                  <dd className="font-semibold">{report.readiness_alerts}</dd>
                </div>
              </dl>
            </Card>
            <Card>
              <h3 className="font-bold">Najczęstsze ćwiczenia</h3>
              {report.top_exercises.length === 0 ? (
                <p className="mt-2 text-sm text-mute">Brak zapisanych serii w tym miesiącu.</p>
              ) : (
                <ul className="mt-3 flex flex-col gap-2 text-sm">
                  {report.top_exercises.map((exercise) => (
                    <li key={exercise.name} className="flex justify-between gap-3">
                      <span>{exercise.name}</span>
                      <span className="text-mute">
                        {exercise.sets} serii · maks. {kgText(exercise.best_kg)}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          </div>
        </>
      ) : null}
    </div>
  );
}
