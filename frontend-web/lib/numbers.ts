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

/**
 * Kategorie wagowe PZPC 2026. Seniorzy, U23 i U20 mają te same kategorie;
 * U17 i U15 osobne. Grupa wiekowa liczona rocznikowo.
 */
export type AgeGroup = "senior" | "u17" | "u15";

export const ageGroupLabels: Record<AgeGroup, string> = {
  senior: "Senior / U23 / U20",
  u17: "U17",
  u15: "U15",
};

export const categoriesByAgeSex: Record<AgeGroup, Record<"male" | "female", string[]>> = {
  senior: {
    female: ["49", "53", "57", "61", "69", "77", "86", "+86"],
    male: ["60", "65", "70", "75", "85", "95", "110", "+110"],
  },
  u17: {
    female: ["45", "49", "53", "57", "61", "69", "77", "+77"],
    male: ["55", "60", "65", "70", "75", "85", "95", "+95"],
  },
  u15: {
    female: ["41", "45", "49", "53", "57", "61", "69", "+69"],
    male: ["51", "55", "60", "65", "70", "75", "85", "+85"],
  },
};

export function ageGroupFor(
  birthDate: string | null | undefined,
  year: number = new Date().getFullYear(),
): AgeGroup | null {
  const birthYear = Number((birthDate ?? "").slice(0, 4));
  if (!Number.isInteger(birthYear) || birthYear < 1900) return null;
  const age = year - birthYear;
  if (age <= 15) return "u15";
  if (age <= 17) return "u17";
  return "senior";
}

/**
 * Kategorie dla płci i daty urodzenia w danym roku (profil: rok bieżący,
 * zawody: rok startu). Bez daty urodzenia suma kategorii płci ze
 * wszystkich grup wiekowych.
 */
export function categoriesFor(
  sex: string,
  birthDate?: string | null,
  year: number = new Date().getFullYear(),
) {
  const key = sex === "female" ? "female" : "male";
  const group = ageGroupFor(birthDate, year);
  if (group) return categoriesByAgeSex[group][key];
  return [...new Set(Object.values(categoriesByAgeSex).flatMap((bySex) => bySex[key]))].sort(
    (a, b) => Number(a.replace("+", "")) - Number(b.replace("+", "")) || a.localeCompare(b),
  );
}

/** Grupy kategorii do selecta z optgroup, gdy data urodzenia nieznana. */
export function categoryGroupsFor(sex: string) {
  const key = sex === "female" ? "female" : "male";
  return (Object.keys(categoriesByAgeSex) as AgeGroup[]).map((group) => ({
    group,
    label: ageGroupLabels[group],
    categories: categoriesByAgeSex[group][key],
  }));
}

export const weightCategories = [
  ...new Set([
    ...categoriesFor("female"),
    ...categoriesFor("male"),
  ]),
];
