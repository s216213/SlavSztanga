"use client";

import { FormEvent, useEffect, useState } from "react";
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api, apiOrigin } from "@/lib/api";
import { readAccess } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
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
  const [users, setUsers] = useState<User[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<string | null>(null);
  const [form, setForm] = useState({ login: "", display_name: "", role: "coach", sex: "male" });

  function reload() {
    return api<{ users: User[] }>("/admin/users").then((data) => setUsers(data.users));
  }
  useEffect(() => {
    reload().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    const created = await api<{ temporary_password: string }>("/admin/users", {
      method: "POST",
        body: JSON.stringify({
          ...form,
          has_athlete_profile: form.role === "athlete" || form.role === "superadmin",
        }),
    });
    setPassword(created.temporary_password);
    await reload();
  }

  async function setRole(id: string, role: string) {
    await api(`/admin/users/${id}`, { method: "PATCH", body: JSON.stringify({ role }) });
    await reload();
  }

  async function block(id: string, blocked: boolean) {
    await api(`/admin/users/${id}/block`, { method: "POST", body: JSON.stringify({ blocked }) });
    await reload();
  }

  async function reset(id: string) {
    const result = await api<{ temporary_password: string }>(`/admin/users/${id}/reset-password`, { method: "POST" });
    setPassword(result.temporary_password);
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!users) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.users} />
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword}: {password}
        </Banner>
      ) : null}
      <form onSubmit={create} className="grid gap-3 rounded-3xl border border-line bg-card p-5">
        <Field label={t.login}>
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
      {users.map((user) => (
        <Card key={user.id}>
          <p className="text-lg font-semibold">
            {user.display_name} <span className="text-mute">{user.login}</span>
          </p>
          <p className="text-mute">{user.blocked ? "Zablokowane" : user.role}</p>
          <div className="mt-3 flex flex-wrap gap-2">
            <select className={fieldClass} value={user.role} onChange={(e) => void setRole(user.id, e.target.value)}>
              <option value="athlete">{t.athlete}</option>
              <option value="coach">{t.coach}</option>
              <option value="superadmin">{t.modeAdmin}</option>
            </select>
            <Button tone="line" onClick={() => void block(user.id, !user.blocked)}>
              {user.blocked ? t.unblock : t.block}
            </Button>
            <Button tone="line" onClick={() => void reset(user.id)}>
              {t.resetPassword}
            </Button>
          </div>
        </Card>
      ))}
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
  const textKeys = ["platform_name", "club_name", "club_url", "training_start", "training_end", "default_plan_visibility"];
  return (
    <form onSubmit={save} className="flex flex-col gap-4">
      <PageTitle title={t.settings} />
      {info ? <Banner kind="ok">{info}</Banner> : null}
      {textKeys.map((key) => (
        <Field key={key} label={key}>
          <input
            className={fieldClass}
            value={String(values[key] ?? "")}
            onChange={(e) => setValues({ ...values, [key]: e.target.value })}
          />
        </Field>
      ))}
      <label className="flex items-center gap-2">
        <input
          type="checkbox"
          checked={Boolean(values.reminder_enabled)}
          onChange={(e) => setValues({ ...values, reminder_enabled: e.target.checked })}
        />
        {t.reminder}
      </label>
      <Field label={t.hour}>
        <input
          className={fieldClass}
          inputMode="numeric"
          value={String(values.reminder_hour ?? 20)}
          onChange={(e) => setValues({ ...values, reminder_hour: Number(e.target.value) })}
        />
      </Field>
      <Field label={t.minute}>
        <input
          className={fieldClass}
          inputMode="numeric"
          value={String(values.reminder_minute ?? 0)}
          onChange={(e) => setValues({ ...values, reminder_minute: Number(e.target.value) })}
        />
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
            {row.created_at} · {row.actor_login ?? "—"} · {row.action} · {row.entity}
          </p>
        ))}
      </div>
    </div>
  );
}
