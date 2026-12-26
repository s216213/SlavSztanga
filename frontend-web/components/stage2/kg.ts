import { formatKg } from "@/lib/format";

export function kgText(value: number | null | undefined): string {
  if (value == null) return "—";
  return formatKg(value).replace(".", ",");
}

export function parseKg(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
}
