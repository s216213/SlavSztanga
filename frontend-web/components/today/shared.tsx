"use client";

import type { ScheduleItem } from "@/lib/types";

export type SetDraft = { reps: string; weight: string; rpe: string; rir: string; success: boolean; note: string };

export type ItemDraft = { item: ScheduleItem; sets: SetDraft[]; skipped: boolean };

export function draftsFrom(items: ScheduleItem[]): ItemDraft[] {
  return items.map((item) => ({
    item,
    skipped: false,
    sets: Array.from({ length: item.sets }, () => ({
      reps: String(item.reps),
      weight: String(item.resolved_kg ?? (item.load_type === "kg" ? item.load_value : "")).replace(".", ","),
      rpe: "",
      rir: "",
      success: true,
      note: "",
    })),
  }));
}
