"use client";

import { useEffect, useState } from "react";
import { api, readView } from "@/lib/api";
import { parseKg } from "@/lib/numbers";
import { shiftDate, todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { Earned, LogWrite, MyProgram, PrCandidate, Schedule } from "@/lib/types";
import { draftsFrom } from "./shared";
import type { SetDraft, ItemDraft } from "./shared";

export function useToday() {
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
  return {
    schedule,
    drafts,
    setDrafts,
    wellbeing,
    setWellbeing,
    notes,
    setNotes,
    streak,
    error,
    info,
    candidates,
    celebrate,
    earned,
    pending,
    saving,
    saved,
    setSaved,
    rest,
    setRest,
    selectedAssignment,
    setSelectedAssignment,
    program,
    readOnly,
    reload,
    requestPlan,
    patchSet,
    save,
    confirm,
  };
}
