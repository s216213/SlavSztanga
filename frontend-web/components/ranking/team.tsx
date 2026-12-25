"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AnimatedNumber, Medal } from "@/components/premium";
import { Banner, Button } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { formatKg } from "@/lib/format";
import { t } from "@/lib/i18n/pl";

export type PeriodRow = {
  athlete_id: string;
  slug?: string | null;
  display_name: string;
  total_before: number | null;
  total: number | null;
  progress_kg: number | null;
  sinclair: number | null;
  attendance_rate: number;
  attendance_total: number;
  present: number;
};

export const periodTabs = [
  { key: "sinclair", label: "Sinclair miesiąca" },
  { key: "progress", label: "Największy progres" },
  { key: "attendance", label: "Frekwencja" },
] as const;

export type PeriodTab = (typeof periodTabs)[number]["key"];

/** Czy zawodnik ma w tym okresie wynik, za który należy się miejsce/medal. */
export function hasPeriodResult(row: PeriodRow, tab: PeriodTab) {
  if (tab === "progress") return row.progress_kg != null && row.progress_kg > 0;
  if (tab === "attendance") return row.attendance_total > 0;
  return row.sinclair != null;
}

export const periodEmptyText: Record<PeriodTab, string> = {
  sinclair:
    "Nikt nie ma jeszcze w tym miesiącu rekordu dwuboju, więc nie ma punktów Sinclaira ani miejsc. Ranking wypełni się po zapisaniu rekordów rwania i podrzutu.",
  progress:
    "Nikt nie poprawił jeszcze w tym miesiącu dwuboju, więc nie ma miejsc ani medali. Progres liczy się od dwuboju z końca poprzedniego miesiąca.",
  attendance:
    "W tym miesiącu nie ma jeszcze oznaczonej obecności, więc nie ma miejsc ani medali. Frekwencja pojawi się po odhaczeniu treningów.",
};

type TeamSinclair = {
  total_sinclair: number;
  classified_count: number;
  athletes_count: number;
  rows: {
    athlete_id: string;
    slug?: string | null;
    display_name: string;
    sinclair: number | null;
    total: number | null;
    body_weight_kg: number | null;
  }[];
};

/**
 * Suma punktów Sinclaira całej ekipy trenera (GET /coach/team-sinclair).
 * Pokazywana na dashboardzie trenera i na stronie rankingu (tylko trener/admin,
 * bo endpoint jest trenerski). Wkłady sortujemy malejąco niezależnie od kolejności API.
 */
export function TeamSinclairCard() {
  const [data, setData] = useState<TeamSinclair | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let live = true;
    api<TeamSinclair>("/coach/team-sinclair")
      .then((next) => {
        if (!live) return;
        setData(next);
        setError(null);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [reload]);

  const rows = data ? [...data.rows].sort((a, b) => (b.sinclair ?? -1) - (a.sinclair ?? -1)) : [];

  return (
    <section className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
      <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
      <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
      <div className="relative flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase"><span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />Suma Sinclair ekipy</p>
          {data ? (
            <p className="mt-1 text-5xl font-black tracking-tight text-accent-text">
              <AnimatedNumber value={data.total_sinclair} decimals={1} />
              <span className="ml-2 text-lg font-bold text-mute">pkt</span>
            </p>
          ) : error ? null : (
            <p className="mt-1 text-5xl font-black tracking-tight text-faint">…</p>
          )}
          {data ? (
            <p className="mt-1 text-sm text-mute">
              {data.classified_count} z {data.athletes_count} zawodników sklasyfikowanych
            </p>
          ) : null}
        </div>
        {data && data.athletes_count > 0 ? (
          <div className="text-right">
            <p className="text-2xl font-black">
              {Math.round((data.classified_count / data.athletes_count) * 100)}%
            </p>
            <p className="text-xs text-mute">ekipy z dwubojem</p>
          </div>
        ) : null}
      </div>
      {error ? (
        <div className="relative mt-3 flex flex-wrap items-center gap-3">
          <Banner kind="error">Nie udało się wczytać sumy Sinclair ekipy: {error}</Banner>
          <Button tone="line" onClick={() => setReload((value) => value + 1)}>
            Spróbuj ponownie
          </Button>
        </div>
      ) : null}
      {data && rows.length === 0 ? (
        <p className="relative mt-3 text-sm text-mute">
          Nikt z ekipy nie ma jeszcze sklasyfikowanego dwuboju — suma wypełni się po zapisaniu
          rekordów rwania i podrzutu.
        </p>
      ) : null}
      {rows.length ? (
        <ul className="relative mt-4 grid gap-2">
          {rows.map((row, index) => {
            const share =
              data && data.total_sinclair > 0 && row.sinclair != null
                ? Math.min(100, (row.sinclair / data.total_sinclair) * 100)
                : 0;
            return (
              <li key={row.athlete_id} className="relative rounded-2xl border border-line bg-ink/40 px-3.5 py-3">
                <div className="flex flex-wrap items-center gap-2 text-sm">
                  {index < 3 ? (
                    <Medal place={index + 1} />
                  ) : (
                    <span className="w-7 text-center font-semibold">{index + 1}.</span>
                  )}
                  <Link href={athleteHref(row.slug, row.athlete_id)} className="min-w-0 flex-1 truncate font-semibold underline-offset-2 hover:underline">{row.display_name}</Link>
                  <span className="text-mute">
                    dwubój {formatKg(row.total)} kg
                    {row.body_weight_kg != null ? ` · masa ${formatKg(row.body_weight_kg)} kg` : ""}
                  </span>
                  <span className="font-black text-accent-text">{formatKg(row.sinclair)} pkt</span>
                </div>
                <div
                  className="mt-2 h-1.5 overflow-hidden rounded-full bg-line/60"
                  role="img"
                  aria-label={`Wkład ${row.display_name}: ${share.toFixed(0)}% sumy ekipy`}
                >
                  <div
                    className="h-full rounded-full bg-accent transition-[width] duration-700"
                    style={{ width: `${share}%` }}
                  />
                </div>
              </li>
            );
          })}
        </ul>
      ) : null}
    </section>
  );
}
