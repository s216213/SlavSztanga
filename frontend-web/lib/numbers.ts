export type FieldResult = { value: number } | { error: string };

export function parsePositiveInt(raw: string, label: string, min: number, max: number): FieldResult {
  const text = raw.trim();
  if (!/^\d+$/.test(text)) {
    return { error: `${label}: podaj liczbę całkowitą od ${min} do ${max}` };
  }
  const value = Number(text);
  if (value < min || value > max) {
    return { error: `${label}: podaj liczbę całkowitą od ${min} do ${max}` };
  }
  return { value };
}

export function parseKg(raw: string, label: string, min: number, max: number): FieldResult {
  const text = raw.trim().replace(",", ".");
  if (!/^\d+(\.\d+)?$/.test(text)) {
    return { error: `${label}: podaj liczbę od ${min} do ${max}` };
  }
  const value = Number(text);
  if (!Number.isFinite(value) || value < min || value > max) {
    return { error: `${label}: podaj liczbę od ${min} do ${max}` };
  }
  return { value };
}

export function parsePercent(raw: string, sameExercise: boolean): FieldResult {
  const parsed = parseKg(raw, "Procent", 30, sameExercise ? 110 : 200);
  if ("error" in parsed) {
    return sameExercise
      ? {
          error:
            "Procent tego samego ćwiczenia: 30–110. Powyżej 110% wybierz inne ćwiczenie źródłowe.",
        }
      : { error: "Procent innego ćwiczenia: 30–200" };
  }
  return parsed;
}

export function plCount(n: number, one: string, few: string, many: string) {
  const abs = Math.abs(Math.trunc(n));
  if (abs === 1) return `${n} ${one}`;
  const mod10 = abs % 10;
  const mod100 = abs % 100;
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return `${n} ${few}`;
  return `${n} ${many}`;
}

export const weightCategories = [
  "45",
  "48",
  "49",
  "53",
  "55",
  "58",
  "59",
  "60",
  "61",
  "63",
  "64",
  "65",
  "67",
  "69",
  "71",
  "73",
  "76",
  "77",
  "79",
  "81",
  "86",
  "87",
  "88",
  "89",
  "94",
  "96",
  "102",
  "109",
  "110",
  "+86",
  "+87",
  "+109",
  "+110",
];
