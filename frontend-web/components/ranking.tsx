"use client";

import { useEffect, useState } from "react";
import { AnimatedNumber, Medal } from "@/components/premium";
import { Banner, Button, Card, Empty, PageTitle, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { RankRow } from "@/lib/types";

type PeriodRow = {
  athlete_id: string;
  display_name: string;
  total_before: number | null;
  total: number | null;
  progress_kg: number | null;
  sinclair: number | null;
  attendance_rate: number;
  attendance_total: number;
  present: number;
};

const periodTabs = [
  { key: "sinclair", label: "Sinclair miesiąca" },
  { key: "progress", label: "Największy progres" },
  { key: "attendance", label: "Frekwencja" },
] as const;

type PeriodTab = (typeof periodTabs)[number]["key"];

/** Czy zawodnik ma w tym okresie wynik, za który należy się miejsce/medal. */
function hasPeriodResult(row: PeriodRow, tab: PeriodTab) {
  if (tab === "progress") return row.progress_kg != null && row.progress_kg > 0;
  if (tab === "attendance") return row.attendance_total > 0;
  return row.sinclair != null;
}

const periodEmptyText: Record<PeriodTab, string> = {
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
    <Card>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-xs font-semibold tracking-wide text-faint uppercase">Suma Sinclair ekipy</p>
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
        <div className="mt-3 flex flex-wrap items-center gap-3">
          <Banner kind="error">Nie udało się wczytać sumy Sinclair ekipy: {error}</Banner>
          <Button tone="line" onClick={() => setReload((value) => value + 1)}>
            Spróbuj ponownie
          </Button>
        </div>
      ) : null}
      {data && rows.length === 0 ? (
        <p className="mt-3 text-sm text-mute">
          Nikt z ekipy nie ma jeszcze sklasyfikowanego dwuboju — suma wypełni się po zapisaniu
          rekordów rwania i podrzutu.
        </p>
      ) : null}
      {rows.length ? (
        <ul className="mt-4 grid gap-2">
          {rows.map((row, index) => {
            const share =
              data && data.total_sinclair > 0 && row.sinclair != null
                ? Math.min(100, (row.sinclair / data.total_sinclair) * 100)
                : 0;
            return (
              <li key={row.athlete_id} className="rounded-xl border border-line px-3 py-2">
                <div className="flex flex-wrap items-center gap-2 text-sm">
                  {index < 3 ? (
                    <Medal place={index + 1} />
                  ) : (
                    <span className="w-7 text-center font-semibold">{index + 1}.</span>
                  )}
                  <span className="min-w-0 flex-1 truncate font-semibold">{row.display_name}</span>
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
    </Card>
  );
}

export function RankingScreen() {
  const session = useSession();
  const [rows, setRows] = useState<RankRow[] | null>(null);
  const [periodRows, setPeriodRows] = useState<PeriodRow[]>([]);
  const [tab, setTab] = useState<PeriodTab>("sinclair");
  const [compare, setCompare] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ rows: RankRow[] }>("/ranking")
      .then((data) => setRows(data.rows))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    api<{ rows: PeriodRow[] }>("/ranking/period?period=month")
      .then((data) => setPeriodRows(data.rows))
      .catch(() => setPeriodRows([]));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;

  const coach = session.mode === "coach" || session.mode === "admin";
  const sortedPeriod = [...periodRows].sort((a, b) => {
    if (tab === "progress") return (b.progress_kg ?? -999) - (a.progress_kg ?? -999);
    if (tab === "attendance") return b.attendance_rate - a.attendance_rate || b.present - a.present;
    return (b.sinclair ?? -1) - (a.sinclair ?? -1);
  });
  const rankedPeriod = sortedPeriod.filter((row) => hasPeriodResult(row, tab));
  const unrankedPeriod = sortedPeriod.filter((row) => !hasPeriodResult(row, tab));
  const compared = rows.filter((row) => compare.includes(row.athlete_id));
  function toggleCompare(id: string) {
    setCompare((current) =>
      current.includes(id) ? current.filter((item) => item !== id) : [...current.slice(-2), id],
    );
  }
  const place = (row: RankRow) =>
    row.sinclair == null ? (
      <span className="w-7 text-center text-faint" aria-label="bez miejsca">
        —
      </span>
    ) : row.rank <= 3 ? (
      <Medal place={row.rank} />
    ) : (
      <span className="w-7 text-center">{row.rank}.</span>
    );
  const liftValue = (value: number | null) => (value == null ? "brak rekordu" : `${formatKg(value)} kg`);

  return (
    <div className="flex flex-col gap-5">
      <div>
        <PageTitle title={t.ranking} hint="Według punktów Sinclaira · zaznacz do 3 zawodników, aby porównać" />
        {rows.length === 0 ? (
          <Empty
            title="Ranking jest jeszcze pusty"
            text="Pojawią się tu zawodnicy z rekordami rwania i podrzutu — z nich liczymy dwubój i punkty Sinclaira."
            href={coach ? "/plans" : "/today"}
            action={coach ? "Przypisz plan treningowy" : "Zobacz dzisiejszy trening"}
          />
        ) : (
          <>
            {/* Mobile: karty — nic nie ucieka poza ekran. */}
            <div className="grid gap-3 sm:hidden">
              {rows.map((row) => (
                <Card key={row.athlete_id} className="p-4">
                  <div className="flex items-center gap-2">
                    {place(row)}
                    <p className="min-w-0 flex-1 truncate font-semibold">{row.display_name}</p>
                    <label className="flex min-h-11 items-center gap-2 text-xs text-mute">
                      <input
                        type="checkbox"
                        aria-label={`Porównaj: ${row.display_name}`}
                        checked={compare.includes(row.athlete_id)}
                        onChange={() => toggleCompare(row.athlete_id)}
                        className="h-5 w-5 accent-[#d4f542]"
                      />
                      Porównaj
                    </label>
                  </div>
                  <dl className="mt-2 grid grid-cols-2 gap-x-3 gap-y-1 text-sm">
                    <div className="flex justify-between gap-2">
                      <dt className="text-mute">{lifts.snatch}</dt>
                      <dd>{liftValue(row.snatch)}</dd>
                    </div>
                    <div className="flex justify-between gap-2">
                      <dt className="text-mute">{lifts.clean_and_jerk}</dt>
                      <dd>{liftValue(row.clean_and_jerk)}</dd>
                    </div>
                    <div className="flex justify-between gap-2">
                      <dt className="text-mute">{t.total}</dt>
                      <dd className="font-bold text-accent-text">
                        {row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`}
                      </dd>
                    </div>
                    <div className="flex justify-between gap-2">
                      <dt className="text-mute">{t.sinclair}</dt>
                      <dd>{row.sinclair == null ? "—" : formatKg(row.sinclair)}</dd>
                    </div>
                  </dl>
                </Card>
              ))}
            </div>
            {/* Większe ekrany: tabela. */}
            <div className="hidden overflow-hidden rounded-2xl border border-line bg-card sm:block">
              <div className="grid grid-cols-[2rem_1.6fr_1fr_1fr_1fr_1fr] gap-2 border-b border-line px-4 py-2 text-xs font-semibold tracking-wide text-faint uppercase">
                <span aria-label="Porównaj" />
                <span>Zawodnik</span>
                <span>{lifts.snatch}</span>
                <span>{lifts.clean_and_jerk}</span>
                <span>{t.total}</span>
                <span>{t.sinclair}</span>
              </div>
              {rows.map((row) => (
                <div
                  key={row.athlete_id}
                  className="grid grid-cols-[2rem_1.6fr_1fr_1fr_1fr_1fr] items-center gap-2 border-b border-line px-4 py-3 text-sm last:border-b-0"
                >
                  <input
                    type="checkbox"
                    aria-label={`Porównaj: ${row.display_name}`}
                    checked={compare.includes(row.athlete_id)}
                    onChange={() => toggleCompare(row.athlete_id)}
                    className="h-5 w-5 accent-[#d4f542]"
                  />
                  <span className="flex min-w-0 items-center gap-2 font-semibold">
                    {place(row)}
                    <span className="truncate">{row.display_name}</span>
                  </span>
                  <span>{liftValue(row.snatch)}</span>
                  <span>{liftValue(row.clean_and_jerk)}</span>
                  <span className="font-bold text-accent-text">
                    {row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`}
                  </span>
                  <span>{row.sinclair == null ? "—" : formatKg(row.sinclair)}</span>
                </div>
              ))}
            </div>
          </>
        )}
      </div>
      {coach ? <TeamSinclairCard /> : null}
      {compared.length >= 2 ? (
        <Card>
          <p className="mb-1 font-bold">Porównanie zawodników</p>
          <p className="mb-3 text-xs text-faint sm:hidden">Przesuń tabelę w bok, aby zobaczyć wszystkich →</p>
          <div className="scrollbar-none overflow-x-auto">
            <table className="w-full min-w-[32rem] text-sm">
              <thead>
                <tr className="border-b border-line text-left text-faint">
                  <th className="py-2 pr-3 font-semibold">Miara</th>
                  {compared.map((row) => (
                    <th key={row.athlete_id} className="py-2 pr-3 font-semibold text-paper">
                      {row.display_name}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {(
                  [
                    [lifts.snatch, (row: RankRow) => row.snatch, " kg"],
                    [lifts.clean_and_jerk, (row: RankRow) => row.clean_and_jerk, " kg"],
                    [t.total, (row: RankRow) => row.total, " kg"],
                    [t.sinclair, (row: RankRow) => row.sinclair, ""],
                    ["Masa ciała", (row: RankRow) => row.body_weight_kg, " kg"],
                  ] as [string, (row: RankRow) => number | null, string][]
                ).map(([label, pick, suffix]) => {
                  const best = Math.max(...compared.map((row) => pick(row) ?? -1));
                  return (
                    <tr key={label} className="border-b border-line last:border-b-0">
                      <td className="py-2 pr-3 text-mute">{label}</td>
                      {compared.map((row) => {
                        const value = pick(row);
                        return (
                          <td
                            key={row.athlete_id}
                            className={`py-2 pr-3 ${value != null && value === best ? "font-black text-accent-text" : ""}`}
                          >
                            {value == null ? "—" : `${formatKg(value)}${suffix}`}
                          </td>
                        );
                      })}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Card>
      ) : null}
      <div>
        <div className="scrollbar-none mb-3 flex gap-2 overflow-x-auto pb-1" role="tablist" aria-label="Rankingi okresowe">
          {periodTabs.map((item) => (
            <button
              key={item.key}
              type="button"
              role="tab"
              aria-selected={tab === item.key}
              onClick={() => setTab(item.key)}
              className={`min-h-11 shrink-0 rounded-full px-4 text-sm font-semibold ${tab === item.key ? "bg-accent text-on-accent" : "border border-line"}`}
            >
              {item.label}
            </button>
          ))}
        </div>
        {rankedPeriod.length === 0 ? (
          <Empty
            title="Brak wyników w tym miesiącu"
            text={periodEmptyText[tab]}
            href={coach ? (tab === "attendance" ? "/attendance" : "/plans") : "/today"}
            action={
              coach
                ? tab === "attendance"
                  ? "Oznacz obecność"
                  : "Przypisz plan treningowy"
                : "Zobacz dzisiejszy trening"
            }
          />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {rankedPeriod.map((row, index) => (
              <Card key={row.athlete_id} className="p-4">
                <div className="flex items-center gap-3">
                  {index < 3 ? (
                    <Medal place={index + 1} />
                  ) : (
                    <span className="w-7 text-center font-semibold">{index + 1}.</span>
                  )}
                  <p className="min-w-0 truncate font-semibold">{row.display_name}</p>
                </div>
                <p className="mt-2 text-3xl font-black">
                  {tab === "sinclair" ? (
                    <AnimatedNumber value={row.sinclair} />
                  ) : tab === "progress" ? (
                    `+${formatKg(row.progress_kg)} kg`
                  ) : (
                    `${row.attendance_rate.toFixed(0)}%`
                  )}
                </p>
                <p className="text-sm text-mute">
                  {tab === "attendance"
                    ? `obecny ${row.present}/${row.attendance_total}`
                    : `dwubój ${formatKg(row.total)} kg${row.progress_kg != null ? ` · progres +${formatKg(row.progress_kg)} kg` : ""}`}
                </p>
              </Card>
            ))}
          </div>
        )}
        {rankedPeriod.length > 0 && unrankedPeriod.length > 0 ? (
          <p className="mt-3 text-sm text-mute">
            Bez wyniku w tym okresie (bez miejsca): {unrankedPeriod.map((row) => row.display_name).join(", ")}
          </p>
        ) : null}
      </div>
    </div>
  );
}
