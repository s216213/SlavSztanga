"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { AchievementsScreen } from "@/components/journal";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { t, visibilities } from "@/lib/i18n/pl";
import type { Athlete, DashAthlete, Group } from "@/lib/types";

export function DashboardScreen() {
  const [date, setDate] = useState(todayIso());
  const [rows, setRows] = useState<DashAthlete[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    api<{ athletes: DashAthlete[] }>(`/dashboard?date=${date}`)
      .then((data) => {
        if (live) setRows(data.athletes);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [date]);

  return (
    <div>
      <PageTitle title={t.dashboard} hint="Poniedziałek, środa, piątek · 15:00–18:00" />
      <Field label={t.date}>
        <input className={fieldClass} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
      </Field>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {!rows ? <Pending /> : null}
      <div className="mt-5 grid gap-3">
        {rows?.length === 0 ? <Empty /> : null}
        {rows?.map((row) => (
          <Link key={row.athlete_id} href={`/athletes/${row.athlete_id}`} className="rounded-3xl border border-line bg-card p-5">
            <p className="text-xl font-semibold">{row.display_name}</p>
            <p className="text-mute">
              {row.has_plan ? t.hasPlan : t.noPlan}
              {" · "}
              {row.logged ? t.logged : t.noLog}
              {" · "}
              {row.present == null ? t.unmarked : row.present ? t.present : t.absent}
              {row.wellbeing ? ` · ${row.wellbeing}/5` : ""}
            </p>
          </Link>
        ))}
      </div>
    </div>
  );
}

export function AthletesScreen() {
  const [rows, setRows] = useState<Athlete[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Athlete[]>("/athletes")
      .then(setRows)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div>
      <div className="mb-6 flex items-center justify-between gap-3">
        <PageTitle title={t.athletes} />
        <Link href="/athletes/new" className="rounded-2xl bg-accent px-4 py-3 text-white">
          {t.newAthlete}
        </Link>
      </div>
      <div className="grid gap-3">
        {rows.map((row) => (
          <Link key={row.user_id} href={`/athletes/${row.user_id}`} className="rounded-3xl border border-line bg-card p-5">
            <p className="text-xl font-semibold">{row.display_name}</p>
            <p className="text-mute">
              {row.login}
              {row.group_name ? ` · ${row.group_name}` : ""}
              {row.weight_category ? ` · ${row.weight_category} kg` : ""}
            </p>
          </Link>
        ))}
      </div>
    </div>
  );
}

export function NewAthleteScreen() {
  const router = useRouter();
  const [groups, setGroups] = useState<Group[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<string | null>(null);
  const [form, setForm] = useState({
    login: "",
    display_name: "",
    sex: "male",
    weight_category: "",
    group_id: "",
    plan_visibility: "today_and_tomorrow_after_18",
  });

  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      const created = await api<{ temporary_password: string; user: { id: string } }>("/athletes", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          weight_category: form.weight_category || null,
          group_id: form.group_id || null,
        }),
      });
      setPassword(created.temporary_password);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <form onSubmit={onSubmit} className="flex max-w-xl flex-col gap-4">
      <PageTitle title={t.newAthlete} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword}: {password}
        </Banner>
      ) : null}
      <Field label={t.login}>
        <input className={fieldClass} value={form.login} onChange={(e) => setForm({ ...form, login: e.target.value })} />
      </Field>
      <Field label={t.displayName}>
        <input className={fieldClass} value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} />
      </Field>
      <Field label={t.sex}>
        <select className={fieldClass} value={form.sex} onChange={(e) => setForm({ ...form, sex: e.target.value })}>
          <option value="male">{t.male}</option>
          <option value="female">{t.female}</option>
        </select>
      </Field>
      <Field label={t.weightClass}>
        <input className={fieldClass} value={form.weight_category} onChange={(e) => setForm({ ...form, weight_category: e.target.value })} />
      </Field>
      <Field label={t.group}>
        <select className={fieldClass} value={form.group_id} onChange={(e) => setForm({ ...form, group_id: e.target.value })}>
          <option value="">—</option>
          {groups.map((group) => (
            <option key={group.id} value={group.id}>
              {group.name}
            </option>
          ))}
        </select>
      </Field>
      <Field label={t.visibility}>
        <select className={fieldClass} value={form.plan_visibility} onChange={(e) => setForm({ ...form, plan_visibility: e.target.value })}>
          {Object.entries(visibilities).map(([key, label]) => (
            <option key={key} value={key}>
              {label}
            </option>
          ))}
        </select>
      </Field>
      <div className="flex gap-3">
        <Button type="submit">{t.save}</Button>
        <Button tone="line" onClick={() => router.push("/athletes")}>
          {t.athletes}
        </Button>
      </div>
    </form>
  );
}

export function AthleteScreen({ id }: { id: string }) {
  const [athlete, setAthlete] = useState<Athlete | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<string | null>(null);
  const [visibility, setVisibility] = useState("today_and_tomorrow_after_18");

  useEffect(() => {
    api<Athlete>(`/athletes/${id}`)
      .then((row) => {
        setAthlete(row);
        setVisibility(row.plan_visibility);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id]);

  async function save() {
    const row = await api<Athlete>(`/athletes/${id}`, {
      method: "PATCH",
      body: JSON.stringify({ plan_visibility: visibility }),
    });
    setAthlete(row);
  }

  async function reset() {
    const result = await api<{ temporary_password: string }>(`/athletes/${id}/reset-password`, { method: "POST" });
    setPassword(result.temporary_password);
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!athlete) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={athlete.display_name} hint={athlete.login} />
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword}: {password}
        </Banner>
      ) : null}
      <Card>
        <Field label={t.visibility}>
          <select className={fieldClass} value={visibility} onChange={(e) => setVisibility(e.target.value)}>
            {Object.entries(visibilities).map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
        </Field>
        <div className="mt-4 flex gap-3">
          <Button onClick={() => void save()}>{t.save}</Button>
          <Button tone="line" onClick={() => void reset()}>
            {t.resetPassword}
          </Button>
        </div>
      </Card>
      <Link href={`/history?athlete=${id}`} className="text-mute">
        {t.history}
      </Link>
      <AchievementsScreen athleteId={id} />
    </div>
  );
}

type Mark = { athlete_id: string; display_name: string; present: boolean | null };

export function AttendanceScreen() {
  const [date, setDate] = useState(todayIso());
  const [marks, setMarks] = useState<Mark[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  useEffect(() => {
    api<{ marks: Mark[] }>(`/attendance?date=${date}`)
      .then((data) => setMarks(data.marks))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [date]);

  async function save() {
    if (!marks) return;
    await api("/attendance", {
      method: "PUT",
      body: JSON.stringify({
        date,
        marks: marks
          .filter((mark) => mark.present != null)
          .map((mark) => ({ athlete_id: mark.athlete_id, present: mark.present })),
      }),
    });
    setInfo(t.saved);
  }

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.attendance} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label={t.date}>
        <input className={fieldClass} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
      </Field>
      {!marks ? <Pending /> : null}
      {marks?.map((mark) => (
        <Card key={mark.athlete_id}>
          <p className="mb-3 text-lg font-semibold">{mark.display_name}</p>
          <div className="flex gap-2">
            <Button tone={mark.present === true ? "accent" : "line"} onClick={() => setMarks((rows) => rows?.map((row) => (row.athlete_id === mark.athlete_id ? { ...row, present: true } : row)) ?? null)}>
              {t.present}
            </Button>
            <Button tone={mark.present === false ? "accent" : "line"} onClick={() => setMarks((rows) => rows?.map((row) => (row.athlete_id === mark.athlete_id ? { ...row, present: false } : row)) ?? null)}>
              {t.absent}
            </Button>
          </div>
        </Card>
      ))}
      <Button onClick={() => void save()}>{t.save}</Button>
    </div>
  );
}
