"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { AchievementsScreen } from "@/components/journal";
import { PremiumDatePicker } from "@/components/date-picker";
import { Badge, Banner, Button, Card, Field, Icon, Initials, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { isUuid } from "@/lib/athletes";
import { useFeedback } from "@/components/feedback";
import { formatKg } from "@/lib/format";
import { lifts, t, visibilities } from "@/lib/i18n/pl";
import { ageGroupFor, ageGroupLabels, categoriesFor } from "@/lib/numbers";
import { writeView } from "@/lib/api";
import { useSession } from "@/lib/session";
import { useFlags } from "@/lib/flags-context";
import { GroupChips, GroupPicker } from "@/components/group-picker";
import { athleteGroupIds, athleteGroupNames } from "@/lib/groups";
import type { Athlete, Group, RecordsView } from "@/lib/types";
import { AthleteOverview } from "./athlete-overview";

function visibilityHint(value: string) {
  if (value === "today_only") return "Zawodnik widzi tylko plan na dziś.";
  if (value === "full_week") return "Zawodnik widzi plany na cały tydzień.";
  return "Zawodnik widzi dziś, a jutro dopiero od 18:00.";
}

/**
 * Wyciszenie powiadomień od jednego zawodnika (tylko trener/superadmin):
 * stan z GET /coach/muted-athletes, przełączenie POST /coach/muted-athletes/{id}.
 */
function MutedNotificationsCard({ id, displayName }: { id: string; displayName: string }) {
  const feedback = useFeedback();
  const [muted, setMuted] = useState<boolean | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let live = true;
    api<{ athlete_ids: string[] }>("/coach/muted-athletes")
      .then((data) => {
        if (!live) return;
        setMuted(data.athlete_ids.includes(id));
        setError(null);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, [id, reload]);

  async function toggle() {
    if (muted == null || busy) return;
    const next = !muted;
    setBusy(true);
    try {
      const result = await api<{ athlete_id: string; muted: boolean }>(`/coach/muted-athletes/${id}`, {
        method: "POST",
        body: JSON.stringify({ muted: next }),
      });
      setMuted(result.muted);
      feedback.toast(
        result.muted
          ? `Wyciszono powiadomienia zawodnika ${displayName}`
          : `Włączono powiadomienia zawodnika ${displayName}`,
      );
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card className="rounded-[24px] p-4 sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <span aria-hidden className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text">
          <Icon name="notifications" />
        </span>
        <div className="min-w-0 flex-1">
          <p className="flex flex-wrap items-center gap-2 font-bold">
            Wycisz powiadomienia
            {muted ? <Badge tone="warn">Wyciszony</Badge> : null}
          </p>
          <p className="mt-1 text-sm text-mute">
            Prośby, obecność i pytania tego zawodnika nie trafią do Twojej skrzynki powiadomień.
          </p>
        </div>
        <button
          type="button"
          role="switch"
          aria-checked={muted ?? false}
          aria-label={`Wycisz powiadomienia zawodnika ${displayName}`}
          disabled={muted == null || busy}
          onClick={() => void toggle()}
          className="inline-flex min-h-11 items-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-[rgba(212,245,66,0.45)] disabled:opacity-50"
        >
          <span
            className={`relative h-8 w-14 shrink-0 rounded-full border transition-colors duration-200 ${
              muted ? "border-accent bg-accent" : "border-line bg-ink"
            }`}
          >
            <span
              className={`absolute top-1/2 h-6 w-6 -translate-y-1/2 rounded-full transition-all duration-200 ${
                muted ? "left-[1.625rem] bg-on-accent" : "left-1 bg-mute"
              }`}
            />
          </span>
        </button>
      </div>
      {error ? (
        <div className="mt-3 flex flex-wrap items-center gap-3">
          <Banner kind="error">Nie udało się wczytać stanu wyciszenia: {error}</Banner>
          <Button tone="line" onClick={() => setReload((value) => value + 1)}>
            Spróbuj ponownie
          </Button>
        </div>
      ) : null}
    </Card>
  );
}

export function AthleteScreen({ id }: { id: string }) {
  const router = useRouter();
  const session = useSession();
  const { flags } = useFlags();
  const feedback = useFeedback();
  const [athlete, setAthlete] = useState<Athlete | null>(null);
  const [records, setRecords] = useState<RecordsView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState<string | null>(null);
  const [visibility, setVisibility] = useState("today_and_tomorrow_after_18");
  const [sex, setSex] = useState("male");
  const [birth, setBirth] = useState("");
  const [category, setCategory] = useState("");
  const [groups, setGroups] = useState<Group[]>([]);
  const [groupIds, setGroupIds] = useState<string[]>([]);

  useEffect(() => {
    api<Athlete>(`/athletes/${id}`)
      .then((row) => {
        setAthlete(row);
        setVisibility(row.plan_visibility);
        setSex(row.sex === "female" ? "female" : "male");
        setBirth(row.birth_date ?? "");
        setCategory(row.weight_category ?? "");
        setGroupIds(athleteGroupIds(row));
        // Stary link z UUID -> kanoniczny slug, z zachowaniem query.
        if (isUuid(id) && row.slug && row.slug !== id) {
          const query = typeof window !== "undefined" ? window.location.search : "";
          router.replace(`/athletes/${row.slug}${query}`);
        }
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id, router]);

  useEffect(() => {
    api<Group[]>("/groups").then(setGroups).catch(() => setGroups([]));
  }, []);

  // Rekordy do nagłówka; API po UUID zawodnika (parametr trasy może być slugiem).
  const athleteId = athlete?.user_id;
  useEffect(() => {
    if (!athleteId) return;
    api<RecordsView>(`/records?athlete_id=${athleteId}`)
      .then(setRecords)
      .catch(() => setRecords(null));
  }, [athleteId]);

  async function save() {
    try {
      const row = await api<Athlete>(`/athletes/${id}`, {
        method: "PATCH",
        body: JSON.stringify({
          plan_visibility: visibility,
          sex,
          birth_date: birth || null,
          weight_category: category || null,
          group_id: groupIds[0] ?? null,
          group_ids: groupIds,
        }),
      });
      setAthlete(row);
      setGroupIds(athleteGroupIds(row));
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function reset() {
    const ok = await feedback.confirm(`Zresetować hasło zawodnika ${athlete?.login ?? ""}?`);
    if (!ok) return;
    try {
      const result = await api<{ temporary_password: string }>(`/athletes/${id}/reset-password`, { method: "POST" });
      setPassword(result.temporary_password);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!athlete || !athleteId) return <Pending />;
  const staff = session.modes.includes("coach") || session.modes.includes("admin");
  const headerStats = [
    [lifts.snatch, records?.current.snatch, "kg"],
    [lifts.clean_and_jerk, records?.current.clean_and_jerk, "kg"],
    [lifts.total, records?.current.total, "kg"],
    [t.sinclair, records?.current.sinclair, "pkt"],
  ] as const;
  const quickAction =
    "inline-flex min-h-11 items-center gap-2 rounded-xl border border-line bg-ink/50 px-4 text-[13px] font-bold text-paper transition hover:border-accent/50 hover:text-accent-text";
  return (
    <div className="flex flex-col gap-5">
      <Link
        href="/athletes"
        className="inline-flex min-h-11 w-fit items-center gap-1.5 text-sm font-bold text-mute transition hover:text-accent-text"
      >
        <span aria-hidden className="rotate-180"><Icon name="arrowRight" /></span>
        {t.athletes}
      </Link>

      {/* Nagłówek zawodnika: tożsamość, rekordy, Sinclair, akcje trenera. */}
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-start gap-4 sm:gap-5">
          <span className="scale-125 pt-1 pl-1">
            <Initials name={athlete.display_name} />
          </span>
          <div className="min-w-0 flex-1">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Karta zawodnika
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] break-words sm:text-4xl">
              {athlete.display_name}
            </h1>
            <p className="mt-2 text-sm text-mute">@{athlete.login}</p>
            <div className="mt-3 flex flex-wrap gap-1.5">
              <GroupChips names={athleteGroupNames(athlete)} />
              {athlete.weight_category ? (
                <Badge tone="info">kat. {athlete.weight_category} kg</Badge>
              ) : null}
              {athlete.club_name ? <Badge tone="neutral">{athlete.club_name}</Badge> : null}
              {records?.current.body_weight_kg ? (
                <Badge tone="neutral">
                  {t.bodyWeight}: {formatKg(records.current.body_weight_kg)} kg
                </Badge>
              ) : null}
            </div>
          </div>
        </div>

        <dl className="relative mt-6 grid grid-cols-2 gap-2.5 lg:grid-cols-4" aria-label="Rekordy zawodnika">
          {headerStats.map(([label, value, unit], index) => {
            const hero = index >= 2;
            return (
              <div
                key={label}
                className={`rounded-2xl border px-4 py-3.5 backdrop-blur ${
                  hero
                    ? "border-accent/40 bg-accent/10 shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]"
                    : "border-line bg-ink/50"
                }`}
              >
                <dt className="text-[10px] font-black tracking-[0.16em] text-mute uppercase">{label}</dt>
                <dd
                  className={`mt-1.5 text-[26px] leading-none font-black tracking-tight tabular-nums ${
                    hero && value != null ? "text-accent-text" : ""
                  }`}
                >
                  {formatKg(value)}
                  {value != null ? (
                    <span className="ml-1 text-sm font-bold text-mute">{unit}</span>
                  ) : null}
                </dd>
              </div>
            );
          })}
        </dl>

        {staff ? (
          <div className="relative mt-5 flex flex-wrap gap-2">
            <Link
              href="/plans"
              className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-accent px-4 text-[13px] font-bold text-on-accent shadow-[0_12px_28px_-12px_rgba(212,245,66,0.9)] transition hover:bg-[var(--accent-hover)]"
            >
              <Icon name="plans" />
              Przypisz plan
            </Link>
            <Link href="/notifications" className={quickAction}>
              <Icon name="bell" />
              Przypomnienie
            </Link>
            <button
              type="button"
              className={quickAction}
              onClick={() => {
                writeView(athleteId);
                if (session.modes.includes("athlete")) session.setMode("athlete");
                router.push("/today");
              }}
            >
              <Icon name="eye" />
              {t.preview}
            </button>
            <Link href={`/report`} className={quickAction}>
              <Icon name="progress" />
              Raport miesięczny
            </Link>
          </div>
        ) : null}
      </header>

      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword} dla loginu {athlete.login}: {password}{" "}
          <button
            type="button"
            className="ml-2 min-h-11 font-semibold underline"
            onClick={() => void navigator.clipboard.writeText(`${athlete.login}\n${password}`)}
          >
            {t.copy}
          </button>
          <button type="button" className="ml-2 min-h-11 underline" onClick={() => setPassword(null)}>
            {t.close}
          </button>
        </Banner>
      ) : null}

      <AthleteOverview id={athleteId} records={records} />

      {staff ? (
        <>
          <div className="flex items-end gap-4 px-1">
            <div className="min-w-0">
              <p className="text-[11px] font-black tracking-[0.2em] text-accent-text uppercase">
                Trener
              </p>
              <h2 className="mt-1 text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">
                Dane i ustawienia zawodnika
              </h2>
            </div>
            <span aria-hidden className="mb-2 hidden h-px flex-1 bg-[linear-gradient(90deg,var(--line),transparent)] sm:block" />
          </div>
          <Card className="rounded-[24px] p-4 sm:p-6">
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label={t.sex}>
                <select className={`${fieldClass} rounded-2xl px-3.5`} value={sex} onChange={(e) => { setSex(e.target.value); setCategory(""); }}>
                  <option value="male">{t.male}</option>
                  <option value="female">{t.female}</option>
                </select>
              </Field>
              <Field label={t.birthDate}>
                <PremiumDatePicker value={birth} onChange={(value) => { setBirth(value); if (!categoriesFor(sex, value).includes(category)) setCategory(""); }} />
              </Field>
              <Field label={t.weightClass} hint={ageGroupFor(birth) ? `PZPC 2026 · ${ageGroupLabels[ageGroupFor(birth)!]}` : "PZPC 2026"}>
                <select className={`${fieldClass} rounded-2xl px-3.5`} value={category} onChange={(e) => setCategory(e.target.value)}>
                  <option value="">—</option>
                  {category && !categoriesFor(sex, birth).includes(category) ? (
                    <option value={category}>{category} kg (stara kategoria)</option>
                  ) : null}
                  {categoriesFor(sex, birth).map((item) => (
                    <option key={item} value={item}>{item} kg</option>
                  ))}
                </select>
              </Field>
              <div className="sm:col-span-2">
                <Field label="Grupy">
                  <GroupPicker groups={groups} selected={groupIds} onChange={setGroupIds} />
                </Field>
              </div>
              <Field label={t.visibility} hint={visibilityHint(visibility)}>
                <select className={`${fieldClass} rounded-2xl px-3.5`} value={visibility} onChange={(e) => setVisibility(e.target.value)}>
                  {Object.entries(visibilities).map(([key, label]) => (
                    <option key={key} value={key}>{label}</option>
                  ))}
                </select>
              </Field>
            </div>
            <div className="mt-5 flex flex-wrap gap-2.5 border-t border-line/60 pt-4">
              <Button onClick={() => void save()}>
                <Icon name="check" />
                {t.save}
              </Button>
              <Button tone="line" onClick={() => void reset()}>
                <Icon name="refresh" />
                {t.resetPassword}
              </Button>
            </div>
          </Card>
          <MutedNotificationsCard id={athleteId} displayName={athlete.display_name} />
        </>
      ) : null}

      <div className="flex flex-wrap gap-2.5">
        <Link href={`/history?athlete=${athleteId}`} className={quickAction}>
          <Icon name="history" />
          {t.history}
        </Link>
        <Link href={`/records?athlete=${athleteId}`} className={quickAction}>
          <Icon name="records" />
          {t.records}
        </Link>
        {flags.stats ? (
          <Link href={`/progress?athlete=${athleteId}`} className={quickAction}>
            <Icon name="progress" />
            Statystyki
          </Link>
        ) : null}
        {flags.start_history ? (
          <Link href={`/progress?athlete=${athleteId}&tab=starts`} className={quickAction}>
            <Icon name="events" />
            Historia startów
          </Link>
        ) : null}
        <Link href={`/progress?athlete=${athleteId}&tab=weigh`} className={quickAction}>
          <Icon name="records" />
          Ważenie
        </Link>
      </div>
      <AchievementsScreen athleteId={athleteId} />
    </div>
  );
}
