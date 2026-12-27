/**
 * Kalkulator Sinclaira (tylko web) — te same stałe i formuła co backend
 * (`backend/src/rules/core.rs`), cykl 1 stycznia 2025 – 31 grudnia 2028
 * (Alberta Weightlifting Association, Rev 1.0, marzec 2025; tabele PZPC).
 *
 * współczynnik = 10^(A * log10(masa ciała / B)^2), a dla masy >= B wynosi 1.
 * punkty = dwubój * współczynnik, zaokrąglone do 3 miejsc (jak backend).
 */

export type SinclairSex = "male" | "female";

export const SINCLAIR_COEFFICIENTS: Record<SinclairSex, { a: number; b: number }> = {
  male: { a: 0.700767819, b: 201.159 },
  female: { a: 0.674107991, b: 163.918 },
};

function round3(value: number): number {
  return Math.round(value * 1000) / 1000;
}

/** Jak `sinclair_coefficient` w backendzie: masa <= 0 albo >= B daje 1. */
export function sinclairCoefficient(bodyWeightKg: number, sex: SinclairSex): number {
  const { a, b } = SINCLAIR_COEFFICIENTS[sex];
  if (bodyWeightKg <= 0 || bodyWeightKg >= b) return 1;
  const x = Math.log10(bodyWeightKg / b);
  return 10 ** (a * x * x);
}

/** Jak `sinclair_total` w backendzie. */
export function sinclairTotal(totalKg: number, bodyWeightKg: number, sex: SinclairSex): number {
  return round3(totalKg * sinclairCoefficient(bodyWeightKg, sex));
}

export type SinclairInput = {
  sex: SinclairSex;
  bodyWeightKg: number;
  totalKg: number;
};

function isValid({ bodyWeightKg, totalKg }: SinclairInput): boolean {
  return (
    Number.isFinite(bodyWeightKg) &&
    Number.isFinite(totalKg) &&
    bodyWeightKg > 0 &&
    totalKg > 0
  );
}

/** Punkty dla poprawnych danych; `null`, gdy masa/dwubój są puste lub <= 0. */
export function sinclairPoints(input: SinclairInput): number | null {
  return isValid(input) ? sinclairTotal(input.totalKg, input.bodyWeightKg, input.sex) : null;
}

export type SinclairScenario = {
  /** Zmiana dwuboju albo masy ciała w kg (ze znakiem). */
  deltaKg: number;
  points: number;
  /** Różnica punktów względem wyniku bazowego (ze znakiem). */
  pointsDelta: number;
};

export type SinclairScenarios = {
  basePoints: number;
  /** Co jeśli dwubój rośnie o +1/+5/+10 kg przy tej samej masie. */
  total: SinclairScenario[];
  /** Co jeśli masa ciała zmienia się o -2/-1/+1/+2 kg przy tym samym dwuboju. */
  bodyWeight: SinclairScenario[];
};

/** Scenariusze „co jeśli”; `null` dla niepoprawnych danych wejściowych. */
export function sinclairScenarios(input: SinclairInput): SinclairScenarios | null {
  const basePoints = sinclairPoints(input);
  if (basePoints == null) return null;
  const scenario = (deltaKg: number, points: number): SinclairScenario => ({
    deltaKg,
    points,
    pointsDelta: round3(points - basePoints),
  });
  return {
    basePoints,
    total: [1, 5, 10].map((deltaKg) =>
      scenario(deltaKg, sinclairTotal(input.totalKg + deltaKg, input.bodyWeightKg, input.sex)),
    ),
    bodyWeight: [-2, -1, 1, 2]
      .filter((deltaKg) => input.bodyWeightKg + deltaKg > 0)
      .map((deltaKg) =>
        scenario(deltaKg, sinclairTotal(input.totalKg, input.bodyWeightKg + deltaKg, input.sex)),
      ),
  };
}
