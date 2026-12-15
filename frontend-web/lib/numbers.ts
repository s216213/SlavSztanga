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

export const categoriesBySex: Record<"male" | "female", string[]> = {
  female: ["45", "49", "55", "59", "64", "71", "76", "81", "87", "+87"],
  male: ["55", "61", "67", "73", "81", "89", "96", "102", "109", "+109"],
};

export function categoriesFor(sex: string) {
  return sex === "female" ? categoriesBySex.female : categoriesBySex.male;
}

export const weightCategories = [...categoriesBySex.female, ...categoriesBySex.male];
