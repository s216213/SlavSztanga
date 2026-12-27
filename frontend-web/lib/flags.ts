/** Kontrakt flag platformy: GET /flags zwraca mapę, PATCH /admin/flags ją zmienia. */
export type FlagValue = boolean | number | string;
export type Flags = Record<string, FlagValue> & {
  new_look: boolean;
  modals: boolean;
  auto_absence: boolean;
  auto_absence_delay_hours: number;
  club_record_notification: boolean;
  weekly_summary: boolean;
  plan_tomorrow_hour: number;
  offline: boolean;
  widget: boolean;
  maintenance_mode: boolean;
  maintenance_message: string;
  weigh_in_reminders: boolean;
  stats: boolean;
  start_history: boolean;
  rest_timer_background: boolean;
};

export const DEFAULT_FLAGS: Flags = {
  new_look: true,
  modals: true,
  auto_absence: true,
  auto_absence_delay_hours: 3,
  club_record_notification: true,
  weekly_summary: true,
  plan_tomorrow_hour: 18,
  offline: true,
  widget: true,
  maintenance_mode: false,
  maintenance_message: "",
  antispam_plan_request: 1,
  antispam_presence: 3,
  antispam_question: 5,
  weigh_in_reminders: true,
  stats: true,
  start_history: true,
  rest_timer_background: true,
};

const BOOL_KEYS = [
  "new_look", "modals", "auto_absence", "club_record_notification",
  "weekly_summary", "offline", "widget", "maintenance_mode", "weigh_in_reminders",
  "stats", "start_history", "rest_timer_background",
] as const;
const NUMBER_KEYS = ["auto_absence_delay_hours", "plan_tomorrow_hour"] as const;

function asBool(value: unknown): boolean | undefined {
  if (typeof value === "boolean") return value;
  if (value === "true" || value === 1) return true;
  if (value === "false" || value === 0) return false;
  return undefined;
}
function asNumber(value: unknown): number | undefined {
  const n = typeof value === "number" ? value : typeof value === "string" ? Number(value) : NaN;
  return Number.isFinite(n) ? n : undefined;
}

/** Defensywnie: mapa, {flags:{…}} albo {flags:[{key,value}]}; znane klucze i antispam_* zostają, reszta odpada. */
export function normalizeFlags(raw: unknown): Flags {
  const out: Flags = { ...DEFAULT_FLAGS };
  let map: Record<string, unknown> = {};
  if (Array.isArray(raw)) {
    for (const row of raw) {
      if (row && typeof row === "object") {
        const r = row as Record<string, unknown>;
        const key = r.key ?? r.name;
        if (typeof key === "string") map[key] = r.value;
      }
    }
  } else if (raw && typeof raw === "object") {
    const obj = raw as Record<string, unknown>;
    const inner = obj.flags;
    if (inner && typeof inner === "object" && !Array.isArray(inner)) map = inner as Record<string, unknown>;
    else if (Array.isArray(inner)) return normalizeFlags(inner);
    else map = obj;
  }
  for (const [key, value] of Object.entries(map)) {
    // Tylko znane klucze (+ antispam_*): wycofane flagi ze starego backendu
    // nie wracają do stanu ani do edytora flag.
    if (!(key in DEFAULT_FLAGS) && !key.startsWith("antispam_")) continue;
    if (typeof value === "boolean" || typeof value === "number" || typeof value === "string") out[key] = value;
  }
  for (const key of BOOL_KEYS) out[key] = asBool(map[key]) ?? DEFAULT_FLAGS[key];
  for (const key of NUMBER_KEYS) out[key] = asNumber(map[key]) ?? DEFAULT_FLAGS[key];
  if (typeof map.maintenance_message === "string") out.maintenance_message = map.maintenance_message;
  return out;
}

export const FLAG_META: { key: string; label: string; hint: string; kind: "bool" | "number" | "text"; min?: number; max?: number }[] = [
  { key: "new_look", label: "Nowy wygląd", hint: "Minimalistyczny wygląd 2.0.", kind: "bool" },
  { key: "modals", label: "Modale", hint: "Wyłączone: formularze pokazują się inline zamiast w oknach.", kind: "bool" },
  { key: "auto_absence", label: "Automatyczne nieobecności", hint: "Z harmonogramu treningów klubu/grupy.", kind: "bool" },
  { key: "auto_absence_delay_hours", label: "Opóźnienie auto-nieobecności (h)", hint: "Po ilu godzinach od końca treningu oznaczać nieobecność.", kind: "number", min: 0, max: 48 },
  { key: "club_record_notification", label: "Powiadomienie o rekordzie klubu", hint: "Sinclair: ogłoszenie nowego rekordu klubu.", kind: "bool" },
  { key: "weekly_summary", label: "Podsumowanie tygodnia", hint: "Poniedziałkowe podsumowanie dla trenera.", kind: "bool" },
  { key: "plan_tomorrow_hour", label: "Plan na jutro od godziny", hint: "Od tej godziny zawodnik widzi plan na jutro.", kind: "number", min: 0, max: 23 },
  { key: "offline", label: "Tryb offline", hint: "Cache danych i praca bez połączenia.", kind: "bool" },
  { key: "widget", label: "Widżet", hint: "Widżet aplikacji mobilnej.", kind: "bool" },
  { key: "maintenance_mode", label: "Tryb konserwacji", hint: "Blokuje platformę dla wszystkich poza superadminem.", kind: "bool" },
  { key: "maintenance_message", label: "Komunikat konserwacji", hint: "Treść pokazywana użytkownikom podczas konserwacji.", kind: "text" },
  { key: "antispam_plan_request", label: "Antyspam: prośby o plan / dzień", hint: "Limit na zawodnika (0 = blokada).", kind: "number", min: 0, max: 100 },
  { key: "antispam_presence", label: "Antyspam: zgłoszenia obecności / dzień", hint: "Limit na zawodnika (0 = blokada).", kind: "number", min: 0, max: 100 },
  { key: "antispam_question", label: "Antyspam: pytania do trenera / dzień", hint: "Limit na zawodnika (0 = blokada).", kind: "number", min: 0, max: 100 },
  { key: "weigh_in_reminders", label: "Przypomnienia o ważeniu", hint: "Checkpointy 14 / 7 / 1 dzień przed zawodami.", kind: "bool" },
  { key: "stats", label: "Statystyki", hint: "Zakładka statystyk zawodnika.", kind: "bool" },
  { key: "start_history", label: "Historia startów", hint: "Zakładka historii startów zawodnika.", kind: "bool" },
];
