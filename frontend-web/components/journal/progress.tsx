"use client";

import { useEffect, useState } from "react";
import { PerformanceScreen } from "@/components/performance/screen";
import { Banner, Empty, Icon, Pending } from "@/components/ui";
import { Modal } from "@/components/modal";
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
  const [selected, setSelected] = useState<AchievementView | null>(null);
  useEffect(() => {
    const path = athleteId ? `/athletes/${athleteId}/achievements` : null;
    if (!path) return;
    api<{ achievements: AchievementView[] }>(path)
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [athleteId]);
  if (!athleteId) return <Empty icon="progress" title="Brak profilu zawodnika" text="Postępy pojawią się po przypisaniu profilu zawodnika." href="/today" action="Przejdź do dziś" />;
  if (error && !rows) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  const earned = rows.filter((row) => row.earned).length;
  const ratio = (row: AchievementView) => {
    const target = row.target && row.target > 0 ? row.target : 1;
    return row.earned ? 1 : Math.min((row.progress ?? 0) / target, 1);
  };
  const sorted = [...rows].sort((a, b) =>
    a.earned === b.earned ? ratio(b) - ratio(a) : a.earned ? -1 : 1,
  );
  const selTarget = selected?.target && selected.target > 0 ? selected.target : 1;
  const selCurrent = selected
    ? Math.min(selected.progress ?? (selected.earned ? selTarget : 0), selTarget)
    : 0;
  const selWidth = selected ? Math.round(ratio(selected) * 100) : 0;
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
              Rekordy, regularność i pierwsze kroki — dotknij odznaki, żeby zobaczyć postęp.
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
        <div className="grid grid-cols-3 gap-3 sm:grid-cols-4 lg:grid-cols-6">
          {sorted.map((row) => {
            const width = Math.round(ratio(row) * 100);
            return (
              <button
                key={row.id}
                type="button"
                onClick={() => setSelected(row)}
                aria-label={`Osiągnięcie ${row.name}, ${row.earned ? "zdobyte" : `${width}%`}`}
                className={`app-card flex aspect-[0.82] flex-col items-center justify-center gap-2 rounded-[20px] border p-3 text-center transition hover:border-accent/60 ${
                  row.earned
                    ? "border-accent/50 shadow-[0_20px_44px_-24px_rgba(212,245,66,0.55)]"
                    : "border-line opacity-85"
                }`}
              >
                <span
                  aria-hidden
                  className={`grid h-13 w-13 shrink-0 place-items-center rounded-full border ${
                    row.earned
                      ? "border-accent/50 bg-accent/15 text-accent-text shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]"
                      : "border-line bg-raised text-faint"
                  }`}
                >
                  <Icon name="achievements" />
                </span>
                <span className="line-clamp-2 text-[13px] leading-tight font-extrabold break-words">
                  {row.name}
                </span>
                <span className={`text-xs font-black ${row.earned ? "text-accent-text" : "text-mute"}`}>
                  {row.earned ? "Zdobyte" : `${width}%`}
                </span>
              </button>
            );
          })}
        </div>
      )}
      <Modal
        open={selected !== null}
        onClose={() => setSelected(null)}
        title={selected?.name ?? "Osiągnięcie"}
        hint={selected?.category || undefined}
        icon="achievements"
      >
        {selected ? (
          <div className="flex flex-col gap-4">
            {selected.description ? (
              <p className="text-sm leading-relaxed text-mute">{selected.description}</p>
            ) : null}
            <div
              className="h-2.5 overflow-hidden rounded-full bg-line/60"
              role="progressbar"
              aria-valuenow={selWidth}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-label={`Postęp: ${selected.name}`}
            >
              <div
                className="h-full rounded-full bg-accent transition-[width] duration-700"
                style={{ width: `${selWidth}%` }}
              />
            </div>
            <p className="flex justify-between text-sm font-semibold text-faint tabular-nums">
              <span>
                {selected.earned
                  ? selected.earned_at
                    ? `Zdobyte ${new Date(selected.earned_at).toLocaleDateString("pl-PL", { day: "numeric", month: "long", year: "numeric" })}`
                    : "Odznaka na Twoim koncie"
                  : `Postęp: ${formatKg(selCurrent)} / ${formatKg(selTarget)}`}
              </span>
              <span className={selected.earned ? "text-accent-text" : ""}>{selWidth}%</span>
            </p>
          </div>
        ) : null}
      </Modal>
    </div>
  );
}
