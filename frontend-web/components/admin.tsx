"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Card, Field, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import { useSession } from "@/lib/session";
import { api, apiOrigin } from "@/lib/api";
import { readAccess } from "@/lib/api";
import { t, visibilities } from "@/lib/i18n/pl";
import type { User } from "@/lib/types";

type Stats = { users: number; athletes: number; logs: number; exercises: number };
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
    archive: "Archiwizacja",
    restore: "Przywrócenie",
    block: "Blokada",
    unblock: "Odblokowanie",
    reset_password: "Reset hasła",
  };
  return labels[action] ?? action;
}

function entityLabel(entity: string) {
  const labels: Record<string, string> = {
    user: "konto",
    exercise: "ćwiczenie",
    achievement: "osiągnięcie",
    settings: "ustawienia",
    tag: "tag",
  };
  return labels[entity] ?? entity;
}

function modesLabel(role: string) {
  if (role === "coach") return t.coach;
  if (role === "athlete") return t.athlete;
  if (role === "superadmin") return t.modeAdmin;
  return role;
}

export function AdminHome() {
  const [stats, setStats] = useState<Stats | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Stats>("/admin/stats")
      .then(setStats)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!stats) return <Pending />;
  const cards = [
    [t.users, stats.users],
    [t.athletes, stats.athletes],
    ["Wpisy", stats.logs],
    [t.dictionary, stats.exercises],
  ] as const;
  return (
    <div>
      <PageTitle title={t.admin} />
      <div className="grid gap-3 sm:grid-cols-2">
        {cards.map(([label, value]) => (
          <Card key={label}>
            <p className="text-mute">{label}</p>
            <p className="text-4xl font-semibold">{value}</p>
          </Card>
        ))}
      </div>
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
  const [form, setForm] = useState({ login: "", display_name: "", role: "coach", sex: "male" });

  function reload(nextQuery = query) {
    const params = new URLSearchParams();
    if (nextQuery.trim()) params.set("q", nextQuery.trim());
    return api<{ users: User[] }>(`/admin/users?${params}`).then((data) => setUsers(data.users));
  }
  useEffect(() => {
    api<{ users: User[] }>("/admin/users")
      .then((data) => setUsers(data.users))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!form.login.trim() || !form.display_name.trim()) {
      setFieldError("Uzupełnij login i imię. Pusty formularz nie zostanie zapisany.");
      return;
    }
    setFieldError(null);
    try {
      const created = await api<{ temporary_password: string; user: User }>("/admin/users", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          has_athlete_profile: form.role === "athlete" || form.role === "superadmin",
        }),
      });
      setPassword({ login: created.user?.login ?? form.login, value: created.temporary_password });
      setForm({ login: "", display_name: "", role: "coach", sex: "male" });
      feedback.toast("Konto utworzone");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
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
    await api(`/admin/users/${user.id}/archive`, { method: "POST" });
    feedback.toast(t.removed, () => void api(`/admin/users/${user.id}/restore`, { method: "POST" }).then(() => reload()));
    await reload();
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!users) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.users} />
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
      {fieldError ? <Banner kind="error">{fieldError}</Banner> : null}
      <form onSubmit={create} className="grid gap-3 rounded-2xl border border-line bg-card p-5">
        <Field label={t.login} error={fieldError && !form.login.trim() ? "Podaj login" : null}>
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
        <Button type="submit">{t.add}</Button>
      </form>
      <Field label={t.search}>
        <input className={fieldClass} value={query} onChange={(e) => setQuery(e.target.value)} onBlur={() => void reload()} />
      </Field>
      {users.map((user) => {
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
              className={fieldClass}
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
            <Button tone="danger" disabled={mine} onClick={() => void archive(user)}>
              {t.archive}
            </Button>
          </div>
        </Card>
        );
      })}
    </div>
  );
}

export function AchievementAdmin() {
  const [rows, setRows] = useState<AchievementDef[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [form, setForm] = useState({
    name: "",
    description: "",
    category: "rekordy",
    rule: '{"type":"snatch_kg","threshold":110}',
  });
  useEffect(() => {
    api<{ achievements: AchievementDef[] }>("/admin/achievements")
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    await api("/admin/achievements", {
      method: "POST",
      body: JSON.stringify({
        name: form.name,
        description: form.description,
        category: form.category,
        rule: JSON.parse(form.rule) as unknown,
        active: true,
      }),
    });
    const data = await api<{ achievements: AchievementDef[] }>("/admin/achievements");
    setRows(data.achievements);
  }

  async function toggle(row: AchievementDef) {
    await api(`/admin/achievements/${row.id}`, {
      method: "PATCH",
      body: JSON.stringify({ active: !row.active }),
    });
    setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, active: !item.active } : item)) ?? null);
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.achievements} />
      <form onSubmit={create} className="grid gap-3">
        <Field label={t.name}>
          <input className={fieldClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
        </Field>
        <Field label={t.description}>
          <input className={fieldClass} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <Field label="Reguła JSON">
          <textarea className={`${fieldClass} min-h-24 py-3`} value={form.rule} onChange={(e) => setForm({ ...form, rule: e.target.value })} />
        </Field>
        <Button type="submit">{t.add}</Button>
      </form>
      {rows.map((row) => (
        <Card key={row.id} className={row.active ? "" : "opacity-50"}>
          <p className="font-semibold">{row.name}</p>
          <p className="text-mute">{row.description}</p>
          <pre className="mt-2 overflow-auto text-xs text-mute">{JSON.stringify(row.rule)}</pre>
          <Button tone="line" onClick={() => void toggle(row)}>
            {row.active ? "Wyłącz" : "Włącz"}
          </Button>
        </Card>
      ))}
    </div>
  );
}

export function SettingsScreen() {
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
    const next = await api<Record<string, unknown>>("/admin/settings", {
      method: "PATCH",
      body: JSON.stringify({ values }),
    });
    setValues(next);
    setInfo(t.saved);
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
    <form onSubmit={save} className="flex flex-col gap-4">
      <PageTitle title={t.settings} hint="Eksport zawiera konta, słownik i liczbę wpisów. Hasła nie są w pliku." />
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
  );
}

export function AuditScreen() {
  const [rows, setRows] = useState<AuditEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ entries: AuditEntry[] }>("/admin/audit")
      .then((data) => setRows(data.entries))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div>
      <PageTitle title={t.audit} />
      <div className="grid gap-2">
        {rows.map((row) => (
          <p key={row.id} className="text-mute">
            {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })} · {row.actor_login ?? "system"} ·{" "}
            {auditLabel(row.action)} · {entityLabel(row.entity)}
          </p>
        ))}
      </div>
    </div>
  );
}
