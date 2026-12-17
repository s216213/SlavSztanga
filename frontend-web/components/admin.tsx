"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { LineChart } from "@/components/charts";
import { Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending, VersionTag, fieldClass } from "@/components/ui";
import { useSession } from "@/lib/session";
import { api, apiOrigin } from "@/lib/api";
import { readAccess } from "@/lib/api";
import { t, visibilities } from "@/lib/i18n/pl";
import type { User } from "@/lib/types";

type Stats = {
  users: number;
  athletes: number;
  logs: number;
  exercises: number;
  series?: { date: string; logs: number; present: number }[];
};
type AuditEntry = {
  id: string;
  actor_login: string | null;
  action: string;
  entity: string;
  created_at: string;
};
type AchievementDef = {
  id: string;
  name: string;
  description: string;
  category: string;
  rule: unknown;
  active: boolean;
};

function auditLabel(action: string) {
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

function entityLabel(entity: string) {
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

function modesLabel(role: string) {
  if (role === "coach") return t.coach;
  if (role === "athlete") return t.athlete;
  if (role === "superadmin") return t.modeAdmin;
  return role;
}

export function AdminHome() {
  const [stats, setStats] = useState<Stats | null>(null);
  const [coaches, setCoaches] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Stats>("/admin/stats")
      .then(setStats)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    // Widok Trener mają konta coach i superadmin — liczymy obie role.
    Promise.all([
      api<{ total: number }>("/admin/users?role=coach&limit=1"),
      api<{ total: number }>("/admin/users?role=superadmin&limit=1"),
    ])
      .then(([coachRows, adminRows]) => setCoaches(coachRows.total + adminRows.total))
      .catch(() => setCoaches(null));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!stats) return <Pending />;
  const cards = [
    [t.users, stats.users],
    ["Trenerzy", coaches ?? "—"],
    [t.athletes, stats.athletes],
    ["Wpisy dziennika", stats.logs],
    [t.dictionary, stats.exercises],
  ] as const;
  return (
    <div>
      <PageTitle title={t.admin} />
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        {cards.map(([label, value]) => (
          <Card key={label}>
            <p className="text-mute">{label}</p>
            <p className="text-3xl font-semibold sm:text-4xl">{value}</p>
          </Card>
        ))}
      </div>
      <div className="mt-4 grid gap-3 lg:grid-cols-2">
        <Card className="p-4">
          <LineChart
            points={(stats.series ?? []).map((row) => ({ x: row.date, y: row.logs }))}
            label="Wpisy dziennika, 14 dni"
            unit="wpisów"
            emptyText="Brak wpisów z ostatnich 14 dni. Wykres pojawi się po pierwszym zapisanym treningu."
          />
        </Card>
        <Card className="p-4">
          <LineChart
            points={(stats.series ?? []).map((row) => ({ x: row.date, y: row.present }))}
            label="Obecni, 14 dni"
            unit="osób"
            emptyText="Brak oznaczonej obecności z ostatnich 14 dni. Wykres pojawi się po odhaczeniu treningu."
          />
        </Card>
      </div>
      <p className="mt-4 text-xs text-faint">
        <VersionTag />
      </p>
    </div>
  );
}

export function UsersScreen() {
  const session = useSession();
  const feedback = useFeedback();
  const [users, setUsers] = useState<User[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [password, setPassword] = useState<{ login: string; value: string } | null>(null);
  const [query, setQuery] = useState("");
  const [form, setForm] = useState({ login: "", display_name: "", role: "coach", sex: "male", coach_id: "" });
  const [coaches, setCoaches] = useState<User[]>([]);

  function reload() {
    return api<{ users: User[] }>("/admin/users?limit=100").then((data) => setUsers(data.users));
  }
  useEffect(() => {
    api<{ users: User[] }>("/admin/users?limit=100")
      .then((data) => setUsers(data.users))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    Promise.all([
      api<{ users: User[] }>("/admin/users?role=coach"),
      api<{ users: User[] }>("/admin/users?role=superadmin"),
    ])
      .then(([coachRows, adminRows]) => setCoaches([...coachRows.users, ...adminRows.users]))
      .catch(() => setCoaches([]));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!form.login.trim() || !form.display_name.trim()) {
      setFieldError("Uzupełnij login i imię. Pusty formularz nie zostanie zapisany.");
      return;
    }
    if (form.role === "athlete" && !form.coach_id) {
      setFieldError("Wybierz trenera zawodnika.");
      return;
    }
    setFieldError(null);
    try {
      const created = await api<{ temporary_password: string; user: User }>("/admin/users", {
        method: "POST",
        body: JSON.stringify({
          login: form.login,
          display_name: form.display_name,
          role: form.role,
          sex: form.sex,
          coach_id: form.role === "athlete" ? form.coach_id : undefined,
          has_athlete_profile: form.role === "athlete",
        }),
      });
      setPassword({ login: created.user?.login ?? form.login, value: created.temporary_password });
      setForm({ login: "", display_name: "", role: "coach", sex: "male", coach_id: "" });
      feedback.toast("Konto utworzone");
      await reload();
    } catch (err) {
      setFieldError(err instanceof Error ? err.message : t.error);
    }
  }

  async function setRole(id: string, role: string) {
    if (id === session.user?.id) return;
    const ok = await feedback.confirm("Zmienić rolę tego konta?");
    if (!ok) return;
    try {
      await api(`/admin/users/${id}`, { method: "PATCH", body: JSON.stringify({ role }) });
      feedback.toast("Zmieniono rolę");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function block(id: string, blocked: boolean) {
    if (id === session.user?.id) return;
    const ok = await feedback.confirm(blocked ? "Zablokować to konto?" : "Odblokować to konto?");
    if (!ok) return;
    try {
      await api(`/admin/users/${id}/block`, { method: "POST", body: JSON.stringify({ blocked }) });
      feedback.toast(blocked ? "Zablokowano" : "Odblokowano");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function showTemporary(user: User) {
    try {
      const result = await api<{ temporary_password: string; login?: string }>(
        `/admin/users/${user.id}/temporary-password`,
      );
      setPassword({ login: result.login ?? user.login, value: result.temporary_password });
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : t.error);
    }
  }

  async function reset(user: User) {
    const ok = await feedback.confirm(`Zresetować hasło konta ${user.login}?`);
    if (!ok) return;
    try {
      const result = await api<{ temporary_password: string; login?: string }>(`/admin/users/${user.id}/reset-password`, {
        method: "POST",
      });
      setPassword({ login: result.login ?? user.login, value: result.temporary_password });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function archive(user: User) {
    if (user.id === session.user?.id) return;
    const ok = await feedback.confirm(`Zarchiwizować konto ${user.login}?`);
    if (!ok) return;
    try {
      await api(`/admin/users/${user.id}/archive`, { method: "POST" });
      feedback.toast("Zarchiwizowano", () => void api(`/admin/users/${user.id}/restore`, { method: "POST" }).then(() => reload()));
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (!users && error) return <Banner kind="error">{error}</Banner>;
  if (!users) return <Pending />;
  const needle = query.trim().toLocaleLowerCase("pl-PL");
  const visibleUsers = needle
    ? users.filter(
        (user) =>
          user.display_name.toLocaleLowerCase("pl-PL").includes(needle) ||
          user.login.toLocaleLowerCase("pl-PL").includes(needle),
      )
    : users;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.users} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword} dla loginu {password.login}: {password.value}{" "}
          <button
            type="button"
            className="ml-2 min-h-11 underline"
            onClick={() => void navigator.clipboard.writeText(password.value)}
          >
            {t.copyPassword}
          </button>
          <button type="button" className="ml-2 min-h-11 underline" onClick={() => setPassword(null)}>
            {t.close}
          </button>
        </Banner>
      ) : null}
      <form onSubmit={create} className="grid max-w-xl gap-3 rounded-2xl border border-line bg-card p-5">
        <Field label={t.login} error={fieldError && (!form.login.trim() || fieldError.toLowerCase().includes("login")) ? fieldError : null}>
          <input className={fieldClass} value={form.login} onChange={(e) => setForm({ ...form, login: e.target.value })} />
        </Field>
        <Field label={t.displayName}>
          <input className={fieldClass} value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} />
        </Field>
        <Field label={t.role}>
          <select className={fieldClass} value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
            <option value="athlete">{t.athlete}</option>
            <option value="coach">{t.coach}</option>
            <option value="superadmin">{t.modeAdmin}</option>
          </select>
        </Field>
        {form.role === "athlete" ? (
          <Field label="Płeć">
            <select className={fieldClass} value={form.sex} onChange={(e) => setForm({ ...form, sex: e.target.value })}>
              <option value="male">Mężczyzna</option>
              <option value="female">Kobieta</option>
            </select>
          </Field>
        ) : null}
        {form.role === "athlete" ? (
          <Field label={t.coach} error={fieldError && !form.coach_id ? "Wybierz trenera" : null}>
            <select className={fieldClass} value={form.coach_id} onChange={(e) => setForm({ ...form, coach_id: e.target.value })}>
              <option value="">Wybierz trenera</option>
              {coaches.map((coach) => (
                <option key={coach.id} value={coach.id}>
                  {coach.display_name} ({coach.login})
                </option>
              ))}
            </select>
          </Field>
        ) : null}
        {fieldError ? <Banner kind="error">{fieldError}</Banner> : null}
        <Button type="submit">{t.add}</Button>
      </form>
      <Field label={t.search}>
        <input
          className={fieldClass}
          value={query}
          placeholder="Nazwa albo login, np. test"
          onChange={(e) => setQuery(e.target.value)}
        />
      </Field>
      {visibleUsers.length === 0 ? (
        <Empty
          title={t.noResults}
          text={`Żadne konto nie pasuje do frazy „${query.trim()}”. Sprawdź pisownię albo wyczyść wyszukiwarkę.`}
          action="Wyczyść wyszukiwarkę"
          onAction={() => setQuery("")}
        />
      ) : null}
      <div className="grid gap-3 lg:grid-cols-2">
      {visibleUsers.map((user) => {
        const mine = user.id === session.user?.id;
        return (
        <Card key={user.id}>
          <div className="flex items-center gap-3">
            <Initials name={user.display_name} />
            <div>
              <p className="text-lg font-semibold">
                {user.display_name} <span className="text-mute">{user.login}</span>
              </p>
              <p className="text-mute">{user.blocked ? "Zablokowane" : modesLabel(user.role)}</p>
            </div>
          </div>
          <div className="mt-3 flex flex-wrap gap-2">
            <select
              className={`${fieldClass} sm:w-auto`}
              value={user.role}
              disabled={mine}
              aria-label={t.role}
              onChange={(e) => void setRole(user.id, e.target.value)}
            >
              <option value="athlete">{t.athlete}</option>
              <option value="coach">{t.coach}</option>
              <option value="superadmin">{t.modeAdmin}</option>
            </select>
            <Button tone="danger" disabled={mine} onClick={() => void block(user.id, !user.blocked)}>
              {user.blocked ? t.unblock : t.block}
            </Button>
            <Button tone="line" onClick={() => void reset(user)}>
              {t.resetPassword}
            </Button>
            {user.must_change_password ? (
              <Button tone="line" onClick={() => void showTemporary(user)}>
                {t.showTemporaryPassword}
              </Button>
            ) : null}
            <Button tone="danger" disabled={mine} onClick={() => void archive(user)}>
              {t.archive}
            </Button>
          </div>
        </Card>
        );
      })}
      </div>
    </div>
  );
}

function ruleLabel(rule: unknown) {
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

export function AchievementAdmin() {
  const feedback = useFeedback();
  const [rows, setRows] = useState<AchievementDef[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ruleError, setRuleError] = useState<string | null>(null);
  const [editing, setEditing] = useState<string | null>(null);
  const [form, setForm] = useState({
    name: "",
    description: "",
    category: "rekordy",
    kind: "snatch_kg",
    threshold: "80",
  });
  useEffect(() => {
    api<{ achievements: AchievementDef[] }>("/admin/achievements")
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setRuleError(null);
    const bare = form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week";
    const amount = Number(form.threshold.replace(",", "."));
    if (!bare && (!Number.isFinite(amount) || amount <= 0)) {
      setRuleError("Podaj próg większy od zera.");
      return;
    }
    const rule =
      form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week"
        ? { type: form.kind }
        : form.kind === "streak" || form.kind === "sessions"
          ? { type: form.kind, count: amount }
          : form.kind === "sinclair"
            ? { type: form.kind, points: amount }
            : { type: form.kind, threshold: amount };
    try {
      await api(editing ? `/admin/achievements/${editing}` : "/admin/achievements", {
        method: editing ? "PATCH" : "POST",
        body: JSON.stringify({
          name: form.name,
          description: form.description,
          category: form.category,
          rule,
          active: true,
        }),
      });
      feedback.toast(editing ? "Zapisano osiągnięcie" : "Dodano osiągnięcie");
      setEditing(null);
      const data = await api<{ achievements: AchievementDef[] }>("/admin/achievements");
      setRows(data.achievements);
      setForm({ name: "", description: "", category: form.category, kind: form.kind, threshold: form.threshold });
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  async function remove(row: AchievementDef) {
    const ok = await feedback.confirm(`Zarchiwizować osiągnięcie „${row.name}”?`);
    if (!ok) return;
    try {
      await api(`/admin/achievements/${row.id}`, { method: "DELETE" });
      setRows((current) => current?.filter((item) => item.id !== row.id) ?? null);
      feedback.toast("Zarchiwizowano", () =>
        void api(`/admin/achievements/${row.id}/restore`, { method: "POST" }).then(async () => {
          const data = await api<{ achievements: AchievementDef[] }>("/admin/achievements");
          setRows(data.achievements);
        }),
      );
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  async function toggle(row: AchievementDef) {
    try {
      await api(`/admin/achievements/${row.id}`, {
        method: "PATCH",
        body: JSON.stringify({ active: !row.active }),
      });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, active: !item.active } : item)) ?? null);
      feedback.toast(row.active ? "Wyłączono osiągnięcie" : "Włączono osiągnięcie");
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.achievements} />
      <form onSubmit={create} className="grid max-w-xl gap-3">
        <Field label={t.name}>
          <input className={fieldClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
        </Field>
        <Field label={t.description}>
          <input className={fieldClass} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <Field label="Kategoria">
          <select className={fieldClass} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
            <option value="rekordy">Rekordy</option>
            <option value="regularnosc">Regularność</option>
            <option value="sinclair">Sinclair</option>
            <option value="poczatek">Pierwsze kroki</option>
          </select>
        </Field>
        <Field label="Warunek" error={ruleError}>
          <select className={fieldClass} value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value })}>
            <option value="snatch_kg">Rwanie, kg</option>
            <option value="clean_and_jerk_kg">Podrzut, kg</option>
            <option value="total_kg">Dwubój, kg</option>
            <option value="sinclair">Sinclair, punkty</option>
            <option value="streak">Seria obecności</option>
            <option value="sessions">Liczba treningów</option>
            <option value="first_session">Pierwszy trening</option>
            <option value="first_record">Pierwszy rekord</option>
            <option value="full_week">Pełny tydzień obecności</option>
          </select>
        </Field>
        {form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week" ? null : (
          <Field label="Próg">
            <input className={fieldClass} inputMode="decimal" value={form.threshold} onChange={(e) => setForm({ ...form, threshold: e.target.value })} />
          </Field>
        )}
        <Button type="submit">{editing ? t.save : t.add}</Button>
      </form>
      {rows.map((row) => (
        <Card key={row.id} className={row.active ? "" : "opacity-50"}>
          <p className="font-semibold">{row.name}</p>
          <p className="text-mute">{row.description}</p>
          <p className="mt-2 text-xs text-faint">
            {row.category} · {ruleLabel(row.rule)}
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <Button tone="line" onClick={() => void toggle(row)}>
              {row.active ? "Wyłącz" : "Włącz"}
            </Button>
            <Button
              tone="line"
              onClick={() => {
                setForm({
                  name: row.name,
                  description: row.description,
                  category: row.category,
                  kind: String((row.rule as { type?: string }).type ?? "snatch_kg"),
                  threshold: String(
                    (row.rule as { threshold?: number; count?: number; points?: number }).threshold ??
                      (row.rule as { count?: number }).count ??
                      (row.rule as { points?: number }).points ??
                      "",
                  ),
                });
                setEditing(row.id);
              }}
            >
              Edytuj
            </Button>
            <Button tone="danger" onClick={() => void remove(row)}>
              {t.archive}
            </Button>
          </div>
        </Card>
      ))}
    </div>
  );
}

export function SettingsScreen() {
  const feedback = useFeedback();
  const [values, setValues] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  useEffect(() => {
    api<Record<string, unknown>>("/admin/settings")
      .then(setValues)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function save(event: FormEvent) {
    event.preventDefault();
    if (!values) return;
    try {
      const next = await api<Record<string, unknown>>("/admin/settings", {
        method: "PATCH",
        body: JSON.stringify({ values }),
      });
      setValues(next);
      setInfo(t.saved);
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function download() {
    const token = readAccess();
    const response = await fetch(`${apiOrigin()}/api/v1/admin/export`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      credentials: "include",
    });
    const blob = await response.blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "slavsztanga-export.json";
    link.click();
    URL.revokeObjectURL(url);
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!values) return <Pending />;
  return (
    <>
    <form onSubmit={save} className="flex max-w-xl flex-col gap-4">
      <PageTitle title={t.settings} hint="Eksport zawiera konta, słownik i liczbę wpisów. Hasła nie są w pliku." />
      <p className="text-sm text-mute">Wersja platformy: <VersionTag /></p>
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label="Nazwa platformy">
        <input className={fieldClass} value={String(values.platform_name ?? "")} onChange={(e) => setValues({ ...values, platform_name: e.target.value })} />
      </Field>
      <Field label="Nazwa klubu">
        <input className={fieldClass} value={String(values.club_name ?? "")} onChange={(e) => setValues({ ...values, club_name: e.target.value })} />
      </Field>
      <Field label="Adres strony klubu">
        <input className={fieldClass} value={String(values.club_url ?? "")} onChange={(e) => setValues({ ...values, club_url: e.target.value })} />
      </Field>
      <Field label="Początek treningu">
        <input className={fieldClass} type="time" value={String(values.training_start ?? "15:00")} onChange={(e) => setValues({ ...values, training_start: e.target.value })} />
      </Field>
      <Field label="Koniec treningu">
        <input className={fieldClass} type="time" value={String(values.training_end ?? "18:00")} onChange={(e) => setValues({ ...values, training_end: e.target.value })} />
      </Field>
      <Field label={t.visibility}>
        <select className={fieldClass} value={String(values.default_plan_visibility ?? "today_and_tomorrow_after_18")} onChange={(e) => setValues({ ...values, default_plan_visibility: e.target.value })}>
          {Object.entries(visibilities).map(([key, label]) => (
            <option key={key} value={key}>{label}</option>
          ))}
        </select>
      </Field>
      <label className="flex min-h-11 items-center gap-2">
        <input
          type="checkbox"
          checked={Boolean(values.reminder_enabled)}
          onChange={(e) => setValues({ ...values, reminder_enabled: e.target.checked })}
        />
        {t.reminder}
      </label>
      <Field label="Godzina przypomnienia">
        <input className={fieldClass} type="time" value={`${String(values.reminder_hour ?? 20).padStart(2, "0")}:${String(values.reminder_minute ?? 0).padStart(2, "0")}`} onChange={(e) => {
          const [hour, minute] = e.target.value.split(":");
          setValues({ ...values, reminder_hour: Number(hour), reminder_minute: Number(minute) });
        }} />
      </Field>
      <div className="flex gap-3">
        <Button type="submit">{t.save}</Button>
        <Button tone="line" onClick={() => void download()}>
          {t.export}
        </Button>
      </div>
    </form>
    <ImportCatalog />
    </>
  );
}

function ImportCatalog() {
  const [csv, setCsv] = useState("");
  const [description, setDescription] = useState("Import słownika ćwiczeń");
  const [info, setInfo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setInfo(null);
    try {
      const result = await api<{ imported: number; description: string }>("/admin/import", {
        method: "POST",
        body: JSON.stringify({ csv, description }),
      });
      setInfo(`Dodano ${result.imported}. ${result.description}`);
      setCsv("");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <form onSubmit={send} className="mt-6 flex max-w-xl flex-col gap-3">
      <h2 className="text-lg font-extrabold">Import CSV</h2>
      <p className="text-sm text-mute">
        Każdy wiersz: nazwa,kategoria,boj. Kategorie to klucze słownika, na przykład rwanie albo akcesoria. Boj może być pusty. Istniejące nazwy zostają.
      </p>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label="Opis importu">
        <input className={fieldClass} value={description} onChange={(e) => setDescription(e.target.value)} />
      </Field>
      <Field label="CSV">
        <textarea className={`${fieldClass} min-h-28 py-3`} value={csv} onChange={(e) => setCsv(e.target.value)} placeholder={"nazwa,kategoria,boj\nCiągi rwaniowe,rwanie,snatch"} />
      </Field>
      <Button type="submit">Importuj</Button>
    </form>
  );
}

export function DevToolsScreen() {
  const [info, setInfo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function cleanup() {
    setError(null);
    try {
      const result = await api<{ plans: number; assignments: number; tags: number; achievements: number }>("/admin/cleanup-test", {
        method: "POST",
        body: "{}",
      });
      setInfo(`Zarchiwizowano plany: ${result.plans}, przypisania: ${result.assignments}, tagi: ${result.tags}, osiągnięcia: ${result.achievements}.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <div className="flex flex-col gap-6">
      <PageTitle title={t.devTools} hint="Narzędzia superadmina. Sprzątanie dotyczy tylko nazwanych wpisów z audytu TEST." />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <PushTest />
      <PlatformPanel />
      <Card>
        <h2 className="text-lg font-extrabold">Dane TEST z audytu</h2>
        <p className="mt-1 text-sm text-mute">
          Archiwizuje wyłącznie plany TEST Plan Audyt, jego kopię i TEST Retest Plan, tagi TEST-tag-audyt i TEST-tag-retest oraz osiągnięcie TEST.
        </p>
        <Button className="mt-4" tone="danger" onClick={() => void cleanup()}>
          Archiwizuj te wpisy
        </Button>
      </Card>
    </div>
  );
}

type PushTarget = {
  id: string;
  login: string;
  display_name: string;
  devices: number;
  athlete_devices?: number;
  trainer_devices?: number;
};

type PushResult = {
  fcm: boolean;
  devices: number;
  accepted: number;
  web_devices?: number;
  web_accepted?: number;
  failed: boolean;
  error?: string | null;
};

function pushErrorText(code?: string | null) {
  switch (code) {
    case "FCM_NOT_CONFIGURED":
      return "Serwer nie ma konfiguracji Firebase (FCM_PROJECT_ID, FCM_CLIENT_EMAIL, FCM_PRIVATE_KEY). Ustaw zmienne na serwerze i zrestartuj backend.";
    case "FCM_AUTH":
      return "Serwer nie mógł uwierzytelnić się w Firebase — sprawdź klucz konta usługi (FCM_CLIENT_EMAIL / FCM_PRIVATE_KEY).";
    case "SENDER_ID_MISMATCH":
      return "Projekt Firebase na serwerze nie pasuje do aplikacji Android (SENDER_ID_MISMATCH) — google-services.json i FCM_PROJECT_ID muszą być z tego samego projektu.";
    case "WEB_PUSH_NOT_CONFIGURED":
      return "Serwer nie ma kluczy VAPID (VAPID_PUBLIC_KEY / VAPID_PRIVATE_KEY). Wygeneruj je skryptem scripts/generate-vapid.mjs, ustaw w .env na serwerze i zrestartuj backend.";
    case "UNREGISTERED":
      return "Zarejestrowane tokeny były martwe i zostały usunięte. Otwórz aplikację na telefonie (zarejestruje się ponownie) i wyślij test jeszcze raz.";
    case "NOT_FOUND":
      return "Firebase zwrócił NOT_FOUND — najczęściej zły FCM_PROJECT_ID na serwerze. Tokeny telefonów zostały zachowane.";
    default:
      return code ? `Firebase odrzucił wysyłkę (${code}).` : null;
  }
}

function phoneCount(count: number) {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (count === 1) return "1 telefon";
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return `${count} telefony`;
  return `${count} telefonów`;
}

function PushTest() {
  const [targets, setTargets] = useState<PushTarget[] | null>(null);
  const [fcmConfigured, setFcmConfigured] = useState<boolean | null>(null);
  const [userId, setUserId] = useState("");
  const [app, setApp] = useState<"" | "athlete" | "trainer" | "web">("");
  const [title, setTitle] = useState("Test powiadomienia");
  const [text, setText] = useState("Wiadomość testowa ze SlavSztanga.");
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function loadTargets(keepSelection = false) {
    const data = await api<{ targets: PushTarget[]; fcm_configured?: boolean }>("/admin/devices");
    setTargets(data.targets);
    setFcmConfigured(data.fcm_configured ?? null);
    setUserId((current) =>
      keepSelection && data.targets.some((target) => target.id === current)
        ? current
        : data.targets[0]?.id ?? "",
    );
  }

  useEffect(() => {
    api<{ targets: PushTarget[]; fcm_configured?: boolean }>("/admin/devices")
      .then((data) => {
        setTargets(data.targets);
        setFcmConfigured(data.fcm_configured ?? null);
        setUserId(data.targets[0]?.id ?? "");
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function send(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setInfo(null);
    setPending(true);
    try {
      const result = await api<PushResult>("/admin/notifications/test", {
        method: "POST",
        body: JSON.stringify({ user_id: userId, title, body: text, app: app || null }),
      });
      const acceptedTotal = result.accepted + (result.web_accepted ?? 0);
      const devicesTotal = result.devices + (result.web_devices ?? 0);
      if (acceptedTotal < 1) {
        setError(
          pushErrorText(result.error) ??
            "Telefon nie przyjął powiadomienia. Otwórz aplikację Android, zezwól na powiadomienia i spróbuj ponownie.",
        );
      } else if (acceptedTotal < devicesTotal) {
        setInfo(`Wysłano na ${acceptedTotal} z ${devicesTotal} urządzeń (Android: ${result.accepted}, przeglądarka: ${result.web_accepted ?? 0}).`);
      } else {
        setInfo(`Wysłano na ${acceptedTotal} urządzeń (Android: ${result.accepted}, przeglądarka: ${result.web_accepted ?? 0}).`);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setPending(false);
      // Lista telefonów ma być świeża po wysyłce — martwe tokeny mogły
      // zostać usunięte, a stara lista pokazywała nieaktualną liczbę.
      loadTargets(true).catch(() => undefined);
    }
  }

  return (
    <Card>
      <h2 className="text-lg font-extrabold">Test powiadomienia na Androidzie</h2>
      <p className="mt-1 text-sm text-mute">
        Wiadomość trafia na telefony z aplikacją, zalogowane na wybrane konto. Telefon musi pozwolić na powiadomienia.
      </p>
      {fcmConfigured === false ? (
        <div className="mt-3"><Banner kind="error">{pushErrorText("FCM_NOT_CONFIGURED")}</Banner></div>
      ) : null}
      {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
      {info ? <div className="mt-3"><Banner kind="ok">{info}</Banner></div> : null}
      {targets === null && !error ? <div className="mt-4"><Pending /></div> : null}
      {targets && targets.length === 0 ? (
        <p className="mt-4 text-sm text-mute">Żaden telefon nie jest jeszcze zarejestrowany. Otwórz aplikację Android i zaloguj się.</p>
      ) : null}
      {targets && targets.length > 0 ? (
        <form onSubmit={send} className="mt-4 flex flex-col gap-4">
          <Field label="Konto">
            <select className={fieldClass} value={userId} onChange={(e) => setUserId(e.target.value)}>
              {targets.map((target) => (
                <option key={target.id} value={target.id}>
                  {target.display_name} ({target.login}) · {phoneCount(target.devices)} (zawodnik: {target.athlete_devices ?? 0}, trener: {target.trainer_devices ?? 0})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Aplikacja" hint="Push jest personalny: trafia tylko na urządzenia wybranego konta, opcjonalnie tylko do jednej aplikacji.">
            <select className={fieldClass} value={app} onChange={(e) => setApp(e.target.value as "" | "athlete" | "trainer" | "web")}>
              <option value="">Wszystkie urządzenia konta (Android + przeglądarka)</option>
              <option value="athlete">Tylko aplikacja zawodnika</option>
              <option value="trainer">Tylko aplikacja trenera</option>
              <option value="web">Tylko przeglądarka (Web Push)</option>
            </select>
          </Field>
          <Field label="Tytuł">
            <input className={fieldClass} value={title} maxLength={80} onChange={(e) => setTitle(e.target.value)} />
          </Field>
          <Field label="Treść">
            <textarea className={fieldClass} value={text} maxLength={500} rows={3} onChange={(e) => setText(e.target.value)} />
          </Field>
          <Button type="submit" disabled={pending || !userId}>
            {pending ? t.loading : "Wyślij test"}
          </Button>
        </form>
      ) : null}
    </Card>
  );
}

export function AuditScreen() {
  const [rows, setRows] = useState<AuditEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [action, setAction] = useState("");
  const [entity, setEntity] = useState("");
  const [more, setMore] = useState(true);
  useEffect(() => {
    api<{ entries: AuditEntry[] }>("/admin/audit?limit=100")
      .then((data) => {
        setRows(data.entries);
        setMore(data.entries.length >= 100);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  async function loadMore() {
    try {
      const data = await api<{ entries: AuditEntry[] }>(`/admin/audit?limit=100&offset=${rows?.length ?? 0}`);
      setRows((current) => [...(current ?? []), ...data.entries]);
      setMore(data.entries.length >= 100);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  const visible = rows.filter((row) => (action ? row.action === action : true) && (entity ? row.entity === entity : true));
  const actions = [...new Set(rows.map((row) => row.action))];
  const entities = [...new Set(rows.map((row) => row.entity))];
  return (
    <div>
      <PageTitle title={t.audit} />
      <div className="mb-4 grid max-w-xl gap-3 sm:grid-cols-2">
        <Field label="Zdarzenie">
          <select className={fieldClass} value={action} onChange={(e) => setAction(e.target.value)}>
            <option value="">Wszystkie</option>
            {actions.map((item) => (
              <option key={item} value={item}>{auditLabel(item)}</option>
            ))}
          </select>
        </Field>
        <Field label="Obiekt">
          <select className={fieldClass} value={entity} onChange={(e) => setEntity(e.target.value)}>
            <option value="">Wszystkie</option>
            {entities.map((item) => (
              <option key={item} value={item}>{entityLabel(item)}</option>
            ))}
          </select>
        </Field>
      </div>
      {visible.length === 0 ? (
        <Empty
          title={t.noResults}
          text="Żadne zdarzenie nie pasuje do wybranych filtrów."
          action="Wyczyść filtry"
          onAction={() => {
            setAction("");
            setEntity("");
          }}
        />
      ) : null}
      <div className="grid gap-2">
        {visible.map((row) => (
          <p key={row.id} className="text-mute">
            {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })} · {row.actor_login ?? "system"} ·{" "}
            {auditLabel(row.action)} · {entityLabel(row.entity)}
          </p>
        ))}
      </div>
      {more ? (
        <Button className="mt-4" tone="line" onClick={() => void loadMore()}>
          Pokaż starsze
        </Button>
      ) : null}
    </div>
  );
}

type SystemStatus = {
  version: string;
  environment: string;
  uptime_seconds: number;
  fcm_configured: boolean;
  web_push_configured: boolean;
  web_push_subscriptions: number;
  backup_report_configured: boolean;
  monitor_configured: boolean;
  open_crashes: number;
  backups: {
    status: string;
    destination: string;
    object_key: string;
    size_bytes: number;
    detail: string;
    created_at: string;
  }[];
};

type CrashRow = {
  id: string;
  app: string;
  app_version: string;
  version_code: number;
  platform: string;
  message: string;
  stack: string;
  occurrences: number;
  resolved: boolean;
  last_seen_at: string;
};

type LogRow = {
  id: string;
  level: string;
  target: string;
  message: string;
  created_at: string;
};

function formatUptime(seconds: number) {
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days} d ${hours} h`;
  if (hours > 0) return `${hours} h ${minutes} min`;
  return `${minutes} min`;
}

function formatWhen(iso: string) {
  return new Date(iso).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" });
}

/** Status platformy: uptime, Web Push, backupy, crashe i logi backendu. */
function PlatformPanel() {
  const [system, setSystem] = useState<SystemStatus | null>(null);
  const [crashes, setCrashes] = useState<CrashRow[] | null>(null);
  const [logs, setLogs] = useState<LogRow[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    try {
      const [sys, crashData, logData] = await Promise.all([
        api<SystemStatus>("/admin/system"),
        api<{ crashes: CrashRow[] }>("/admin/crashes?limit=50"),
        api<{ logs: LogRow[] }>("/admin/logs?limit=100"),
      ]);
      setSystem(sys);
      setCrashes(crashData.crashes);
      setLogs(logData.logs);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  useEffect(() => {
    let live = true;
    Promise.all([
      api<SystemStatus>("/admin/system"),
      api<{ crashes: CrashRow[] }>("/admin/crashes?limit=50"),
      api<{ logs: LogRow[] }>("/admin/logs?limit=100"),
    ])
      .then(([sys, crashData, logData]) => {
        if (!live) return;
        setSystem(sys);
        setCrashes(crashData.crashes);
        setLogs(logData.logs);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, []);

  async function toggleCrash(crash: CrashRow) {
    await api(`/admin/crashes/${crash.id}`, {
      method: "PATCH",
      body: JSON.stringify({ resolved: !crash.resolved }),
    }).catch(() => undefined);
    await load();
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!system) return <Pending />;
  const lastBackup = system.backups[0];
  return (
    <>
      <Card>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <h2 className="text-lg font-extrabold">Platforma</h2>
          <Button tone="ghost" onClick={() => void load()}>
            Odśwież
          </Button>
        </div>
        <dl className="mt-3 grid gap-2 text-sm sm:grid-cols-2">
          <div>Wersja backendu: <strong>{system.version}</strong> ({system.environment})</div>
          <div>Uptime: <strong>{formatUptime(system.uptime_seconds)}</strong></div>
          <div>Push Android (FCM): <strong>{system.fcm_configured ? "włączony" : "wyłączony"}</strong></div>
          <div>
            Web Push:{" "}
            <strong>
              {system.web_push_configured
                ? `włączony (${system.web_push_subscriptions} subskrypcji)`
                : "wyłączony — ustaw klucze VAPID w .env serwera"}
            </strong>
          </div>
          <div>
            Backup:{" "}
            <strong>
              {!system.backup_report_configured
                ? "raportowanie wyłączone (BACKUP_REPORT_TOKEN)"
                : lastBackup
                  ? `${lastBackup.status === "ok" ? "ostatni udany" : "ostatni NIEUDANY"} ${formatWhen(lastBackup.created_at)}`
                  : "brak raportów ze skryptu backupu"}
            </strong>
          </div>
          <div>Monitoring zewnętrzny: <strong>{system.monitor_configured ? "skonfigurowany" : "nieskonfigurowany (MONITOR_TOKEN)"}</strong></div>
          <div>Otwarte crashe: <strong>{system.open_crashes}</strong></div>
        </dl>
        {system.backups.length > 0 ? (
          <ul className="mt-3 grid gap-1 text-xs text-mute">
            {system.backups.slice(0, 5).map((backup, index) => (
              <li key={`${backup.created_at}-${index}`}>
                {formatWhen(backup.created_at)} · {backup.status === "ok" ? "OK" : "BŁĄD"} ·{" "}
                {backup.object_key || backup.detail || backup.destination}
                {backup.size_bytes > 0 ? ` · ${(backup.size_bytes / 1024 / 1024).toFixed(1)} MB` : ""}
              </li>
            ))}
          </ul>
        ) : null}
      </Card>

      <Card>
        <h2 className="text-lg font-extrabold">Błędy aplikacji (crash reporting)</h2>
        {crashes && crashes.length === 0 ? (
          <p className="mt-2 text-sm text-mute">Brak zgłoszonych błędów. Aplikacje wysyłają raport automatycznie po awarii.</p>
        ) : null}
        <div className="mt-3 grid gap-3">
          {(crashes ?? []).map((crash) => (
            <article key={crash.id} className="rounded-xl border border-line p-3">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <p className="min-w-0 text-sm font-bold break-words">
                  {crash.app === "trainer" ? "Trener" : crash.app === "web" ? "Web" : "Zawodnik"}{" "}
                  {crash.app_version} (kod {crash.version_code}) · {crash.message}
                </p>
                <Button tone="line" onClick={() => void toggleCrash(crash)}>
                  {crash.resolved ? "Otwórz ponownie" : "Oznacz jako rozwiązany"}
                </Button>
              </div>
              <p className="mt-1 text-xs text-mute">
                {crash.occurrences}× · ostatnio {formatWhen(crash.last_seen_at)}
                {crash.platform ? ` · ${crash.platform}` : ""}
                {crash.resolved ? " · rozwiązany" : ""}
              </p>
              {crash.stack ? (
                <details className="mt-2">
                  <summary className="cursor-pointer text-xs font-semibold text-accent-text">Stack trace</summary>
                  <pre className="mt-2 max-h-64 overflow-auto rounded-lg bg-black/30 p-3 text-[11px] whitespace-pre-wrap break-words">
                    {crash.stack}
                  </pre>
                </details>
              ) : null}
            </article>
          ))}
        </div>
      </Card>

      <Card>
        <h2 className="text-lg font-extrabold">Logi backendu</h2>
        <p className="mt-1 text-sm text-mute">Starty, błędy API, backupy, crashe i alerty uptime (30 dni).</p>
        <ul className="mt-3 grid max-h-96 gap-1 overflow-auto text-xs">
          {(logs ?? []).map((log) => (
            <li key={log.id} className="flex flex-wrap gap-x-2">
              <span className="text-faint">{formatWhen(log.created_at)}</span>
              <span className={log.level === "error" ? "font-bold text-danger" : log.level === "warn" ? "font-bold" : "text-mute"}>
                {log.level.toUpperCase()}
              </span>
              <span className="text-mute">[{log.target}]</span>
              <span className="min-w-0 break-words">{log.message}</span>
            </li>
          ))}
        </ul>
        {logs && logs.length === 0 ? <p className="mt-2 text-sm text-mute">Brak wpisów.</p> : null}
      </Card>
    </>
  );
}
