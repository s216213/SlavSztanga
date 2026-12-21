"use client";

import { useEffect, useState } from "react";
import { Banner, Button, Card, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import {
  SessionBadge,
  SessionFieldsPicker,
  defaultSessionFields,
  sessionFieldsBody,
  type SessionFieldsValue,
} from "@/components/sessions";
import { AnimatedNumber, ConfettiBurst, Medal } from "@/components/premium";
import { CoachContactCard } from "@/components/messages";
import { ReadinessCheckinCard } from "@/components/stage2";
import { MyProgramCard } from "@/components/programs";
import { api, readView } from "@/lib/api";
import { parseKg } from "@/lib/numbers";
import { adjustKg, formatKg, shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { lifts, t } from "@/lib/i18n/pl";
import type { Earned, Exercise, LogWrite, MyProgram, PrCandidate, Schedule, ScheduleItem } from "@/lib/types";

type SetDraft = { reps: string; weight: string; rpe: string; rir: string; success: boolean; note: string };
type ItemDraft = { item: ScheduleItem; sets: SetDraft[]; skipped: boolean };

function draftsFrom(items: ScheduleItem[]): ItemDraft[] {
  return items.map((item) => ({
    item,
    skipped: false,
    sets: Array.from({ length: item.sets }, () => ({
      reps: String(item.reps),
      weight: String(item.resolved_kg ?? (item.load_type === "kg" ? item.load_value : "")).replace(".", ","),
      rpe: "",
      rir: "",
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
  const [selectedAssignment, setSelectedAssignment] = useState<string | null>(null);
  const [program, setProgram] = useState<MyProgram["program"]>(null);
  const readOnly = typeof window !== "undefined" && readView() != null;

  useEffect(() => {
    const today = todayIso();
    const from = shiftDate(today, -6);
    const to = shiftDate(today, 7);
    let live = true;
    Promise.all([
      api<Schedule>(`/schedule?from=${from}&to=${to}&as_athlete=true`),
      api<{ streak: number }>("/attendance/me"),
      api<MyProgram>("/programs/me/current").catch(() => ({ program: null })),
    ])
      .then(([plan, attendance, current]) => {
        setProgram(current.program);
        if (!live) return;
        setSchedule(plan);
        const todaySession = plan.sessions.find((session) => session.date === todayIso());
        setSelectedAssignment(todaySession?.assignment_id ?? null);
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
      const todaySessions = plan.sessions.filter((session) => session.date === today);
      const todaySession =
        todaySessions.find((session) => session.assignment_id === selectedAssignment) ??
        todaySessions[0];
      setSelectedAssignment(todaySession?.assignment_id ?? null);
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
    const session =
      schedule?.sessions.find(
        (item) => item.date === todayIso() && item.assignment_id === selectedAssignment,
      ) ?? schedule?.sessions.find((item) => item.date === todayIso());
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
          rpe: set.rpe ? Number(set.rpe.replace(",", ".")) : null,
          rir: set.rir ? Number(set.rir.replace(",", ".")) : null,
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
          // Web zapisuje cały trening naraz (aplikacja per ćwiczenie).
          replace_all_sets: true,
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
  const todaySessions = schedule?.sessions.filter((item) => item.date === todayIso()) ?? [];
  const session =
    todaySessions.find((item) => item.assignment_id === selectedAssignment) ??
    todaySessions[0] ??
    null;
  const tomorrowSessions =
    schedule?.sessions.filter((item) => item.date === shiftDate(todayIso(), 1)) ?? [];
  const tomorrow = tomorrowSessions[0];

  return (
    <div className="flex flex-col gap-5">
      <ConfettiBurst active={celebrate} />
      <PageTitle title={t.today} hint={session ? weekdayPl(session.date) : undefined} />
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
          {tomorrowSessions.map((row) => (
            <div key={row.assignment_id} className="mt-3 rounded-xl bg-[var(--raised)] p-3 text-sm">
              <span className="font-bold text-accent-text">JUTRO</span>{" "}
              <span className="font-semibold">{row.plan_name}</span>
              {row.items.length > 0
                ? ` · ${row.items.slice(0, 4).map((item) => item.exercise_name).join(" · ")}`
                : ""}
              <div className="mt-1.5">
                <SessionBadge meta={row} />
              </div>
            </div>
          ))}
          {!readOnly ? (
            <div className="mt-4 flex flex-wrap gap-2">
              <Button tone="line" onClick={() => void reload()}>Odśwież</Button>
              <Button onClick={() => void requestPlan()}>Poproś o plan</Button>
            </div>
          ) : null}
        </Card>
      ) : null}
      {todaySessions.length > 1 ? (
        <Card>
          <h2 className="text-lg font-semibold">Sesje na dziś ({todaySessions.length})</h2>
          <p className="mt-1 text-sm text-mute">
            Wybierz sesję, którą teraz wykonujesz — dziennik zapisze się do niej z jej miejscem.
          </p>
          <div className="mt-3 grid gap-2 sm:grid-cols-2">
            {todaySessions.map((row) => {
              const active = session?.assignment_id === row.assignment_id;
              return (
                <button
                  key={row.assignment_id}
                  type="button"
                  aria-pressed={active}
                  onClick={() => {
                    setSelectedAssignment(row.assignment_id);
                    setDrafts(draftsFrom(row.items));
                    setSaved(false);
                  }}
                  className={`rounded-2xl border p-3 text-left ${active ? "border-accent bg-raised" : "border-line"}`}
                >
                  <p className="font-semibold">{row.plan_name}</p>
                  <div className="mt-1.5">
                    <SessionBadge meta={row} />
                  </div>
                </button>
              );
            })}
          </div>
        </Card>
      ) : null}
      {session ? (
        <>
          {/* Karta aktywnego planu/programu — plan nadal pierwszy na ekranie. */}
          <Card>
            <p className="text-xs font-bold tracking-wide text-accent-text uppercase">
              {program ? "Aktywny program" : "Aktywny plan"}
            </p>
            <h2 className="mt-1 text-3xl font-extrabold">{program?.name ?? session.plan_name}</h2>
            <p className="mt-1 text-mute">
              {program
                ? `Tydzień ${program.current_week} z ${program.weeks} · ${session.plan_name}`
                : session.plan_name}
            </p>
            <div className="mt-2">
              <SessionBadge meta={session} />
            </div>
            {session.plan_notes ? <p className="mt-2 text-mute">{session.plan_notes}</p> : null}
            <div
              className="mt-4 h-2 overflow-hidden rounded-full bg-[var(--raised)]"
              role="progressbar"
              aria-valuenow={drafts.filter((draft) => draft.skipped).length}
              aria-valuemax={drafts.length}
              aria-label="Postęp treningu"
            >
              <div
                className="h-full rounded-full bg-accent transition-all"
                style={{
                  width: `${drafts.length === 0 ? 0 : (drafts.filter((draft) => draft.skipped).length / drafts.length) * 100}%`,
                }}
              />
            </div>
            <div className="mt-3 flex flex-wrap gap-6 text-sm">
              <span>
                <strong className="text-lg">{drafts.length}</strong>{" "}
                <span className="text-mute">ćwiczeń dziś</span>
              </span>
              {program ? (
                <span>
                  <strong className="text-lg">
                    {program.current_week}/{program.weeks}
                  </strong>{" "}
                  <span className="text-mute">tydzień programu</span>
                </span>
              ) : null}
              <span>
                <strong className="text-lg">
                  {drafts.reduce((sum, draft) => sum + draft.sets.length, 0)}
                </strong>{" "}
                <span className="text-mute">serii do wykonania</span>
              </span>
            </div>
            <div className="mt-4">
              <Button
                onClick={() => {
                  document
                    .getElementById(`exercise-${drafts[0]?.item.item_id}`)
                    ?.scrollIntoView({ behavior: "smooth", block: "start" });
                }}
              >
                ▶ Trenuj
              </Button>
            </div>
          </Card>
          {drafts.map((draft, itemIndex) => (
            <div key={draft.item.item_id} className="flex flex-col gap-5">
              {drafts.some((row) => row.item.section === "warmup") &&
              (itemIndex === 0 || drafts[itemIndex - 1].item.section !== draft.item.section) ? (
                <h3 className="text-sm font-bold tracking-wide text-accent-text uppercase">
                  {draft.item.section === "warmup" ? "Rozgrzewka" : "Trening główny"}
                </h3>
              ) : null}
            <Card>
              <div id={`exercise-${draft.item.item_id}`} />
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
                  {draft.item.previous ? (
                    <p className="mt-1 text-sm text-mute">
                      Poprzedni wynik: {formatKg(draft.item.previous.weight_kg)} kg ×{" "}
                      {draft.item.previous.reps}
                      {draft.item.previous.rir != null
                        ? ` @RIR ${formatKg(draft.item.previous.rir)}`
                        : ""}{" "}
                      · {draft.item.previous.date}
                    </p>
                  ) : null}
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
                      RIR
                      <input
                        className="ml-2 w-16 rounded-xl border border-line bg-ink px-2 py-2 text-paper"
                        inputMode="decimal"
                        placeholder="zapas"
                        value={set.rir}
                        onChange={(event) => patchSet(itemIndex, setIndex, { rir: event.target.value })}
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
                <div className="mt-4 flex flex-col items-center gap-3">
                  {rest?.itemId === draft.item.item_id ? (
                    <>
                      <div className="relative h-44 w-44">
                        <svg viewBox="0 0 100 100" className="h-full w-full -rotate-90">
                          <circle cx="50" cy="50" r="44" fill="none" strokeWidth="8" className="stroke-[var(--raised)]" />
                          <circle
                            cx="50"
                            cy="50"
                            r="44"
                            fill="none"
                            strokeWidth="8"
                            strokeLinecap="round"
                            strokeDasharray={2 * Math.PI * 44}
                            strokeDashoffset={
                              2 *
                              Math.PI *
                              44 *
                              (rest.left <= 0
                                ? 0
                                : rest.left / Math.max(1, draft.item.rest_seconds))
                            }
                            className={rest.left <= 0 ? "stroke-emerald-400" : "stroke-accent"}
                          />
                        </svg>
                        <div className="absolute inset-0 flex flex-col items-center justify-center">
                          <span className="text-xs font-bold tracking-wide text-mute uppercase">
                            {rest.left <= 0 ? "Koniec przerwy" : "Przerwa"}
                          </span>
                          <span
                            className={`text-4xl font-extrabold ${rest.left <= 0 ? "text-emerald-400" : ""}`}
                          >
                            {String(Math.floor(Math.max(0, rest.left) / 60)).padStart(2, "0")}:
                            {String(Math.max(0, rest.left) % 60).padStart(2, "0")}
                          </span>
                        </div>
                      </div>
                      {rest.left <= 0 ? (
                        <Button onClick={() => setRest(null)}>Rozpocznij następną serię</Button>
                      ) : (
                        <Button tone="line" onClick={() => setRest(null)}>
                          Stop
                        </Button>
                      )}
                      {drafts[itemIndex + 1] ? (
                        <p className="text-sm text-mute">
                          Następne: {drafts[itemIndex + 1].item.exercise_name}
                        </p>
                      ) : null}
                    </>
                  ) : (
                    <Button
                      tone="line"
                      onClick={() =>
                        setRest({ itemId: draft.item.item_id, left: draft.item.rest_seconds })
                      }
                    >
                      Przerwa {draft.item.rest_seconds} s
                    </Button>
                  )}
                </div>
              ) : null}
            </Card>
            </div>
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
      {/* Plan zawsze pierwszy — gotowość i program dopiero po planie. */}
      <ReadinessCheckinCard compact />
      <MyProgramCard />
      {session && tomorrowSessions.length > 0 ? (
        <Card>
          <p className="text-sm text-mute">Jutro</p>
          {tomorrowSessions.map((row) => (
            <div key={row.assignment_id} className="mt-1 flex flex-wrap items-center gap-2">
              <p className="text-lg font-semibold">{row.plan_name}</p>
              <SessionBadge meta={row} />
            </div>
          ))}
        </Card>
      ) : null}
      {!readOnly ? <OwnTrainingCard onAdded={() => void reload()} /> : null}
      <CoachContactCard />
    </div>
  );
}

/** Zawodnik: „Dodaj własny trening" — miejsce, godzina i ćwiczenia ze słownika.
 * Sesja pozaklubowa czeka na potwierdzenie trenera. */
function OwnTrainingCard({ onAdded }: { onAdded: () => void }) {
  const [open, setOpen] = useState(false);
  const [date, setDate] = useState(todayIso());
  const [title, setTitle] = useState("");
  const [fields, setFields] = useState<SessionFieldsValue>({
    ...defaultSessionFields,
    location_type: "public_gym",
    session_type: "own",
  });
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [items, setItems] = useState<
    { exercise_id: string; sets: string; reps: string; load_value: string }[]
  >([]);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!open || exercises.length > 0) return;
    let live = true;
    api<Exercise[]>("/exercises")
      .then((rows) => {
        if (live) setExercises(rows);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, [open, exercises.length]);

  async function submit() {
    setBusy(true);
    setMessage(null);
    try {
      const result = await api<{ confirmation_status: string; duplicate?: boolean }>(
        "/sessions/own",
        {
          method: "POST",
          body: JSON.stringify({
            date,
            title: title.trim() || null,
            ...sessionFieldsBody(fields),
            items: items
              .filter((item) => item.exercise_id)
              .map((item) => ({
                exercise_id: item.exercise_id,
                sets: Number(item.sets) || 1,
                reps: Number(item.reps) || 1,
                load_type: "kg",
                load_value: Number(item.load_value.replace(",", ".")) || 0,
              })),
          }),
        },
      );
      setMessage(
        result.duplicate
          ? "Taka sesja już istnieje — nie dodano duplikatu."
          : result.confirmation_status === "pending"
            ? "Dodano własny trening. Sesja pozaklubowa czeka na potwierdzenie trenera."
            : "Dodano własny trening.",
      );
      onAdded();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Własny trening</h2>
          <p className="text-sm text-mute">
            Trening poza planem trenera: siłownia publiczna, dom albo inne miejsce. Sesję
            pozaklubową potwierdza trener.
          </p>
        </div>
        <Button tone="line" onClick={() => setOpen((value) => !value)}>
          {open ? "Ukryj formularz" : "Dodaj własny trening"}
        </Button>
      </div>
      {open ? (
        <div className="mt-4 grid gap-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Data">
              <input
                className={fieldClass}
                type="date"
                value={date}
                onChange={(e) => setDate(e.target.value)}
              />
            </Field>
            <Field label="Tytuł (opcjonalnie)">
              <input
                className={fieldClass}
                value={title}
                maxLength={120}
                placeholder="np. Dodatkowa siłownia — przysiady"
                onChange={(e) => setTitle(e.target.value)}
              />
            </Field>
          </div>
          <SessionFieldsPicker value={fields} onChange={setFields} />
          {items.map((item, index) => (
            <div key={index} className="grid gap-2 rounded-2xl border border-line bg-raised p-3 sm:grid-cols-5">
              <Field label="Ćwiczenie">
                <select
                  className={fieldClass}
                  value={item.exercise_id}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, exercise_id: e.target.value } : row)),
                    )
                  }
                >
                  <option value="">— wybierz —</option>
                  {exercises.map((exercise) => (
                    <option key={exercise.id} value={exercise.id}>
                      {exercise.name}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Serie">
                <input
                  className={fieldClass}
                  inputMode="numeric"
                  value={item.sets}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, sets: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <Field label="Powtórzenia">
                <input
                  className={fieldClass}
                  inputMode="numeric"
                  value={item.reps}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, reps: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <Field label="Ciężar (kg)">
                <input
                  className={fieldClass}
                  inputMode="decimal"
                  value={item.load_value}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, load_value: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <div className="flex items-end">
                <Button
                  tone="ghost"
                  onClick={() => setItems((current) => current.filter((_, i) => i !== index))}
                >
                  Usuń
                </Button>
              </div>
            </div>
          ))}
          <div className="flex flex-wrap gap-2">
            <Button
              tone="line"
              onClick={() =>
                setItems((current) => [
                  ...current,
                  { exercise_id: exercises[0]?.id ?? "", sets: "3", reps: "5", load_value: "" },
                ])
              }
            >
              Dodaj ćwiczenie
            </Button>
            <Button disabled={busy} onClick={() => void submit()}>
              {busy ? "Dodawanie…" : "Zapisz własny trening"}
            </Button>
          </div>
          {message ? <p className="text-sm text-good">{message}</p> : null}
        </div>
      ) : null}
    </Card>
  );
}
