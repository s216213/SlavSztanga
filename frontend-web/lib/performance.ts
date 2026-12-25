/** Normalizacja odpowiedzi startów/statystyk/ważenia — backend rozwija się równolegle, kształty mogą się różnić. */
export type StartRow = {
  id: string; date: string; competition: string; category: string | null;
  snatchAttempts: (number | null)[]; cleanAttempts: (number | null)[];
  snatchKg: number | null; cleanKg: number | null; totalKg: number | null;
  bodyWeightKg: number | null; place: number | null; sinclair: number | null; note: string;
};
export type SeriesPoint = { date: string; value: number };
export type AthleteStats = {
  sinclair: SeriesPoint[]; total: SeriesPoint[]; snatch: SeriesPoint[]; clean: SeriesPoint[];
  attendance: { present: number; total: number; percent: number | null; streak: number | null };
  volume: SeriesPoint[]; volumeTotalKg: number | null;
  records: { snatch: number | null; clean: number | null; total: number | null; sinclair: number | null; bodyWeightKg: number | null };
  comparison: { label: string; value: string }[];
  raw: Record<string, unknown>;
};
export type WeighIn = {
  id: string; eventId: string | null; eventName: string; eventDate: string | null;
  checkpointDays: number | null; weightKg: number | null; category: string | null;
  status: string; recordedAt: string | null; athleteId: string | null; athleteName: string | null;
};

type Obj = Record<string, unknown>;
const obj = (v: unknown): Obj => (v && typeof v === "object" && !Array.isArray(v) ? (v as Obj) : {});
const num = (v: unknown): number | null => {
  const n = typeof v === "number" ? v : typeof v === "string" && v.trim() ? Number(v.replace(",", ".")) : NaN;
  return Number.isFinite(n) ? n : null;
};
const str = (v: unknown): string => (typeof v === "string" ? v : v == null ? "" : String(v));
const pick = (o: Obj, keys: string[]) => keys.map((k) => o[k]).find((v) => v !== undefined && v !== null);
function list(raw: unknown, keys: string[]): Obj[] {
  if (Array.isArray(raw)) return raw.map(obj);
  const o = obj(raw);
  for (const k of keys) if (Array.isArray(o[k])) return (o[k] as unknown[]).map(obj);
  return [];
}
function attempts(o: Obj, keys: string[]): (number | null)[] {
  const v = pick(o, keys);
  if (Array.isArray(v)) return [0, 1, 2].map((i) => num(obj(v[i]).kg ?? obj(v[i]).weight_kg ?? v[i]));
  return [1, 2, 3].map((i) => num(o[`${keys[0]}_${i}`] ?? o[`${keys[0]}${i}`]));
}

export function normalizeStarts(raw: unknown): StartRow[] {
  return list(raw, ["starts", "history", "items", "results"]).map((o, i) => {
    const snatchAttempts = attempts(o, ["snatch_attempts", "snatch"]);
    const cleanAttempts = attempts(o, ["cj_attempts", "clean_and_jerk_attempts", "clean_attempts", "clean_and_jerk"]);
    const best = (a: (number | null)[], direct: unknown) =>
      num(direct) ?? (a.some((x) => x != null) ? Math.max(...a.filter((x): x is number => x != null && x > 0), 0) || null : null);
    const snatchKg = best(snatchAttempts, pick(o, ["snatch_result_kg", "snatch_kg", "best_snatch_kg"]));
    const cleanKg = best(cleanAttempts, pick(o, ["cj_result_kg", "clean_and_jerk_kg", "clean_kg", "best_clean_and_jerk_kg"]));
    return {
      id: str(pick(o, ["id", "start_id"])) || `start-${i}`,
      date: str(pick(o, ["date", "competition_date", "starts_at", "held_on"])).slice(0, 10),
      competition: str(pick(o, ["competition", "competition_name", "event_name", "name", "title"])) || "Zawody",
      category: str(pick(o, ["weight_category", "category"])) || null,
      snatchAttempts, cleanAttempts, snatchKg, cleanKg,
      totalKg: (num(pick(o, ["total_kg", "total"])) || null) ?? (snatchKg && cleanKg ? snatchKg + cleanKg : null),
      bodyWeightKg: num(pick(o, ["bodyweight_kg", "body_weight_kg", "weight_kg", "mass_kg"])),
      place: num(pick(o, ["place", "position", "rank"])),
      sinclair: num(o.sinclair),
      note: str(o.note ?? o.notes),
    };
  }).sort((a, b) => b.date.localeCompare(a.date));
}

function series(raw: unknown): SeriesPoint[] {
  if (!Array.isArray(raw)) return [];
  return raw.map((row) => {
    const o = obj(row);
    const date = str(pick(o, ["date", "month", "recorded_on", "achieved_on", "week_start", "x"])).slice(0, 10);
    const value = num(pick(o, ["value", "kg", "y", "total", "sinclair", "volume_kg", "weight_kg", "percent", "rate_percent"]));
    return date && value != null ? { date, value } : null;
  }).filter((p): p is SeriesPoint => p != null).sort((a, b) => a.date.localeCompare(b.date));
}
function seriesFrom(o: Obj, keys: string[]): SeriesPoint[] {
  for (const k of keys) { const s = series(o[k]); if (s.length) return s; }
  return [];
}

export function normalizeStats(raw: unknown): AthleteStats {
  const o = obj(raw); const inner = obj(o.stats); const s = Object.keys(inner).length ? { ...o, ...inner } : o;
  const records = obj(pick(s, ["records", "current", "best"]));
  const nested = obj(s.series);
  const withSeries = (keys: string[]) => {
    for (const k of keys) { const v = series(nested[k]); if (v.length) return v; }
    return seriesFrom(s, keys);
  };
  const att = obj(pick(s, ["attendance", "presence"]));
  const attSummary = obj(att.summary);
  const trend = list(s, ["trend", "history", "sinclair_history", "series"]);
  const fromTrend = (keys: string[]) => trend.map((row) => {
    const date = str(pick(row, ["date", "month", "x"])).slice(0, 10);
    const value = num(pick(row, keys));
    return date && value != null ? { date, value } : null;
  }).filter((p): p is SeriesPoint => p != null);
  const volume = seriesFrom(s, ["weekly_volume", "volume", "volume_series", "sessions"]);
  const comparisonRaw = pick(s, ["comparison", "comparisons", "deltas"]);
  const comparison: { label: string; value: string }[] = [];
  if (Array.isArray(comparisonRaw)) for (const row of comparisonRaw) {
    const r = obj(row); const label = str(pick(r, ["label", "name", "metric"]));
    const value = pick(r, ["value", "delta", "change"]);
    if (label && value != null) comparison.push({ label, value: str(value) });
  } else if (comparisonRaw && typeof comparisonRaw === "object") {
    const delta = obj(obj(comparisonRaw).delta);
    const labels: Record<string, string> = { sessions: "Sesje vs poprzedni okres", volume_kg: "Objętość vs poprzedni okres (kg)", attendance_rate_percent: "Obecność vs poprzedni okres (pp)", best_total_kg: "Najlepszy dwubój vs poprzedni okres (kg)", best_sinclair: "Sinclair vs poprzedni okres" };
    for (const [key, value] of Object.entries(delta)) if (value != null) comparison.push({ label: labels[key] ?? key, value: `${Number(value) >= 0 ? "+" : ""}${value}` });
    if (!comparison.length) for (const [label, value] of Object.entries(obj(comparisonRaw))) if (value != null && typeof value !== "object") comparison.push({ label, value: str(value) });
  }
  const monthly = list(s, ["attendance_monthly"]);
  const present = num(pick(attSummary, ["present"]) ?? att.present) ?? monthly.reduce((a, r) => a + (num(r.present) ?? 0), 0);
  const total = num(pick(attSummary, ["total"]) ?? att.total) ?? monthly.reduce((a, r) => a + (num(r.total) ?? 0), 0);
  return {
    sinclair: withSeries(["sinclair", "sinclair_series", "sinclair_history"]).length ? withSeries(["sinclair", "sinclair_series", "sinclair_history"]) : fromTrend(["sinclair"]),
    total: withSeries(["total", "total_series"]).length ? withSeries(["total", "total_series"]) : fromTrend(["total", "total_kg"]),
    snatch: withSeries(["snatch", "snatch_series"]).length ? withSeries(["snatch", "snatch_series"]) : fromTrend(["snatch", "snatch_kg"]),
    clean: withSeries(["clean_and_jerk", "clean", "clean_series"]).length ? withSeries(["clean_and_jerk", "clean", "clean_series"]) : fromTrend(["clean_and_jerk", "clean_and_jerk_kg"]),
    attendance: {
      present, total,
      percent: num(pick(attSummary, ["rate_percent", "percent"]) ?? att.percent) ?? (total ? Math.round((present / total) * 100) : null),
      streak: num(pick(attSummary, ["streak"]) ?? att.streak ?? s.streak),
    },
    volume,
    volumeTotalKg: num(pick(s, ["volume_total_kg", "total_volume_kg"])) ?? (volume.length ? volume.reduce((a, p) => a + p.value, 0) : null),
    records: {
      snatch: num(pick(records, ["snatch", "snatch_kg"]) ?? s.snatch_kg),
      clean: num(pick(records, ["clean_and_jerk", "clean_and_jerk_kg", "clean"]) ?? s.clean_and_jerk_kg),
      total: num(pick(records, ["total", "total_kg"]) ?? s.total_kg),
      sinclair: num(records.sinclair ?? s.sinclair_current),
      bodyWeightKg: num(pick(records, ["body_weight_kg"]) ?? s.body_weight_kg),
    },
    comparison, raw: s,
  };
}

export function normalizeWeighIns(raw: unknown): WeighIn[] {
  const root = obj(raw);
  const rows: WeighIn[] = [];
  // Kształt backendu: {event_id, event_name, event_date, athletes:[{checkpoints:{"14d":{bodyweight_kg}|null}}]}
  if (Array.isArray(root.athletes)) {
    for (const athlete of root.athletes.map(obj)) {
      const checkpoints = obj(athlete.checkpoints);
      for (const [key, value] of Object.entries(checkpoints)) {
        if (!value || typeof value !== "object") continue;
        const row = obj(value);
        rows.push({
          id: str(row.id) || `${str(athlete.athlete_id)}-${key}`,
          eventId: str(root.event_id) || null,
          eventName: str(root.event_name) || "Zawody",
          eventDate: str(root.event_date).slice(0, 10) || null,
          checkpointDays: num(key.replace(/[^0-9]/g, "")),
          weightKg: num(pick(row, ["bodyweight_kg", "weight_kg", "body_weight_kg"])),
          category: str(athlete.weight_category) || null,
          status: "recorded",
          recordedAt: str(pick(row, ["created_at", "updated_at"])) || null,
          athleteId: str(athlete.athlete_id) || null,
          athleteName: str(athlete.display_name) || null,
        });
      }
      if (!Object.values(checkpoints).some(Boolean) && num(athlete.latest_bodyweight_kg) != null) {
        rows.push({
          id: `${str(athlete.athlete_id)}-latest`, eventId: str(root.event_id) || null,
          eventName: str(root.event_name) || "Zawody", eventDate: str(root.event_date).slice(0, 10) || null,
          checkpointDays: null, weightKg: num(athlete.latest_bodyweight_kg),
          category: str(athlete.weight_category) || null, status: "recorded", recordedAt: null,
          athleteId: str(athlete.athlete_id) || null, athleteName: str(athlete.display_name) || null,
        });
      }
    }
    return rows;
  }
  return list(raw, ["weigh_ins", "weighins", "items", "checkpoints"]).map((o, i) => ({
    id: str(pick(o, ["id", "weigh_in_id"])) || `weigh-${i}`,
    eventId: str(pick(o, ["event_id", "competition_id"])) || null,
    eventName: str(pick(o, ["event_name", "competition", "competition_name", "name"])) || "Zawody",
    eventDate: str(pick(o, ["event_date", "competition_date", "starts_at", "date"])).slice(0, 10) || null,
    checkpointDays: num(pick(o, ["checkpoint_days", "days_before"])) ?? num(str(o.checkpoint).replace(/[^0-9]/g, "")),
    weightKg: num(pick(o, ["bodyweight_kg", "weight_kg", "body_weight_kg", "mass_kg"])),
    category: str(pick(o, ["weight_category", "category"])) || null,
    status: str(o.status) || (num(pick(o, ["bodyweight_kg", "weight_kg", "body_weight_kg"])) != null ? "recorded" : "pending"),
    recordedAt: str(pick(o, ["recorded_at", "created_at", "updated_at"])) || null,
    athleteId: str(pick(o, ["athlete_id", "user_id"])) || null,
    athleteName: str(pick(o, ["athlete_name", "display_name"])) || null,
  }));
}

/** Checkpoint dla daty zawodów: 14/7/1 dzień przed (najbliższy nieprzekroczony próg). */
export function checkpointFor(eventDate: string, today: string): number | null {
  const days = Math.round((Date.parse(`${eventDate}T12:00:00`) - Date.parse(`${today}T12:00:00`)) / 86_400_000);
  if (Number.isNaN(days) || days < 0) return null;
  if (days <= 1) return 1;
  if (days <= 7) return 7;
  if (days <= 14) return 14;
  return null;
}
export function categoryDelta(weightKg: number | null, category: string | null): number | null {
  if (weightKg == null || !category || category.startsWith("+")) return null;
  const limit = Number(category.replace(",", "."));
  return Number.isFinite(limit) ? Math.round((weightKg - limit) * 10) / 10 : null;
}
