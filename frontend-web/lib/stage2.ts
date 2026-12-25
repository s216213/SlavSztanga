/**
 * Etap 2 — czysta logika weba (te same reguły co backend `stage2.rs`):
 * kalkulator talerzy i podpowiedź prób startowych.
 */

export const PLATE_SIZES = [25, 20, 15, 10, 5, 2.5, 2, 1.5, 1, 0.5] as const;

export type PlateLoad = {
  targetKg: number;
  barKg: number;
  collarKg: number;
  platesPerSide: number[];
  loadedKg: number;
  remainderKg: number;
  exact: boolean;
};

const round2 = (value: number) => Math.round(value * 100) / 100;

export function platesPerSide(targetKg: number, barKg = 20, collarKg = 0): PlateLoad {
  const target = round2(Math.max(0, targetKg));
  const bar = barKg === 15 ? 15 : 20;
  const collar = round2(Math.min(5, Math.max(0, collarKg)));
  let perSide = Math.max(0, (target - bar) / 2 - collar);
  const plates: number[] = [];
  for (const size of PLATE_SIZES) {
    while (perSide + 1e-9 >= size) {
      plates.push(size);
      perSide = round2(perSide - size);
    }
  }
  const loaded = round2(bar + 2 * collar + 2 * plates.reduce((sum, plate) => sum + plate, 0));
  const remainder = round2(Math.max(0, target - loaded));
  return {
    targetKg: target,
    barKg: bar,
    collarKg: collar,
    platesPerSide: plates,
    loadedKg: loaded,
    remainderKg: remainder,
    exact: remainder < 0.01 && target >= bar,
  };
}

/** Kolory talerzy olimpijskich (IWF). */
export function plateColor(kg: number): string {
  if (kg >= 25) return "#e11d48";
  if (kg >= 20) return "#2563eb";
  if (kg >= 15) return "#eab308";
  if (kg >= 10) return "#16a34a";
  if (kg >= 5) return "#f8fafc";
  if (kg >= 2.5) return "#dc2626";
  if (kg >= 2) return "#3b82f6";
  if (kg >= 1.5) return "#facc15";
  if (kg >= 1) return "#22c55e";
  return "#e2e8f0";
}
