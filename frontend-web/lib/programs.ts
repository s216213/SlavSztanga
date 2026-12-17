// Etap B: program miesięczny/wielomiesięczny — czysta logika kreatora
// (domyślne bloki, progresja tygodni, oś tygodni), testowana w programs.test.ts.

export const BLOCK_KINDS = ["accumulation", "intensification", "deload", "competition"] as const;
export type BlockKind = (typeof BLOCK_KINDS)[number];

export const BLOCK_LABELS: Record<BlockKind, string> = {
  accumulation: "Akumulacja",
  intensification: "Intensyfikacja",
  deload: "Deload",
  competition: "Start / zawody",
};

export const BLOCK_COLORS: Record<BlockKind, string> = {
  accumulation: "#38bdf8",
  intensification: "#f87171",
  deload: "#fbbf24",
  competition: "#a3e635",
};

export type ProgramBlockDraft = {
  kind: BlockKind;
  start_week: number;
  end_week: number;
  goal: string;
};

export type ProgramWeekDraft = {
  week_no: number;
  goal: string;
  percent_delta: number;
  kg_delta: number;
  sets_delta: number;
  reps_delta: number;
  deload_factor: number | null;
  is_test: boolean;
};

/** Domyślny układ bloków dla programu o danej liczbie tygodni. */
export function defaultBlocks(weeks: number): ProgramBlockDraft[] {
  const total = Math.min(52, Math.max(1, Math.trunc(weeks) || 1));
  if (total <= 2) {
    return [{ kind: "accumulation", start_week: 1, end_week: total, goal: "" }];
  }
  const deloadWeek = total - 1;
  const intensStart = Math.max(2, Math.floor(total / 2));
  return (
    [
      { kind: "accumulation", start_week: 1, end_week: intensStart - 1, goal: "Objętość i technika" },
      { kind: "intensification", start_week: intensStart, end_week: deloadWeek - 1, goal: "Ciężary startowe" },
      { kind: "deload", start_week: deloadWeek, end_week: deloadWeek, goal: "Regeneracja przed startem" },
      { kind: "competition", start_week: total, end_week: total, goal: "Sprawdzian / zawody" },
    ] as ProgramBlockDraft[]
  ).filter((block) => block.end_week >= block.start_week);
}

export function blockForWeek(blocks: ProgramBlockDraft[], weekNo: number): ProgramBlockDraft | null {
  return blocks.find((block) => weekNo >= block.start_week && weekNo <= block.end_week) ?? null;
}

/**
 * Domyślna progresja tygodni: +step pkt proc. co tydzień w akumulacji
 * i intensyfikacji, deload ×0,7 i −1 seria, ostatni tydzień sprawdzian.
 */
export function defaultWeeks(
  weeks: number,
  blocks: ProgramBlockDraft[],
  percentStep = 2.5,
): ProgramWeekDraft[] {
  const total = Math.min(52, Math.max(1, Math.trunc(weeks) || 1));
  return Array.from({ length: total }, (_, index) => {
    const weekNo = index + 1;
    const kind = blockForWeek(blocks, weekNo)?.kind ?? "accumulation";
    if (kind === "deload") {
      return {
        week_no: weekNo,
        goal: "Deload",
        percent_delta: 0,
        kg_delta: 0,
        sets_delta: -1,
        reps_delta: 0,
        deload_factor: 0.7,
        is_test: false,
      };
    }
    if (kind === "competition") {
      return {
        week_no: weekNo,
        goal: "Sprawdzian",
        percent_delta: 5,
        kg_delta: 0,
        sets_delta: 0,
        reps_delta: 0,
        deload_factor: null,
        is_test: true,
      };
    }
    return {
      week_no: weekNo,
      goal: "",
      percent_delta: Math.round((weekNo - 1) * percentStep * 10) / 10,
      kg_delta: 0,
      sets_delta: 0,
      reps_delta: 0,
      deload_factor: null,
      is_test: false,
    };
  });
}

/** Etykieta progresji tygodnia, np. „+5 pkt proc. · −1 seria" / „deload ×0,7". */
export function progressionLabel(week: ProgramWeekDraft): string {
  const parts: string[] = [];
  if (week.deload_factor != null) {
    parts.push(`deload ×${String(week.deload_factor).replace(".", ",")}`);
  }
  if (week.percent_delta !== 0) {
    parts.push(`${week.percent_delta > 0 ? "+" : ""}${String(week.percent_delta).replace(".", ",")} pkt proc.`);
  }
  if (week.kg_delta !== 0) {
    parts.push(`${week.kg_delta > 0 ? "+" : ""}${String(week.kg_delta).replace(".", ",")} kg`);
  }
  if (week.sets_delta !== 0) {
    parts.push(`${week.sets_delta > 0 ? "+" : ""}${week.sets_delta} seria`);
  }
  if (week.reps_delta !== 0) {
    parts.push(`${week.reps_delta > 0 ? "+" : ""}${week.reps_delta} powt.`);
  }
  if (week.is_test) parts.push("sprawdzian");
  return parts.length ? parts.join(" · ") : "bez progresji";
}

/** Numer tygodnia programu dla daty ISO (1 = tydzień startu). */
export function currentWeekNo(startMondayIso: string, todayIso: string): number | null {
  const start = new Date(`${startMondayIso}T00:00:00Z`).getTime();
  const today = new Date(`${todayIso}T00:00:00Z`).getTime();
  if (Number.isNaN(start) || Number.isNaN(today) || today < start) return null;
  return Math.floor((today - start) / (7 * 24 * 3600 * 1000)) + 1;
}
