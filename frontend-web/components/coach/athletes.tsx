"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { PremiumDatePicker } from "@/components/date-picker";
import { Banner, Button, Empty, Field, Icon, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { GroupPicker } from "@/components/group-picker";
import { Modal } from "@/components/modal";
import { useSession } from "@/lib/session";
import { athleteGroupsLabel } from "@/lib/groups";
import { useApi } from "@/lib/use-api";
import { t, visibilities } from "@/lib/i18n/pl";
import { ageGroupFor, ageGroupLabels, categoriesFor } from "@/lib/numbers";
import type { Athlete, Group } from "@/lib/types";

export function AthletesScreen() {
  const session = useSession();
  const { data: rows, error, loading } = useApi<Athlete[]>("/athletes");
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<"mine" | "club" | "no-record">("mine");
  const [showNew, setShowNew] = useState(false);
  const [classifiedIds, setClassifiedIds] = useState<Set<string> | null>(null);
  useEffect(() => {
    api<{ rows: { athlete_id: string; sinclair: number | null }[] }>("/ranking")
      .then((data) => setClassifiedIds(new Set(data.rows.filter((row) => row.sinclair != null).map((row) => row.athlete_id))))
      .catch(() => setClassifiedIds(new Set()));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (loading && !rows) return <Pending />;
  if (!rows) return <Pending />;
  const needle = query.trim().toLowerCase();
  const myId = session.user?.id;
  const isSuperadmin = session.user?.role === "superadmin";
  const visibleRows = rows.filter((row) => isSuperadmin || !row.hidden);
  const filtered = visibleRows.filter((row) =>
    filter === "mine" ? row.coach_id === myId
    : filter === "no-record" ? classifiedIds != null && !classifiedIds.has(row.user_id)
    : true,
  );
  const visible = needle
    ? filtered.filter((row) =>
        [row.display_name, row.login, athleteGroupsLabel(row), row.club_name ?? ""]
          .join(" ")
          .toLowerCase()
          .includes(needle),
      )
    : filtered;
  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-3xl font-semibold tracking-tight">{t.athletes}</h1>
          <p className="mt-1 text-sm text-mute">{visibleRows.length} pod Twoją opieką</p>
        </div>
        <Button onClick={() => setShowNew(true)}>
          <Icon name="plus" /> {t.newAthlete}
        </Button>
      </div>
      <div className="flex flex-wrap gap-2" role="group" aria-label="Filtr zawodników">
        {([["mine", "Moi"], ["club", "Cały klub"], ["no-record", "Bez rekordu"]] as const).map(([key, label]) => (
          <button
            key={key}
            type="button"
            aria-pressed={filter === key}
            onClick={() => setFilter(key)}
            className={`min-h-12 rounded-full px-5 text-sm font-bold transition-colors duration-200 ${filter === key ? "bg-accent text-on-accent" : "border border-line bg-card text-mute hover:text-paper"}`}
          >
            {label}
          </button>
        ))}
      </div>
      <div className="max-w-md">
        <Field label="Szukaj zawodnika">
          <input className={fieldClass} value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Nazwisko, login, grupa…" />
        </Field>
      </div>
      {visible.length === 0 ? (
        <Empty
          title={visibleRows.length === 0 ? "Brak zawodników" : "Nikt nie pasuje do wyszukiwania"}
          text={visibleRows.length === 0 ? "Dodaj pierwszego zawodnika, aby rozpisywać mu plany." : "Zmień frazę — szukamy po nazwisku, loginie, grupie i klubie."}
          action={visibleRows.length === 0 ? undefined : "Wyczyść wyszukiwanie"}
          onAction={visibleRows.length === 0 ? undefined : () => setQuery("")}
        />
      ) : (
        <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
          {visible.map((row) => (
            <Link key={row.user_id} href={athleteHref(row.slug, row.user_id)}
              className="app-card group flex min-h-16 items-center gap-3 rounded-2xl border border-line bg-card px-4 py-3 transition hover:border-[var(--line-strong)]">
              <Initials name={row.display_name} />
              <span className="min-w-0 flex-1">
                <span className="flex items-center gap-2">
                  <span aria-hidden className={`status-dot h-2.5 w-2.5 shrink-0 rounded-full ${row.hidden ? "bg-faint text-faint" : "bg-good text-good"}`} />
                  <span className="truncate font-semibold">{row.display_name}</span>
                </span>
                <span className="mt-0.5 block truncate text-sm text-mute">
                  {[athleteGroupsLabel(row) || null, row.weight_category ? `kat. ${row.weight_category} kg` : null, row.club_name].filter(Boolean).join(" · ") || `@${row.login}`}
                </span>
              </span>
              <span aria-hidden className="shrink-0 text-faint group-hover:text-accent-text"><Icon name="arrowRight" /></span>
            </Link>
          ))}
        </div>
      )}
      <Modal open={showNew} onClose={() => setShowNew(false)} title={t.newAthlete}>
        <NewAthleteScreen embedded onDone={() => setShowNew(false)} />
      </Modal>
    </div>
  );
}

export function NewAthleteScreen({ embedded = false, onDone }: { embedded?: boolean; onDone?: () => void } = {}) {
  const router = useRouter();
  const [groups, setGroups] = useState<Group[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<{ login: string; value: string } | null>(null);
  const [form, setForm] = useState({
    login: "",
    display_name: "",
    sex: "male",
    weight_category: "",
    birth_date: "",
    group_ids: [] as string[],
    plan_visibility: "today_and_tomorrow_after_18",
  });

  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);

  const [fieldError, setFieldError] = useState<string | null>(null);
  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!form.login.trim() || !form.display_name.trim()) {
      setFieldError("Uzupełnij login i imię zawodnika.");
      return;
    }
    setFieldError(null);
    try {
      const created = await api<{ temporary_password: string; user: { id: string } }>("/athletes", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          weight_category: form.weight_category || null,
          birth_date: form.birth_date || null,
          group_id: form.group_ids[0] ?? null,
          group_ids: form.group_ids,
        }),
      });
      setPassword({ login: form.login, value: created.temporary_password });
      setForm({
        login: "",
        display_name: "",
        sex: "male",
        weight_category: "",
        birth_date: "",
        group_ids: [],
        plan_visibility: "today_and_tomorrow_after_18",
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <form onSubmit={onSubmit} className="flex max-w-xl flex-col gap-4">
      {embedded ? null : <PageTitle title={t.newAthlete} />}
      {error ? <Banner kind="error">{error}</Banner> : null}
      {password ? (
        <Banner kind="ok">
          Login: {password.login}. {t.temporaryPassword}: {password.value}{" "}
          <button
            type="button"
            className="min-h-12 font-semibold underline"
            onClick={() => void navigator.clipboard.writeText(`${password.login}\n${password.value}`)}
          >
            {t.copy}
          </button>
        </Banner>
      ) : null}
      <Field label={t.login} error={fieldError && !form.login.trim() ? fieldError : null}>
        <input className={fieldClass} value={form.login} onChange={(e) => setForm({ ...form, login: e.target.value })} />
      </Field>
      <Field label={t.displayName} error={fieldError && form.login.trim() && !form.display_name.trim() ? fieldError : null}>
        <input className={fieldClass} value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} />
      </Field>
      <Field label={t.sex}>
        <select
          className={fieldClass}
          value={form.sex}
          onChange={(e) => setForm({ ...form, sex: e.target.value, weight_category: "" })}
        >
          <option value="male">{t.male}</option>
          <option value="female">{t.female}</option>
        </select>
      </Field>
      <Field label={t.birthDate}>
        <PremiumDatePicker value={form.birth_date} onChange={(value) => setForm({ ...form, birth_date: value, weight_category: categoriesFor(form.sex, value).includes(form.weight_category) ? form.weight_category : "" })} />
      </Field>
      <Field label={t.weightClass} hint={ageGroupFor(form.birth_date) ? `PZPC 2026 · ${ageGroupLabels[ageGroupFor(form.birth_date)!]}` : "PZPC 2026 · podaj datę urodzenia, aby zawęzić do grupy wiekowej"}>
        <select className={fieldClass} value={form.weight_category} onChange={(e) => setForm({ ...form, weight_category: e.target.value })}>
          <option value="">Wybierz</option>
          {categoriesFor(form.sex, form.birth_date).map((category) => (
            <option key={category} value={category}>
              {category} kg
            </option>
          ))}
        </select>
      </Field>
      <Field label="Grupy">
        <GroupPicker
          groups={groups}
          selected={form.group_ids}
          onChange={(group_ids) => setForm({ ...form, group_ids })}
        />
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
        <Button tone="line" onClick={() => (onDone ? onDone() : router.push("/athletes"))}>
          {embedded ? "Zamknij" : t.athletes}
        </Button>
      </div>
    </form>
  );
}
