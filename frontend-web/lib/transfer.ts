/** Pomocnicze funkcje importu planów i eksportu dziennika (web). */

export type ImportPreviewItem = {
  exercise_name: string;
  sets: number;
  reps: number;
  load_type: string;
  load_value: number;
  percent_basis: string | null;
  percent_basis_label: string | null;
  rest_seconds: number;
  notes: string;
};

export type ImportPreview = {
  plans: { name: string; items: ImportPreviewItem[] }[];
  errors: { row: number; message: string }[];
  total_rows: number;
  valid_rows: number;
};

/** Szablon CSV do pobrania — nagłówki i przykładowe wiersze po polsku. */
export const IMPORT_TEMPLATE_CSV = [
  "plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi",
  "Poniedziałek;Rwanie;5;2;70;procent;;120;technika",
  "Poniedziałek;Ciągi rwaniowe;4;3;120;procent;rwanie;180;",
  "Środa;Zarzut + podrzut;5;2;75;procent;;180;",
  "Środa;Przysiad tylny;5;5;100;kg;;180;",
  "",
].join("\n");

export function isImportFileName(name: string): boolean {
  const lower = name.toLowerCase();
  return lower.endsWith(".csv") || lower.endsWith(".xlsx") || lower.endsWith(".txt");
}

/** Etykieta obciążenia pozycji podglądu, np. „70% rwania” albo „100 kg”. */
export function importLoadLabel(item: ImportPreviewItem): string {
  const value = Number.isInteger(item.load_value)
    ? `${item.load_value}`
    : `${item.load_value}`.replace(".", ",");
  if (item.load_type === "percent") {
    return item.percent_basis_label
      ? `${value}% (${item.percent_basis_label})`
      : `${value}%`;
  }
  return `${value} kg`;
}

/** Czy podgląd pozwala zapisać import (są plany i nie ma błędów). */
export function canImport(preview: ImportPreview | null): boolean {
  return Boolean(preview && preview.errors.length === 0 && preview.plans.length > 0);
}

/** Plik → base64 (bez prefiksu data:), bezpiecznie dla większych plików. */
export async function fileToBase64(file: File): Promise<string> {
  const buffer = new Uint8Array(await file.arrayBuffer());
  let binary = "";
  const chunk = 0x8000;
  for (let offset = 0; offset < buffer.length; offset += chunk) {
    binary += String.fromCharCode(...buffer.subarray(offset, offset + chunk));
  }
  return btoa(binary);
}

/** Pobranie tekstu jako pliku (szablon CSV, eksport dziennika). */
export function downloadText(filename: string, text: string, type = "text/csv;charset=utf-8") {
  const blob = new Blob([text], { type });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}
