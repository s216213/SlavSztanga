"use client";

import type { ScheduleItem } from "@/lib/types";

export type SetDraft = { reps: string; weight: string; rpe: string; rir: string; success: boolean; skipped: boolean; note: string };

export type ItemDraft = { item: ScheduleItem; sets: SetDraft[]; skipped: boolean };

export function draftsFrom(items: ScheduleItem[]): ItemDraft[] {
  return items.map((item) => ({
    item,
    skipped: false,
    sets: Array.from({ length: item.sets }, (_, index) => ({
      reps: String(item.set_reps?.[index] ?? item.reps),
      weight: String(item.set_resolved_kg?.[index] ?? item.resolved_kg ?? (item.load_type === "kg" ? item.load_value : "")).replace(".", ","),
      rpe: "",
      rir: "",
      success: true,
      skipped: false,
      note: "",
    })),
  }));
}
