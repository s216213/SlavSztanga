"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api, readView } from "@/lib/api";
import { parseKg } from "@/lib/numbers";
import { shiftDate, todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { Earned, LogWrite, MyProgram, PrCandidate, Schedule, ScheduleSession, WorkoutLog } from "@/lib/types";
import { draftsFromLog, logForSession } from "./shared";
import type { SetDraft, ItemDraft } from "./shared";

export function useToday() {
  const [schedule, setSchedule] = useState<Schedule | null>(null);
  const [drafts, setDraftsState] = useState<ItemDraft[]>([]);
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
  const [selectedAssignment, setSelectedAssignment] = useState<string | null>(null);
  const [program, setProgram] = useState<MyProgram["program"]>(null);
  const [loggedIds, setLoggedIds] = useState<Set<string>>(new Set());
  const logsRef = useRef<WorkoutLog[]>([]);
  const dirtyRef = useRef(false);
  const readOnly = typeof window !== "undefined" && readView() != null;

  const setDrafts = useCallback((next: ItemDraft[] | ((current: ItemDraft[]) => ItemDraft[])) => {
    dirtyRef.current = true;
    setDraftsState(next);
  }, []);

  /** Drafty sesji z zapisanego logu (jeśli jest), inaczej z planu. */
  const applySession = useCallback((session: ScheduleSession | undefined) => {
    const log = session ? logForSession(logsRef.current, session.date, session.assignment_id) : null;
    const next = draftsFromLog(session?.items ?? [], log);
    dirtyRef.current = false;
    setDraftsState(next);
    setSelectedAssignment(session?.assignment_id ?? null);
    setSaved(Boolean(log));
    setLoggedIds(new Set(log ? next.map((draft) => draft.item.item_id) : []));
    if (log) {
      if (log.wellbeing != null) setWellbeing(log.wellbeing);
      setNotes(log.notes ?? "");
    } else {
      setWellbeing(3);
      setNotes("");
    }
  }, []);

  const loadAll = useCallback(async () => {
    const today = todayIso();
    const [plan, attendance, current, logs] = await Promise.all([
      api<Schedule>(`/schedule?from=${shiftDate(today, -6)}&to=${shiftDate(today, 7)}&as_athlete=true`),
      api<{ streak: number }>("/attendance/me"),
      api<MyProgram>("/programs/me/current").catch(() => ({ program: null })),
      // Zapisany trening na dziś: bez niego ponowne wejście pokazywałoby
      // plan i ponowny zapis nadpisywałby log planem.
      api<WorkoutLog[]>("/logs").catch(() => [] as WorkoutLog[]),
    ]);
    return { plan, attendance, current, logs };
  }, []);

  useEffect(() => {
    let live = true;
    loadAll()
      .then(({ plan, attendance, current, logs }) => {
        if (!live) return;
        logsRef.current = logs;
        setProgram(current.program);
        setSchedule(plan);
        applySession(plan.sessions.find((session) => session.date === todayIso()));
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
  }, [loadAll, applySession]);

  async function reload() {
    try {
      const { plan, logs } = await loadAll();
      logsRef.current = logs;
      setSchedule(plan);
      // Niezapisane edycje przeżywają odświeżenie planu (np. po dodaniu
      // własnego treningu) — drafty resetujemy tylko, gdy są czyste.
      if (!dirtyRef.current) {
        const todaySessions = plan.sessions.filter((session) => session.date === todayIso());
        applySession(
          todaySessions.find((session) => session.assignment_id === selectedAssignment) ??
            todaySessions[0],
        );
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  /** Przełączenie sesji na dziś: drafty z logu tej sesji, nie z planu. */
  function selectSession(session: ScheduleSession) {
    applySession(session);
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

  function markLogged(itemId: string) {
    setLoggedIds((current) => new Set(current).add(itemId));
  }

  /** Zwraca true tylko po udanym zapisie — modal zakończenia zamyka się wtedy. */
  async function save(): Promise<boolean> {
    const session =
      schedule?.sessions.find(
        (item) => item.date === todayIso() && item.assignment_id === selectedAssignment,
      ) ?? schedule?.sessions.find((item) => item.date === todayIso());
    if (!session) return false;
    setSaving(true);
    setError(null);
    for (const draft of drafts) {
      if (draft.skipped) continue;
      for (const [setIndex, set] of draft.sets.entries()) {
        if (set.skipped) continue;
        const where = `${draft.item.exercise_name}, seria ${setIndex + 1}`;
        if (!/^\d+$/.test(set.reps.trim()) || Number(set.reps) < 1) {
          setError(`${where}: powtórzenia — podaj liczbę całkowitą większą od zera.`);
          setSaving(false);
          return false;
        }
        const kg = parseKg(set.weight, "Ciężar", 0, 500);
        if ("error" in kg) {
          setError(`${where}: ${kg.error}.`);
          setSaving(false);
          return false;
        }
        for (const [label, raw, min, max] of [["RPE", set.rpe, 1, 10], ["RIR", set.rir, 0, 10]] as const) {
          if (!raw.trim()) continue;
          const value = Number(raw.replace(",", "."));
          if (!Number.isFinite(value) || value < min || value > max) {
            setError(`${where}: ${label} ma być liczbą ${min}–${max}.`);
            setSaving(false);
            return false;
          }
        }
      }
    }
    try {
      const sets = drafts.flatMap((draft) =>
        draft.sets.map((set, index) => {
          const skipped = draft.skipped || set.skipped;
          const weight = Number(set.weight.replace(",", "."));
          return {
            exercise_id: draft.item.exercise_id,
            set_index: index + 1,
            reps: skipped ? 0 : Number(set.reps),
            weight_kg: Number.isFinite(weight) ? weight : 0,
            rpe: set.rpe.trim() ? Number(set.rpe.replace(",", ".")) : null,
            rir: set.rir.trim() ? Number(set.rir.replace(",", ".")) : null,
            skipped,
            success: set.success && !skipped,
            notes: set.note,
          };
        }),
      );
      const result = await api<LogWrite>("/logs", {
        method: "POST",
        body: JSON.stringify({
          date: session.date,
          assignment_id: session.assignment_id,
          wellbeing,
          notes,
          // Web zapisuje cały trening naraz (aplikacja per ćwiczenie);
          // drafty pochodzą z logu, więc zapis nie cofa ich do planu.
          replace_all_sets: true,
          sets,
        }),
      });
      if (result.log) {
        logsRef.current = [
          result.log,
          ...logsRef.current.filter((log) => log.id !== result.log.id),
        ];
        dirtyRef.current = false;
        setDraftsState(draftsFromLog(session.items, result.log));
        setLoggedIds(new Set(session.items.map((item) => item.item_id)));
      }
      setCandidates(result.pr_candidates.filter((item) => item.weight_kg >= 15));
      setEarned(result.achievements);
      setSaved(true);
      setInfo("Zapisano. Możesz poprawić serie i zapisać jeszcze raz — wpis się zaktualizuje.");
      return true;
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
      return false;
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
    selectedAssignment,
    setSelectedAssignment,
    selectSession,
    loggedIds,
    markLogged,
    program,
    readOnly,
    reload,
    requestPlan,
    patchSet,
    save,
    confirm,
  };
}
