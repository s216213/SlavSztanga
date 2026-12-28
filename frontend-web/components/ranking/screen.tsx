"use client";
import { CollapsibleBlock } from "@/components/collapsible";
import { tabListKeyDown } from "@/components/tabs";

import Link from "next/link";
import { useEffect, useState } from "react";
import { AnimatedNumber, Medal } from "@/components/premium";
import { Banner, Card, Empty, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { athleteGroupNames, athleteGroupsLabel } from "@/lib/groups";
import { formatKg } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import { showRankingPodium } from "@/lib/ranking";
import { useSession } from "@/lib/session";
import type { RankRow } from "@/lib/types";
import { SinclairCalculator } from "./calculator";
import { periodTabs, hasPeriodResult, periodEmptyText, TeamSinclairCard } from "./team";
import type { PeriodRow, PeriodTab } from "./team";

/** Nazwisko w rankingu: link do karty tylko dla sztabu (zawodnik: tekst). */
function NameLink({
  staff,
  slug,
  athleteId,
  className,
  children,
}: {
  staff: boolean;
  slug?: string | null;
  athleteId: string;
  className?: string;
  children: React.ReactNode;
}) {
  if (!staff) return <span className={className}>{children}</span>;
  return (
    <Link href={athleteHref(slug, athleteId)} className={className}>
      {children}
    </Link>
  );
}

export function RankingScreen() {
  const session = useSession();
  const [rows, setRows] = useState<RankRow[] | null>(null);
  const [periodRows, setPeriodRows] = useState<PeriodRow[]>([]);
  const [tab, setTab] = useState<PeriodTab>("sinclair");
  const [groupFilter, setGroupFilter] = useState("");
  const [compare, setCompare] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ rows: RankRow[] }>("/ranking")
      .then((data) => setRows(data.rows.filter((row) => session.user?.role === "superadmin" || !row.hidden)))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    api<{ rows: PeriodRow[] }>("/ranking/period?period=month")
      .then((data) => setPeriodRows(data.rows.filter((row) => session.user?.role === "superadmin" || !row.hidden)))
      .catch(() => setPeriodRows([]));
  }, [session.user?.role]);
  if (error && !rows) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;

  const coach = session.mode === "coach" || session.mode === "admin";
  const myId = session.athlete?.user_id ?? session.user?.id;
  const myRow = rows.find((row) => row.athlete_id === myId);
  const groups = [...new Set(rows.flatMap((row) => athleteGroupNames(row)))];
  const visibleRows = groupFilter ? rows.filter((row) => athleteGroupNames(row).includes(groupFilter)) : rows;
  const podium = visibleRows.filter((row) => row.sinclair != null).slice(0, 3);
  const classified = visibleRows.filter((row) => row.sinclair != null).length;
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
      <span className="grid h-7 w-7 shrink-0 place-items-center text-faint" aria-label="bez miejsca">
        —
      </span>
    ) : row.rank <= 3 ? (
      <Medal place={row.rank} />
    ) : (
      <span className="grid h-7 w-7 shrink-0 place-items-center font-bold text-mute tabular-nums">{row.rank}</span>
    );
  const liftValue = (value: number | null) => (value == null ? "brak rekordu" : `${formatKg(value)} kg`);
  // Podium w kolejności wizualnej 2 – 1 – 3 (brakujące miejsca pomijamy).
  const podiumOrder = [podium[1], podium[0], podium[2]].filter((row): row is RankRow => Boolean(row));
  // Bez dublowania: gdy podium jest widoczne, lista zaczyna się od 4. miejsca.
  const listRows = showRankingPodium(classified)
    ? visibleRows.filter((row) => !podium.some((top) => top.athlete_id === row.athlete_id))
    : visibleRows;
  const podiumHeight = (rank: number) => (rank === 1 ? "h-24 sm:h-32" : rank === 2 ? "h-16 sm:h-24" : "h-12 sm:h-[4.5rem]");

  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-card p-5 shadow-[var(--shadow-raised)] sm:p-7">
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Sinclair
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">{t.ranking}</h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              Według punktów Sinclaira — dwubój przeliczony na masę ciała. Zaznacz do 3
              zawodników, aby ich porównać.
            </p>
            <SinclairCalculator
              initial={{
                sex: session.athlete?.sex ?? session.user?.sex,
                bodyWeightKg: myRow?.body_weight_kg,
                snatchKg: myRow?.snatch,
                cleanAndJerkKg: myRow?.clean_and_jerk,
                totalKg: myRow?.total,
              }}
            />
          </div>
          <dl className="flex items-stretch gap-2.5" aria-label="Statystyki rankingu">
            {(
              [
                ["Sklasyfikowani", classified, true],
                ["Wszyscy", visibleRows.length, false],
              ] as const
            ).map(([label, value, hero]) => (
              <div
                key={label}
                className={`min-w-[76px] rounded-2xl border px-3.5 py-3 text-center ${
                  hero
                    ? "border-accent/40 bg-accent/10 shadow-[var(--shadow-accent)]"
                    : "border-line bg-ink"
                }`}
              >
                <dd className={`text-2xl leading-none font-black tracking-tight tabular-nums ${hero && value > 0 ? "text-accent-text" : ""}`}>
                  {value}
                </dd>
                <dt className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">{label}</dt>
              </div>
            ))}
          </dl>
        </div>
        {groups.length > 1 ? (
          <div className="relative mt-5 flex flex-wrap gap-2" role="group" aria-label="Filtr grupy">
            {["", ...groups].map((group) => {
              const active = groupFilter === group;
              return (
                <button
                  key={group || "all"}
                  type="button"
                  aria-pressed={active}
                  onClick={() => setGroupFilter(group)}
                  className={`inline-flex min-h-12 items-center rounded-full border px-4 text-sm font-bold transition-all duration-200 ${
                    active
                      ? "border-accent/60 bg-accent/15 text-accent-text shadow-[var(--shadow-accent)]"
                      : "border-line text-mute hover:border-[var(--line-strong)] hover:text-paper"
                  }`}
                >
                  {group || "Wszystkie grupy"}
                </button>
              );
            })}
          </div>
        ) : null}
      </header>

      {rows.length === 0 ? (
        <Empty
          title="Ranking jest jeszcze pusty"
          text="Pojawią się tu zawodnicy z rekordami rwania i podrzutu — z nich liczymy dwubój i punkty Sinclaira."
          href={coach ? "/plans" : "/today"}
          action={coach ? "Przypisz plan treningowy" : "Zobacz dzisiejszy trening"}
        />
      ) : visibleRows.length === 0 ? (
        <Empty
          title="Brak zawodników w tej grupie"
          text="Żaden zawodnik wybranej grupy nie ma jeszcze wyniku w rankingu."
          action="Pokaż wszystkie grupy"
          onAction={() => setGroupFilter("")}
        />
      ) : (
        <CollapsibleBlock id="ranking-classification" title="Klasyfikacja" subtitle="Dwubój i punkty Sinclair" count={visibleRows.length} className="flex flex-col gap-5">
          {showRankingPodium(classified) ? (
            <section aria-label="Podium" className="relative overflow-hidden rounded-[28px] border border-line bg-card px-4 pt-6 shadow-[var(--shadow-raised)] sm:px-8">
              <div className="relative mx-auto grid max-w-2xl grid-cols-3 items-end gap-2 sm:gap-4">
                {podiumOrder.map((row) => (
                  <div key={row.athlete_id} className="flex min-w-0 flex-col items-center text-center">
                    <Medal place={row.rank} />
                    <NameLink
                      staff={coach} slug={row.slug} athleteId={row.athlete_id}
                      className={`mt-2.5 flex min-h-12 w-full items-center justify-center px-1 leading-snug font-extrabold tracking-[-0.01em] break-words underline-offset-2 hover:underline ${
                        row.rank === 1 ? "text-base sm:text-xl" : "text-sm sm:text-base"
                      } ${row.athlete_id === myId ? "text-accent-text" : ""}`}
                    >
                      {row.display_name}
                    </NameLink>
                    <p className={`font-black tabular-nums ${row.rank === 1 ? "text-2xl text-accent-text sm:text-4xl" : "text-lg sm:text-2xl"}`}>
                      <AnimatedNumber value={row.sinclair} />
                      <span className="ml-1 text-xs font-bold text-mute">pkt</span>
                    </p>
                    <p className="mt-0.5 text-xs text-mute tabular-nums sm:text-sm">
                      dwubój {row.total == null ? "—" : `${formatKg(row.total)} kg`}
                    </p>
                    <div
                      aria-hidden
                      className={`mt-3 w-full rounded-t-2xl border border-b-0 ${podiumHeight(row.rank)} ${
                        row.rank === 1
                          ? "border-accent/50 bg-[color-mix(in_srgb,var(--accent)_8%,var(--card))] shadow-[var(--shadow-accent)]"
                          : "border-line bg-[linear-gradient(180deg,var(--raised),transparent)]"
                      } grid place-items-start justify-items-center pt-2`}
                    >
                      <span className={`text-xl font-black sm:text-2xl ${row.rank === 1 ? "text-accent-text" : "text-faint"}`}>
                        {row.rank}
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </section>
          ) : null}

          {/* Mobile: karty — nic nie ucieka poza ekran. */}
          <div className="grid gap-3 sm:hidden">
            {listRows.map((row) => (
              <Card
                key={row.athlete_id}
                className={`rounded-[24px] p-4 ${row.athlete_id === myId ? "border-accent/60 shadow-[var(--shadow-accent)]" : ""}`}
              >
                <div className="flex items-center gap-2">
                  {place(row)}
                  <NameLink staff={coach} slug={row.slug} athleteId={row.athlete_id} className="flex min-h-12 min-w-0 flex-1 items-center font-extrabold tracking-[-0.01em] underline-offset-2 hover:underline">
                    <span className="truncate">{row.display_name}</span>
                    {row.athlete_id === myId ? <span className="ml-2 shrink-0 rounded-full bg-accent px-2 py-0.5 text-[10px] font-black text-on-accent uppercase">Ty</span> : null}
                  </NameLink>
                  <label className="flex min-h-12 items-center gap-2 text-xs font-semibold text-mute">
                    <input
                      type="checkbox"
                      aria-label={`Porównaj: ${row.display_name}`}
                      checked={compare.includes(row.athlete_id)}
                      onChange={() => toggleCompare(row.athlete_id)}
                      className="h-5 w-5 accent-[var(--accent)]"
                    />
                    Porównaj
                  </label>
                </div>
                {athleteGroupsLabel(row) ? <p className="mt-0.5 truncate pl-9 text-xs text-faint">{athleteGroupsLabel(row)}</p> : null}
                <dl className="mt-3 grid grid-cols-2 gap-2 text-sm">
                  {(
                    [
                      [lifts.snatch, liftValue(row.snatch), false],
                      [lifts.clean_and_jerk, liftValue(row.clean_and_jerk), false],
                      [t.total, row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`, true],
                      [t.sinclair, row.sinclair == null ? "—" : `${formatKg(row.sinclair)} pkt`, false],
                    ] as const
                  ).map(([label, value, hero]) => (
                    <div key={label} className={`rounded-xl border px-3 py-2 ${hero ? "border-accent/40 bg-accent/10" : "border-line bg-ink"}`}>
                      <dt className="text-[10px] font-bold tracking-[0.14em] text-mute uppercase">{label}</dt>
                      <dd className={`mt-0.5 font-extrabold tabular-nums ${hero ? "text-accent-text" : ""}`}>{value}</dd>
                    </div>
                  ))}
                </dl>
              </Card>
            ))}
          </div>

          {/* Większe ekrany: tabela Sinclair. */}
          <div className="hidden overflow-hidden rounded-[24px] border border-line bg-card shadow-[var(--shadow-raised)] sm:block">
            <div className="grid grid-cols-[2.75rem_2.5rem_1.6fr_1fr_1fr_1fr_1fr] items-center gap-2 border-b border-line bg-ink px-4 py-3 text-[11px] font-black tracking-[0.14em] text-mute uppercase">
              <span aria-label="Porównaj" />
              <span>Miejsce</span>
              <span>Zawodnik</span>
              <span>{lifts.snatch}</span>
              <span>{lifts.clean_and_jerk}</span>
              <span>{t.total}</span>
              <span>{t.sinclair}</span>
            </div>
            <div className="divide-y divide-line">
              {listRows.map((row) => (
                <div
                  key={row.athlete_id}
                  className={`grid grid-cols-[2.75rem_2.5rem_1.6fr_1fr_1fr_1fr_1fr] items-center gap-2 px-4 py-2.5 text-sm transition-colors ${
                    row.athlete_id === myId
                      ? "bg-[color-mix(in_srgb,var(--accent)_8%,var(--card))]"
                      : row.rank <= 3 && row.sinclair != null
                        ? "bg-raised"
                        : "hover:bg-raised"
                  }`}
                >
                  <label className="grid min-h-12 min-w-12 cursor-pointer place-items-center" aria-label={`Porównaj: ${row.display_name}`}>
                    <input
                      type="checkbox"
                      checked={compare.includes(row.athlete_id)}
                      onChange={() => toggleCompare(row.athlete_id)}
                      className="h-5 w-5 accent-[var(--accent)]"
                    />
                  </label>
                  {place(row)}
                  <span className="min-w-0">
                    <NameLink staff={coach} slug={row.slug} athleteId={row.athlete_id} className="flex min-h-12 items-center gap-2 font-extrabold tracking-[-0.01em] underline-offset-2 hover:underline">
                      <span className="truncate">{row.display_name}</span>
                      {row.athlete_id === myId ? <span className="shrink-0 rounded-full bg-accent px-2 py-0.5 text-[10px] font-black text-on-accent uppercase">Ty</span> : null}
                    </NameLink>
                    {athleteGroupsLabel(row) ? <span className="-mt-2 block truncate text-xs text-faint">{athleteGroupsLabel(row)}</span> : null}
                  </span>
                  <span className="tabular-nums text-mute">{liftValue(row.snatch)}</span>
                  <span className="tabular-nums text-mute">{liftValue(row.clean_and_jerk)}</span>
                  <span className="font-extrabold text-accent-text tabular-nums">
                    {row.total == null ? "brak dwuboju" : `${formatKg(row.total)} kg`}
                  </span>
                  <span className="font-black tabular-nums">{row.sinclair == null ? "—" : `${formatKg(row.sinclair)} pkt`}</span>
                </div>
              ))}
            </div>
          </div>
        </CollapsibleBlock>
      )}

      {coach ? <TeamSinclairCard hideContributions /> : null}

      {compared.length >= 2 ? (
        <Card className="rounded-[24px] p-4 sm:p-6">
          <p className="mb-1 text-lg font-extrabold tracking-[-0.01em]">Porównanie zawodników</p>
          <p className="mb-3 text-xs text-faint sm:hidden">Przesuń tabelę w bok, aby zobaczyć wszystkich →</p>
          <div className="scrollbar-none overflow-x-auto">
            <table className="w-full min-w-[32rem] text-sm">
              <thead>
                <tr className="border-b border-line text-left text-faint">
                  <th className="py-2 pr-3 font-semibold">Miara</th>
                  {compared.map((row) => (
                    <th key={row.athlete_id} className="py-2 pr-3 font-semibold text-paper">
                      <NameLink staff={coach} slug={row.slug} athleteId={row.athlete_id} className="underline-offset-2 hover:underline">
                        {row.display_name}
                      </NameLink>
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
                    [t.sinclair, (row: RankRow) => row.sinclair, " pkt"],
                    ["Masa ciała", (row: RankRow) => row.body_weight_kg, " kg"],
                  ] as [string, (row: RankRow) => number | null, string][]
                ).map(([label, pick, suffix]) => {
                  const best = Math.max(...compared.map((row) => pick(row) ?? -1));
                  return (
                    <tr key={label} className="border-b border-line/70 last:border-b-0">
                      <td className="py-2.5 pr-3 text-mute">{label}</td>
                      {compared.map((row) => {
                        const value = pick(row);
                        return (
                          <td
                            key={row.athlete_id}
                            className={`py-2.5 pr-3 tabular-nums ${value != null && value === best ? "font-black text-accent-text" : ""}`}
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

      <CollapsibleBlock id="ranking-period" title="Rankingi okresowe" subtitle="Ten miesiąc" defaultOpen={false}>
        <div className="scrollbar-none mb-4 flex gap-2 overflow-x-auto pb-1" role="tablist" onKeyDown={tabListKeyDown} aria-label="Rankingi okresowe">
          {periodTabs.map((item) => (
            <button
              key={item.key}
              type="button"
              role="tab"
              aria-selected={tab === item.key} tabIndex={tab === item.key ? 0 : -1}
              onClick={() => setTab(item.key)}
              className={`inline-flex min-h-12 shrink-0 items-center rounded-full border px-4 text-sm font-bold transition-all duration-200 ${
                tab === item.key
                  ? "border-accent/60 bg-accent text-on-accent shadow-[var(--shadow-accent)]"
                  : "border-line text-mute hover:border-[var(--line-strong)] hover:text-paper"
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
        <div role="tabpanel" aria-label="Wybrany ranking okresowy">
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
              <Card
                key={row.athlete_id}
                className={`rounded-[24px] p-4 sm:p-5 ${index === 0 ? "border-accent/50 shadow-[var(--shadow-accent)]" : ""}`}
              >
                <div className="flex items-center gap-3">
                  {index < 3 ? (
                    <Medal place={index + 1} />
                  ) : (
                    <span className="grid h-7 w-7 shrink-0 place-items-center font-bold text-mute tabular-nums">{index + 1}</span>
                  )}
                  <NameLink staff={coach} slug={row.slug} athleteId={row.athlete_id} className="flex min-h-12 min-w-0 flex-1 items-center font-extrabold tracking-[-0.01em] underline-offset-2 hover:underline">
                    <span className="truncate">{row.display_name}</span>
                  </NameLink>
                </div>
                <p className={`mt-2 text-3xl font-black tracking-tight tabular-nums ${index === 0 ? "text-accent-text" : ""}`}>
                  {tab === "sinclair" ? (
                    <>
                      <AnimatedNumber value={row.sinclair} />
                      <span className="ml-1 text-sm font-bold text-mute">pkt</span>
                    </>
                  ) : tab === "progress" ? (
                    `+${formatKg(row.progress_kg)} kg`
                  ) : (
                    `${row.attendance_rate.toFixed(0)}%`
                  )}
                </p>
                <p className="mt-1 text-sm text-mute">
                  {tab === "attendance"
                    ? `obecny ${row.present}/${row.attendance_total}`
                    : `dwubój ${formatKg(row.total)} kg${row.progress_kg != null ? ` · progres +${formatKg(row.progress_kg)} kg` : ""}`}
                </p>
              </Card>
            ))}
          </div>
        )}
        {rankedPeriod.length > 0 && unrankedPeriod.length > 0 ? (
          <p className="mt-3 px-1 text-sm text-mute">
            Bez wyniku w tym okresie (bez miejsca): {unrankedPeriod.map((row) => row.display_name).join(", ")}
          </p>
        ) : null}
        </div>
      </CollapsibleBlock>
    </div>
  );
}
