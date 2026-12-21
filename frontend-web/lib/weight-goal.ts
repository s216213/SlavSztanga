/** Cel masy ciała: ile zostało i liniowa prognoza daty osiągnięcia.
 * Regresja liniowa na wpisach z wybranego zakresu; prognoza tylko gdy
 * trend idzie w stronę celu (min. 2 wpisy z różnych dni). */

export type WeightEntry = { recorded_on: string; weight_kg: number };
export type WeightRange = "all" | "year" | "6m" | "3m" | "1m";

export const weightRanges: { key: WeightRange; label: string }[] = [
  { key: "all", label: "Od początku" },
  { key: "year", label: "1 rok" },
  { key: "6m", label: "6 miesięcy" },
  { key: "3m", label: "3 miesiące" },
  { key: "1m", label: "1 miesiąc" },
];

function dayMs(iso: string): number {
  return new Date(`${iso}T12:00:00Z`).getTime();
}

export function filterWeightRange(
  entries: WeightEntry[],
  range: WeightRange,
  todayIso: string,
): WeightEntry[] {
  const sorted = [...entries].sort((a, b) => a.recorded_on.localeCompare(b.recorded_on));
  if (range === "all") return sorted;
  const today = new Date(`${todayIso}T12:00:00Z`);
  const from = new Date(today);
  if (range === "year") from.setUTCFullYear(from.getUTCFullYear() - 1);
  if (range === "6m") from.setUTCMonth(from.getUTCMonth() - 6);
  if (range === "3m") from.setUTCMonth(from.getUTCMonth() - 3);
  if (range === "1m") from.setUTCMonth(from.getUTCMonth() - 1);
  return sorted.filter((entry) => dayMs(entry.recorded_on) >= from.getTime());
}

export type WeightForecast = {
  remainingKg: number;
  etaIso: string | null;
  kgPerWeek: number;
};

export function weightForecast(
  entries: WeightEntry[],
  targetKg: number,
  todayIso: string,
): WeightForecast | null {
  const sorted = [...entries].sort((a, b) => a.recorded_on.localeCompare(b.recorded_on));
  const latest = sorted[sorted.length - 1];
  if (!latest) return null;
  const remainingKg = targetKg - latest.weight_kg;
  if (sorted.length < 2) return { remainingKg, etaIso: null, kgPerWeek: 0 };
  const firstMs = dayMs(sorted[0].recorded_on);
  const xs = sorted.map((entry) => (dayMs(entry.recorded_on) - firstMs) / 86_400_000);
  const ys = sorted.map((entry) => entry.weight_kg);
  const meanX = xs.reduce((sum, value) => sum + value, 0) / xs.length;
  const meanY = ys.reduce((sum, value) => sum + value, 0) / ys.length;
  const denominator = xs.reduce((sum, value) => sum + (value - meanX) ** 2, 0);
  if (denominator <= 0) return { remainingKg, etaIso: null, kgPerWeek: 0 };
  const slope =
    xs.reduce((sum, value, index) => sum + (value - meanX) * (ys[index] - meanY), 0) /
    denominator;
  const intercept = meanY - slope * meanX;
  const kgPerWeek = slope * 7;
  if (Math.abs(remainingKg) < 0.05) return { remainingKg: 0, etaIso: todayIso, kgPerWeek };
  if (slope === 0 || remainingKg > 0 !== slope > 0) {
    return { remainingKg, etaIso: null, kgPerWeek };
  }
  const etaDays = (targetKg - intercept) / slope;
  const eta = new Date(firstMs + Math.max(0, etaDays) * 86_400_000);
  const etaIso = eta.toISOString().slice(0, 10);
  if (etaIso < todayIso) return { remainingKg, etaIso: null, kgPerWeek };
  return { remainingKg, etaIso, kgPerWeek };
}
