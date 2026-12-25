"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { LineChart } from "@/components/charts";
import { Modal } from "@/components/modal";
import { AnimatedNumber } from "@/components/premium";
import { Banner, Button, Card, Empty, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { normalizeStats, type AthleteStats, type SeriesPoint } from "@/lib/performance";

type Metric = "sinclair" | "total" | "snatch" | "clean" | "volume";
const METRICS: { id: Metric; label: string; unit: string }[] = [
  { id: "sinclair", label: "Sinclair", unit: "pkt" },
  { id: "total", label: "Dwubój", unit: "kg" },
  { id: "snatch", label: "Rwanie", unit: "kg" },
  { id: "clean", label: "Podrzut", unit: "kg" },
  { id: "volume", label: "Objętość", unit: "kg" },
];

export function StatsSection({ athleteId }: { athleteId: string }) {
  const [stats, setStats] = useState<AthleteStats | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [metric, setMetric] = useState<Metric>("sinclair");
  const [detail, setDetail] = useState(false);

  useEffect(() => {
    let live = true;
    api<unknown>(`/athletes/${athleteId}/stats`)
      .then((data) => { if (live) setStats(normalizeStats(data)); })
      .catch(async (err: unknown) => {
        // Defensywnie: starszy backend bez /stats — składamy z form/progress.
        try {
          const [form, progress] = await Promise.all([
            api<Record<string, unknown>>(`/athletes/${athleteId}/form`).catch(() => ({})),
            api<Record<string, unknown>>(`/progress?athlete_id=${athleteId}`).catch(() => ({})),
          ]);
          if (!live) return;
          const merged = normalizeStats({ ...progress, ...form });
          if (merged.sinclair.length || merged.total.length || merged.records.total != null) setStats(merged);
          else { setStats(merged); setError(err instanceof Error ? err.message : "Brak statystyk."); }
        } catch { if (live) { setStats(normalizeStats(null)); setError("Nie udało się wczytać statystyk."); } }
      });
    return () => { live = false; };
  }, [athleteId]);

  if (!stats) return <Pending />;
  const series: Record<Metric, SeriesPoint[]> = {
    sinclair: stats.sinclair, total: stats.total, snatch: stats.snatch, clean: stats.clean, volume: stats.volume,
  };
  const current = METRICS.find((m) => m.id === metric) ?? METRICS[0];
  const points = series[metric].map((p) => ({ x: p.date, y: p.value }));
  const hasAny = METRICS.some((m) => series[m.id].length) || stats.records.total != null;
  const delta = points.length > 1 ? points[points.length - 1].y - points[0].y : null;

  return (
    <div className="flex flex-col gap-3">
      {error && !hasAny ? <Banner kind="warn">Statystyki niedostępne: {error}</Banner> : null}
      {!hasAny ? (
        <Empty title="Brak statystyk" text="Pojawią się po pierwszym zapisanym treningu, rekordzie albo starcie." href="/records" action="Zobacz rekordy" />
      ) : (
        <>
          <Card className="rounded-[24px]">
            <div className="flex flex-wrap items-end justify-between gap-4">
              <div>
                <p className="text-xs font-bold tracking-[0.18em] text-faint uppercase">Sinclair</p>
                <p className="text-5xl font-black tracking-tight text-accent-text"><AnimatedNumber value={stats.records.sinclair ?? stats.sinclair.at(-1)?.value ?? null} decimals={1} /></p>
                <p className="mt-1 text-sm text-mute">
                  Dwubój {formatKg(stats.records.total ?? stats.total.at(-1)?.value)} kg · rwanie {formatKg(stats.records.snatch)} · podrzut {formatKg(stats.records.clean)}
                  {stats.records.bodyWeightKg != null ? ` · masa ${formatKg(stats.records.bodyWeightKg)} kg` : ""}
                </p>
              </div>
              <div className="text-right">
                <p className="text-2xl font-black">{stats.attendance.percent != null ? `${Math.round(stats.attendance.percent)}%` : "—"}</p>
                <p className="text-xs text-mute">obecność {stats.attendance.total ? `${stats.attendance.present}/${stats.attendance.total}` : ""}{stats.attendance.streak != null ? ` · seria ${stats.attendance.streak}` : ""}</p>
              </div>
            </div>
            {stats.attendance.percent != null ? (
              <div className="mt-4 h-2 overflow-hidden rounded-full bg-line/60" role="progressbar" aria-valuenow={Math.round(stats.attendance.percent)} aria-valuemin={0} aria-valuemax={100} aria-label="Obecność">
                <div className="h-full rounded-full bg-accent transition-[width] duration-700" style={{ width: `${Math.min(100, stats.attendance.percent)}%` }} />
              </div>
            ) : null}
          </Card>

          <Card className="rounded-[24px]">
            <div className="scrollbar-none mb-4 flex gap-2 overflow-x-auto" role="tablist" aria-label="Metryka wykresu">
              {METRICS.map((item) => (
                <button key={item.id} type="button" role="tab" aria-selected={metric === item.id} onClick={() => setMetric(item.id)}
                  className={`min-h-11 shrink-0 rounded-full px-4 text-sm font-semibold ${metric === item.id ? "bg-accent text-on-accent" : "border border-line text-mute hover:text-paper"}`}>
                  {item.label}
                </button>
              ))}
              <Button tone="ghost" className="ml-auto shrink-0" onClick={() => setDetail(true)}>Szczegóły</Button>
            </div>
            <LineChart points={points} label={`${current.label} w czasie`} unit={current.unit}
              emptyText={`Brak danych: ${current.label.toLowerCase()}. Pojawią się po kolejnych wpisach.`} />
            {delta != null ? (
              <p className="mt-2 text-sm text-mute">Zmiana w okresie: <strong className={delta >= 0 ? "text-good" : "text-danger"}>{delta >= 0 ? "+" : ""}{formatKg(delta)} {current.unit}</strong></p>
            ) : null}
          </Card>

          <div className="grid gap-3 sm:grid-cols-3">
            {[
              ["Objętość łącznie", stats.volumeTotalKg != null ? `${Math.round(stats.volumeTotalKg).toLocaleString("pl-PL")} kg` : "—"],
              ["Rekord dwuboju", stats.records.total != null ? `${formatKg(stats.records.total)} kg` : "—"],
              ["Seria obecności", stats.attendance.streak != null ? `${stats.attendance.streak}` : "—"],
            ].map(([label, value]) => (
              <Card key={label} className="rounded-[24px] py-4">
                <p className="text-xs font-bold tracking-wide text-faint uppercase">{label}</p>
                <p className="mt-1 text-2xl font-black">{value}</p>
              </Card>
            ))}
          </div>
          {stats.comparison.length ? (
            <Card className="rounded-[24px]">
              <h3 className="font-bold">Porównania</h3>
              <ul className="mt-2 grid gap-1 text-sm sm:grid-cols-2">
                {stats.comparison.map((row) => (
                  <li key={row.label} className="flex justify-between gap-3 rounded-xl border border-line px-3 py-2"><span className="text-mute">{row.label}</span><strong>{row.value}</strong></li>
                ))}
              </ul>
            </Card>
          ) : null}
          <p className="text-sm text-mute">Rekordy i masę ciała edytujesz w <Link href="/records" className="font-semibold text-accent-text underline-offset-2 hover:underline">Rekordach</Link>.</p>
        </>
      )}
      <Modal open={detail} onClose={() => setDetail(false)} title={`${current.label} — szczegóły`} icon="progress" wide>
        {points.length === 0 ? <p className="text-mute">Brak punktów danych.</p> : (
          <ul className="grid max-h-[55dvh] gap-1 overflow-auto text-sm">
            {[...points].reverse().map((point, i) => (
              <li key={`${point.x}-${i}`} className="flex justify-between rounded-xl border border-line px-3 py-2"><span className="text-mute">{point.x}</span><strong>{formatKg(point.y)} {current.unit}</strong></li>
            ))}
          </ul>
        )}
        <Button className="mt-4" onClick={() => setDetail(false)}>Zamknij</Button>
      </Modal>
    </div>
  );
}
