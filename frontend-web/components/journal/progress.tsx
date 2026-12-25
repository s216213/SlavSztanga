"use client";

import { useEffect, useState } from "react";
import { PerformanceScreen } from "@/components/performance/screen";
import { Banner, Card, Empty, Icon, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { AchievementView } from "@/lib/types";

export function ProgressScreen() {
  return <PerformanceScreen />;
}

export function AchievementsScreen({ athleteId }: { athleteId?: string }) {
  const [rows, setRows] = useState<AchievementView[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    const path = athleteId ? `/athletes/${athleteId}/achievements` : null;
    if (!path) return;
    api<{ achievements: AchievementView[] }>(path)
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [athleteId]);
  if (!athleteId) return <Empty text="Brak profilu zawodnika." />;
  if (error && !rows) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  const earned = rows.filter((row) => row.earned).length;
  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Odznaki
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
              {t.achievements}
            </h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              Rekordy, regularność i pierwsze kroki — pasek pokazuje, jak blisko jesteś
              kolejnej odznaki.
            </p>
          </div>
          <div className="min-w-[76px] rounded-2xl border border-accent/40 bg-accent/10 px-3.5 py-3 text-center shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]">
            <p className="text-2xl leading-none font-black tracking-tight text-accent-text tabular-nums">
              {earned}/{rows.length}
            </p>
            <p className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">Zdobyte</p>
          </div>
        </div>
        {rows.length > 0 ? (
          <div
            className="relative mt-5 h-2 overflow-hidden rounded-full bg-line/60"
            role="progressbar"
            aria-valuenow={earned}
            aria-valuemin={0}
            aria-valuemax={rows.length}
            aria-label={`Zdobyte osiągnięcia: ${earned} z ${rows.length}`}
          >
            <div
              className="h-full rounded-full bg-accent transition-[width] duration-700"
              style={{ width: `${Math.round((earned / rows.length) * 100)}%` }}
            />
          </div>
        ) : null}
      </header>
      {rows.length === 0 ? (
        <Empty
          title="Brak osiągnięć"
          text="Trener nie zdefiniował jeszcze odznak. Pojawią się tutaj, gdy tylko powstaną."
        />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          {rows.map((row) => {
            const target = row.target && row.target > 0 ? row.target : 1;
            const current = Math.min(row.progress ?? (row.earned ? target : 0), target);
            const width = Math.round((current / target) * 100);
            return (
              <Card
                key={row.id}
                className={`rounded-[24px] p-4 sm:p-5 ${
                  row.earned
                    ? "border-accent/50 shadow-[0_20px_44px_-24px_rgba(212,245,66,0.55)]"
                    : "opacity-80"
                }`}
              >
                <div className="flex items-start gap-3">
                  <span
                    aria-hidden
                    className={`grid h-11 w-11 shrink-0 place-items-center rounded-2xl border ${
                      row.earned
                        ? "border-accent/50 bg-accent/15 text-accent-text shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]"
                        : "border-line bg-raised text-faint"
                    }`}
                  >
                    <Icon name="achievements" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="text-lg leading-snug font-extrabold tracking-[-0.01em] break-words">
                      {row.name}
                    </p>
                    <p className="mt-0.5 text-sm leading-relaxed break-words text-mute">{row.description}</p>
                  </div>
                  {row.earned ? (
                    <span className="shrink-0 rounded-full bg-accent px-2.5 py-1 text-[11px] font-black tracking-wide text-on-accent uppercase">
                      Zdobyte
                    </span>
                  ) : null}
                </div>
                <div
                  className="mt-4 h-2 overflow-hidden rounded-full bg-line/60"
                  role="progressbar"
                  aria-valuenow={width}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-label={`Postęp: ${row.name}`}
                >
                  <div
                    className="h-full rounded-full bg-accent transition-[width] duration-700"
                    style={{ width: `${width}%` }}
                  />
                </div>
                <p className="mt-1.5 flex justify-between text-xs font-semibold text-faint tabular-nums">
                  <span>{row.earned ? "Odznaka na koncie" : `${formatKg(current)} / ${formatKg(target)}`}</span>
                  <span className={row.earned ? "text-accent-text" : ""}>{width}%</span>
                </p>
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
}
