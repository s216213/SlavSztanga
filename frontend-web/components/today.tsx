"use client";

import { useEffect, useState } from "react";
import { Banner, Button, Card, PageTitle, Pending } from "@/components/ui";
import { AnimatedNumber, ConfettiBurst, Medal } from "@/components/premium";
import { CoachContactCard } from "@/components/messages";
import { ReadinessCheckinCard } from "@/components/stage2";
import { api, readView } from "@/lib/api";
import { parseKg } from "@/lib/numbers";
import { adjustKg, formatKg, shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import type { Earned, LogWrite, PrCandidate, Schedule, ScheduleItem } from "@/lib/types";

type SetDraft = { reps: string; weight: string; rpe: string; success: boolean; note: string };
type ItemDraft = { item: ScheduleItem; sets: SetDraft[]; skipped: boolean };

function draftsFrom(items: ScheduleItem[]): ItemDraft[] {
  return items.map((item) => ({
    item,
    skipped: false,
    sets: Array.from({ length: item.sets }, () => ({
      reps: String(item.reps),
      weight: String(item.resolved_kg ?? (item.load_type === "kg" ? item.load_value : "")).replace(".", ","),
      rpe: "",
      success: true,
      note: "",
    })),
  }));
}

export function TodayScreen() {
  const [schedule, setSchedule] = useState<Schedule | null>(null);
  const [drafts, setDrafts] = useState<ItemDraft[]>([]);
  const [wellbeing, setWellbeing] = useState(3);
  const [notes, setNotes] = useState("");
  const [streak, setStreak] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [candidates, setCandidates] = useState<PrCandidate[]>([]);
  const [celebrate, setCelebrate] = useState(false);
  const [earned, setEarned] = useState<Earned[]>([]);
  const [pending, setPending] = useState(true);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [rest, setRest] = useState<{ itemId: string; left: number } | null>(null);
  const readOnly = typeof window !== "undefined" && readView() != null;

  useEffect(() => {
    const today = todayIso();
    const from = shiftDate(today, -6);
    const to = shiftDate(today, 7);
    let live = true;
    Promise.all([
      api<Schedule>(`/schedule?from=${from}&to=${to}&as_athlete=true`),
      api<{ streak: number }>("/attendance/me"),
    ])
      .then(([plan, attendance]) => {
        if (!live) return;
        setSchedule(plan);
        const todaySession = plan.sessions.find((session) => session.date === todayIso());
        setDrafts(draftsFrom(todaySession?.items ?? []));
        setStreak(attendance.streak);
        setPending(false);
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : t.error);
        setPending(false);
      });
    return () => {
      live = false;
    };
  }, []);

  async function reload() {
    const today = todayIso();
    try {
      const plan = await api<Schedule>(
        `/schedule?from=${shiftDate(today, -6)}&to=${shiftDate(today, 7)}&as_athlete=true`,
      );
      setSchedule(plan);
      const todaySession = plan.sessions.find((session) => session.date === today);
      setDrafts(draftsFrom(todaySession?.items ?? []));
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function requestPlan() {
    try {
      await api("/messages/plan-request", { method: "POST", body: "{}" });
      setInfo("Prośba o plan wysłana do trenera.");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  function patchSet(itemIndex: number, setIndex: number, patch: Partial<SetDraft>) {
    setDrafts((current) =>
      current.map((draft, index) =>
        index === itemIndex
          ? {
              ...draft,
              sets: draft.sets.map((set, inner) => (inner === setIndex ? { ...set, ...patch } : set)),
            }
          : draft,
      ),
    );
  }

  useEffect(() => {
    if (rest == null) return;
    if (rest.left <= 0) {
      navigator.vibrate?.([200, 100, 200]);
      try {
        const ctx = new AudioContext();
        const osc = ctx.createOscillator();
        osc.frequency.value = 880;
        osc.connect(ctx.destination);
        osc.start();
        osc.stop(ctx.currentTime + 0.35);
      } catch {
        /* dźwięk jest dodatkiem, wibracja zostaje */
      }
      const done = window.setTimeout(() => setRest(null), 4000);
      return () => window.clearTimeout(done);
    }
    const timer = window.setTimeout(
      () => setRest((value) => (value == null ? null : { ...value, left: value.left - 1 })),
      1000,
    );
    return () => window.clearTimeout(timer);
  }, [rest]);

  async function save() {
    const session = schedule?.sessions.find((item) => item.date === todayIso());
    if (!session) return;
    setSaving(true);
    setError(null);
    for (const draft of drafts) {
      if (draft.skipped) continue;
      for (const set of draft.sets) {
        if (!/^\d+$/.test(set.reps.trim()) || Number(set.reps) < 1) {
          setError("Powtórzenia: podaj liczbę całkowitą większą od zera.");
          setSaving(false);
          return;
        }
        const kg = parseKg(set.weight, "Ciężar", 0, 500);
        if ("error" in kg) {
          setError(`${draft.item.exercise_name}: ${kg.error}.`);
          setSaving(false);
          return;
        }
      }
    }
    try {
      const sets = drafts.flatMap((draft) =>
        draft.sets.map((set, index) => ({
          exercise_id: draft.item.exercise_id,
          set_index: index + 1,
          reps: draft.skipped ? 0 : Number(set.reps),
          weight_kg: Number(set.weight.replace(",", ".")),
          rpe: set.rpe ? Number(set.rpe) : null,
          skipped: draft.skipped,
          success: set.success && !draft.skipped,
          notes: set.note,
        })),
      );
      const result = await api<LogWrite>("/logs", {
        method: "POST",
        body: JSON.stringify({
          date: session.date,
          assignment_id: session.assignment_id,
          wellbeing,
          notes,
          sets,
        }),
      });
      setCandidates(result.pr_candidates.filter((item) => item.weight_kg >= 15));
      setEarned(result.achievements);
      setSaved(true);
      setInfo("Zapisano. Możesz poprawić serie i zapisać jeszcze raz — wpis się zaktualizuje.");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setSaving(false);
    }
  }

  async function confirm(candidate: PrCandidate) {
    try {
      const result = await api<{ achievements: Earned[] }>("/records/confirm", {
        method: "POST",
        body: JSON.stringify({ log_set_id: candidate.log_set_id }),
      });
      setCandidates((current) => current.filter((item) => item.log_set_id !== candidate.log_set_id));
      setCelebrate(true);
      window.setTimeout(() => setCelebrate(false), 2800);
      setEarned((current) => [...current, ...result.achievements]);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (pending) return <Pending />;
  const session = schedule?.sessions.find((item) => item.date === todayIso()) ?? null;
  const tomorrow = schedule?.sessions.find((item) => item.date === shiftDate(todayIso(), 1));

  return (
    <div className="flex flex-col gap-5">
      <ConfettiBurst active={celebrate} />
      <PageTitle title={t.today} hint={session ? weekdayPl(session.date) : undefined} />
      <ReadinessCheckinCard compact />
      {streak != null ? (
        <p className="text-mute">
          {t.streak}: <span className="text-paper">{streak}</span>
        </p>
      ) : null}
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      {earned.map((item) => (
        <Banner key={item.id} kind="ok">
          {item.name}. {item.description}
        </Banner>
      ))}
      {candidates.map((candidate) => (
        <Card key={candidate.log_set_id}>
          <p className="flex items-center gap-2 text-lg font-bold">
            <Medal place={1} />
            Nowy rekord — {lifts[candidate.lift] ?? candidate.lift}:{" "}
            <AnimatedNumber value={candidate.weight_kg} suffix=" kg" />
          </p>
          <Button onClick={() => void confirm(candidate)}>{t.confirmPr}</Button>
        </Card>
      ))}
      {!session ? (
        <Card>
          {/* Jedna karta stanu dnia — jutro w środku, bez duplikatu. */}
          <h2 className="text-2xl font-extrabold">Brak zajęć dziś</h2>
          <p className="mt-2 text-mute">
            {tomorrow
              ? `Dzień regeneracji. Jutro czeka: ${tomorrow.plan_name}.`
              : "Dzień regeneracji. Plan na jutro zobaczysz dziś o 18:00, jeśli trener go przypisze."}
          </p>
          {tomorrow ? (
            <p className="mt-3 rounded-xl bg-[var(--raised)] p-3 text-sm">
              <span className="font-bold text-accent-text">JUTRO</span>{" "}
              <span className="font-semibold">{tomorrow.plan_name}</span>
              {tomorrow.items.length > 0
                ? ` · ${tomorrow.items.slice(0, 4).map((item) => item.exercise_name).join(" · ")}`
                : ""}
            </p>
          ) : null}
          {!readOnly ? (
            <div className="mt-4 flex flex-wrap gap-2">
              <Button tone="line" onClick={() => void reload()}>Odśwież</Button>
              <Button onClick={() => void requestPlan()}>Poproś o plan</Button>
            </div>
          ) : null}
        </Card>
      ) : tomorrow ? (
        <Card>
          <p className="text-sm text-mute">Jutro</p>
          <p className="text-lg font-semibold">{tomorrow.plan_name}</p>
        </Card>
      ) : null}
      {session ? (
        <>
          <Card>
            <h2 className="text-2xl font-semibold">{session.plan_name}</h2>
            {session.plan_notes ? <p className="mt-2 text-mute">{session.plan_notes}</p> : null}
          </Card>
          {drafts.map((draft, itemIndex) => (
            <Card key={draft.item.item_id}>
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 className="text-xl font-semibold">{draft.item.exercise_name}</h3>
                  <p className="text-mute">
                    {draft.item.sets} × {draft.item.reps}
                    {draft.item.load_type === "percent"
                      ? ` · ${draft.item.load_value}% ${draft.item.source_name ?? "rekordu"}${
                          draft.item.resolved_kg != null ? ` = ${formatKg(draft.item.resolved_kg)} kg` : ""
                        }`
                      : ` · ${formatKg(draft.item.load_value)} kg`}
                  </p>
                  {draft.item.notes ? <p className="mt-1 text-sm text-mute">{draft.item.notes}</p> : null}
                  {draft.item.load_type === "percent" && draft.item.resolved_kg == null ? (
                    <p className="mt-1 text-sm text-warn">
                      Brak rekordu ćwiczenia źródłowego — ciężar wpisz ręcznie.
                    </p>
                  ) : null}
                </div>
                <label className="flex items-center gap-2 text-sm">
                  <input
                    type="checkbox"
                    checked={draft.skipped}
                    onChange={(event) =>
                      setDrafts((current) =>
                        current.map((row, index) =>
                          index === itemIndex ? { ...row, skipped: event.target.checked } : row,
                        ),
                      )
                    }
                  />
                  {t.skip}
                </label>
              </div>
              <div className="mt-4 flex flex-col gap-3">
                {draft.sets.map((set, setIndex) => (
                  <div key={setIndex} className="flex flex-wrap items-center gap-2">
                    <span className="w-8 text-mute">{setIndex + 1}</span>
                    <Button
                      tone="line"
                      disabled={readOnly}
                      onClick={() =>
                        patchSet(itemIndex, setIndex, {
                          weight: String(adjustKg(Number(set.weight.replace(",", ".")) || 0, -1)).replace(".", ","),
                        })
                      }
                    >
                      −2,5
                    </Button>
                    <input
                      aria-label={t.kg}
                      inputMode="decimal"
                      placeholder="kg"
                      disabled={readOnly}
                      className="min-h-11 w-24 rounded-xl border border-line bg-ink px-2 text-center text-lg font-semibold text-paper"
                      value={set.weight}
                      onChange={(event) => patchSet(itemIndex, setIndex, { weight: event.target.value })}
                    />
                    <Button
                      tone="line"
                      disabled={readOnly}
                      onClick={() =>
                        patchSet(itemIndex, setIndex, {
                          weight: String(adjustKg(Number(set.weight.replace(",", ".")) || 0, 1)).replace(".", ","),
                        })
                      }
                    >
                      +2,5
                    </Button>
                    <Button
                      tone={set.success ? "accent" : "line"}
                      onClick={() => patchSet(itemIndex, setIndex, { success: !set.success })}
                    >
                      {set.success ? t.success : t.failed}
                    </Button>
                    <label className="text-sm text-mute">
                      {t.reps}
                      <input
                        className="ml-2 w-16 rounded-xl border border-line bg-ink px-2 py-2 text-paper"
                        inputMode="numeric"
                        value={set.reps}
                        onChange={(event) => patchSet(itemIndex, setIndex, { reps: event.target.value })}
                      />
                    </label>
                    <label className="text-sm text-mute">
                      {t.rpe}
                      <input
                        className="ml-2 w-16 rounded-xl border border-line bg-ink px-2 py-2 text-paper"
                        inputMode="decimal"
                        value={set.rpe}
                        onChange={(event) => patchSet(itemIndex, setIndex, { rpe: event.target.value })}
                      />
                    </label>
                    <input
                      aria-label="Notatka do serii"
                      placeholder="Notatka"
                      disabled={readOnly}
                      className="min-h-11 w-32 rounded-xl border border-line bg-ink px-2 text-sm text-paper"
                      value={set.note}
                      onChange={(event) => patchSet(itemIndex, setIndex, { note: event.target.value })}
                    />
                  </div>
                ))}
              </div>
              {draft.item.rest_seconds > 0 ? (
                <div className="mt-3">
                  <Button
                    tone={rest?.itemId === draft.item.item_id && rest.left <= 0 ? "accent" : "line"}
                    onClick={() =>
                      setRest(
                        rest?.itemId === draft.item.item_id
                          ? null
                          : { itemId: draft.item.item_id, left: draft.item.rest_seconds },
                      )
                    }
                  >
                    {rest?.itemId === draft.item.item_id
                      ? rest.left > 0
                        ? `Przerwa ${rest.left} s — stop`
                        : "Koniec przerwy!"
                      : `Przerwa ${draft.item.rest_seconds} s`}
                  </Button>
                </div>
              ) : null}
            </Card>
          ))}
          <Card>
            <p className="mb-2 text-mute">{t.wellbeing}</p>
            <div className="flex gap-2">
              {[1, 2, 3, 4, 5].map((value) => (
                <button
                  key={value}
                  type="button"
                  aria-pressed={wellbeing === value}
                  className={`min-h-12 min-w-12 rounded-xl ${wellbeing === value ? "bg-accent text-on-accent" : "border border-line"}`}
                  onClick={() => setWellbeing(value)}
                >
                  {value}
                </button>
              ))}
            </div>
            <label className="mt-4 flex flex-col gap-1 text-sm text-mute">
              {t.note}
              <textarea
                className="min-h-24 rounded-2xl border border-line bg-ink p-3 text-paper"
                value={notes}
                onChange={(event) => setNotes(event.target.value)}
              />
            </label>
            <div className="mt-4">
              {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
              <Button disabled={saving || readOnly} onClick={() => void save()}>
                {readOnly ? "Podgląd — tylko odczyt" : saving ? t.loading : saved ? "Zapisano — popraw" : t.save}
              </Button>
            </div>
          </Card>
        </>
      ) : null}
      <CoachContactCard />
    </div>
  );
}
