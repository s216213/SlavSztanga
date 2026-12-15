"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { AchievementsScreen } from "@/components/journal";
import { Badge, Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending, Stat, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { t, visibilities } from "@/lib/i18n/pl";
import { weightCategories } from "@/lib/numbers";
import { writeView } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Athlete, DashAthlete, Group } from "@/lib/types";

export function DashboardScreen() {
  const session = useSession();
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

  const greeting = session.user?.display_name ? `Dzień dobry, ${session.user.display_name}` : t.dashboard;
  const when = new Date(`${date}T12:00:00`).toLocaleDateString("pl-PL", {
    weekday: "long",
    day: "numeric",
    month: "long",
  });
  const withPlan = rows?.filter((row) => row.has_plan).length ?? 0;
  const present = rows?.filter((row) => row.present).length ?? 0;
  const logged = rows?.filter((row) => row.logged).length ?? 0;

  return (
    <div>
      <PageTitle title={greeting} hint={when} />
      <div className="mb-5 max-w-xs">
        <Field label={t.date}>
          <input className={fieldClass} type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        </Field>
      </div>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {!rows ? <Pending /> : null}
      {rows ? (
        <div className="mb-5 grid gap-3 sm:grid-cols-3">
          <Stat label={t.hasPlan} value={withPlan} href="/plans" action={t.plans} />
          <Stat label={t.present} value={present} href="/attendance" action={t.attendance} />
          <Stat label={t.logged} value={logged} href="/history" action={t.history} />
        </div>
      ) : null}
      <h2 className="mb-3 text-base font-bold">Plany na dziś</h2>
      <div className="grid gap-3">
        {rows?.length === 0 ? <Empty title={t.noTraining} text="Na ten dzień nie ma przypisanego treningu." /> : null}
        {rows?.map((row) => (
          <Link key={row.athlete_id} href={`/athletes/${row.athlete_id}`} className="flex items-center gap-3 rounded-2xl border border-line bg-card p-5">
            <Initials name={row.display_name} />
            <div>
              <p className="text-base font-semibold">{row.display_name}</p>
              <p className="text-sm text-mute">
                {row.has_plan ? t.hasPlan : t.noPlan}
                {" · "}
                {row.logged ? t.logged : t.noLog}
                {" · "}
                {row.present == null ? t.unmarked : row.present ? t.present : t.absent}
                {row.wellbeing ? ` · ${row.wellbeing}/5` : ""}
              </p>
            </div>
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
      <PageTitle
        title={t.athletes}
        action={
          <Link href="/athletes/new" className="inline-flex min-h-11 items-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent">
            {t.newAthlete}
          </Link>
        }
      />
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {rows.map((row) => (
          <Link key={row.user_id} href={`/athletes/${row.user_id}`} className="flex items-center gap-3 rounded-2xl border border-line bg-card p-5">
            <Initials name={row.display_name} />
            <div>
            <p className="text-base font-semibold">{row.display_name}</p>
            <p className="text-sm text-mute">
              {row.login}
              {row.group_name ? ` · ${row.group_name}` : ""}
              {row.weight_category ? ` · ${row.weight_category} kg` : ""}
            </p>
            </div>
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
        <select className={fieldClass} value={form.weight_category} onChange={(e) => setForm({ ...form, weight_category: e.target.value })}>
          <option value="">Wybierz</option>
          {weightCategories.map((category) => (
            <option key={category} value={category}>
              {category} kg
            </option>
          ))}
        </select>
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
  const router = useRouter();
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
        <div className="mt-4 flex flex-wrap gap-3">
          <Button onClick={() => void save()}>{t.save}</Button>
          <Button tone="line" onClick={() => void reset()}>
            {t.resetPassword}
          </Button>
          <Button
            tone="line"
            onClick={() => {
              writeView(id);
              router.push("/today");
            }}
          >
            {t.preview}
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

type Mark = {
  athlete_id: string;
  display_name: string;
  present: boolean | null;
  late?: boolean;
  excused?: boolean;
  note?: string;
  training_day?: boolean;
};

type AttendanceStatus = "present" | "late" | "absent" | "excused";

function statusOf(mark: Mark): AttendanceStatus | null {
  if (mark.present == null) return null;
  if (mark.present && mark.late) return "late";
  if (mark.present) return "present";
  if (mark.excused) return "excused";
  return "absent";
}

export function AttendanceScreen() {
  const [date, setDate] = useState(todayIso());
  const [marks, setMarks] = useState<Mark[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  useEffect(() => {
    let live = true;
    api<{ marks: Mark[] }>(`/attendance?date=${date}`)
      .then((data) => {
        if (live) setMarks(data.marks);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [date]);

  function setStatus(id: string, status: AttendanceStatus) {
    setMarks(
      (rows) =>
        rows?.map((row) => {
          if (row.athlete_id !== id) return row;
          if (status === "present") return { ...row, present: true, late: false, excused: false };
          if (status === "late") return { ...row, present: true, late: true, excused: false };
          if (status === "excused") return { ...row, present: false, late: false, excused: true };
          return { ...row, present: false, late: false, excused: false };
        }) ?? null,
    );
  }

  async function save() {
    if (!marks) return;
    setError(null);
    try {
      await api("/attendance", {
        method: "PUT",
        body: JSON.stringify({
          date,
          marks: marks
            .filter((mark) => mark.present != null)
            .map((mark) => ({
              athlete_id: mark.athlete_id,
              present: mark.present,
              late: Boolean(mark.late),
              excused: Boolean(mark.excused),
              note: mark.note ?? "",
            })),
        }),
      });
      setInfo(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  const counts = {
    present: marks?.filter((mark) => statusOf(mark) === "present").length ?? 0,
    late: marks?.filter((mark) => statusOf(mark) === "late").length ?? 0,
    absent: marks?.filter((mark) => statusOf(mark) === "absent").length ?? 0,
    excused: marks?.filter((mark) => statusOf(mark) === "excused").length ?? 0,
  };

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.attendance} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label={t.date}>
        <input
          className={fieldClass}
          type="date"
          value={date}
          onChange={(e) => {
            setDate(e.target.value);
            setMarks(null);
            setInfo(null);
          }}
        />
      </Field>
      {marks ? (
        <div className="flex flex-wrap gap-2">
          <Badge tone="good">{t.present}: {counts.present}</Badge>
          <Badge tone="warn">{t.late}: {counts.late}</Badge>
          <Badge tone="danger">{t.absent}: {counts.absent}</Badge>
          <Badge tone="info">{t.excused}: {counts.excused}</Badge>
        </div>
      ) : (
        <Pending />
      )}
      {marks?.length === 0 ? <Empty title={t.noTraining} text="Na ten dzień nie ma zawodników do odhaczenia." /> : null}
      {marks?.map((mark) => {
        const status = statusOf(mark);
        return (
          <Card key={mark.athlete_id}>
            <div className="mb-3 flex flex-wrap items-center gap-2">
              <Initials name={mark.display_name} />
              <div>
                <p className="text-lg font-semibold">{mark.display_name}</p>
                {mark.training_day === false ? <p className="text-sm text-mute">{t.noTraining}</p> : null}
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button tone={status === "present" ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "present")}>
                {t.present}
              </Button>
              <Button tone={status === "late" ? "accent" : "line"} onClick={() => setStatus(mark.athlete_id, "late")}>
                {t.late}
              </Button>
              <Button tone={status === "absent" ? "danger" : "line"} onClick={() => setStatus(mark.athlete_id, "absent")}>
                {t.absent}
              </Button>
              <Button tone={status === "excused" ? "line" : "ghost"} onClick={() => setStatus(mark.athlete_id, "excused")}>
                {t.excused}
              </Button>
            </div>
          </Card>
        );
      })}
      <Button onClick={() => void save()}>{t.save}</Button>
    </div>
  );
}
