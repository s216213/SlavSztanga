"use client";

import { t } from "@/lib/i18n/pl";

export type Stats = {
  users: number;
  athletes: number;
  logs: number;
  exercises: number;
  series?: { date: string; logs: number; present: number }[];
};

export type AuditEntry = {
  id: string;
  actor_login: string | null;
  action: string;
  entity: string;
  created_at: string;
};

export type AchievementDef = {
  id: string;
  name: string;
  description: string;
  category: string;
  rule: unknown;
  active: boolean;
  archived?: boolean;
};

export function auditLabel(action: string) {
  const labels: Record<string, string> = {
    create: "Utworzenie",
    update: "Zmiana",
    update_items: "Zmiana ćwiczeń planu",
    upsert: "Zapis",
    archive: "Archiwizacja",
    restore: "Przywrócenie",
    delete: "Usunięcie",
    delete_permanent: "Usunięcie na stałe",
    block: "Blokada konta",
    unblock: "Odblokowanie konta",
    reset_password: "Reset hasła",
    view_temporary_password: "Podgląd hasła tymczasowego",
    change_password: "Zmiana hasła",
    assign: "Przypisanie",
    copy: "Kopiowanie",
    copy_week: "Kopiowanie tygodnia",
    confirm: "Potwierdzenie",
    mark: "Oznaczenie obecności",
    import: "Import",
    export: "Eksport",
    test_push: "Test powiadomienia",
  };
  return labels[action] ?? `Inne zdarzenie (${action.replaceAll("_", " ")})`;
}

export function entityLabel(entity: string) {
  const labels: Record<string, string> = {
    user: "konto",
    athlete: "zawodnik",
    exercise: "ćwiczenie",
    achievement: "osiągnięcie",
    settings: "ustawienia",
    tag: "tag",
    plan: "plan",
    plans: "plany",
    plan_assignment: "przypisanie planu",
    week_template: "szablon tygodnia",
    group: "grupa",
    personal_record: "rekord",
    body_weight: "masa ciała",
    attendance: "obecność",
    workout_log: "wpis dziennika",
    workout_comment: "komentarz do treningu",
    visibility: "widoczność planu",
    test_data: "dane testowe",
    platform: "platforma",
  };
  return labels[entity] ?? entity.replaceAll("_", " ");
}

export function roleLabel(role: string) {
  if (role === "coach") return t.coach;
  if (role === "athlete") return t.athlete;
  if (role === "superadmin") return t.modeAdmin;
  return role;
}

/** Etykieta zestawu ról konta, np. „Superadmin · Trener · Zawodnik”. */
export function modesLabel(role: string, roles?: string[]) {
  const set = roles && roles.length > 0 ? roles : [role];
  return set.map(roleLabel).join(" · ");
}

export function ruleLabel(rule: unknown) {
  const r = (rule ?? {}) as { type?: string; threshold?: number; count?: number; points?: number };
  const labels: Record<string, string> = {
    snatch_kg: "Rwanie",
    clean_and_jerk_kg: "Podrzut",
    total_kg: "Dwubój",
    sinclair: "Sinclair",
    streak: "Seria obecności",
    sessions: "Liczba treningów",
    first_session: "Pierwszy trening",
    first_record: "Pierwszy rekord",
    full_week: "Pełny tydzień obecności",
  };
  const value = r.threshold ?? r.count ?? r.points;
  const unit = r.type?.endsWith("_kg") ? " kg" : r.type === "sinclair" ? " pkt" : "";
  return `${labels[r.type ?? ""] ?? r.type ?? "warunek"}${value != null ? `: ${value}${unit}` : ""}`;
}
