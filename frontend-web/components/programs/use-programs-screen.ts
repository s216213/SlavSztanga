"use client";

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import { mondayOf } from "@/lib/calendar";
import { todayIso } from "@/lib/format";
import { defaultBlocks, defaultWeeks, type ProgramBlockDraft, type ProgramWeekDraft } from "@/lib/programs";
import type { Athlete, Group, Program, SportEvent, WeekTemplate } from "@/lib/types";

export function useProgramsScreen() {
  const feedback = useFeedback();
  const [programs, setPrograms] = useState<Program[] | null>(null);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [templates, setTemplates] = useState<WeekTemplate[]>([]);
  const [events, setEvents] = useState<SportEvent[]>([]);
  const [targetEventId, setTargetEventId] = useState("");
  const [error, setError] = useState<string | null>(null);

  // Kreator
  const [name, setName] = useState("Program 12 tygodni");
  const [weeks, setWeeks] = useState(12);
  const [startDate, setStartDate] = useState(() => mondayOf(todayIso()));
  const [athleteId, setAthleteId] = useState("");
  const [groupId, setGroupId] = useState("");
  const [templateId, setTemplateId] = useState("");
  const [visibility, setVisibility] = useState("14_days");
  const [percentStep, setPercentStep] = useState(2.5);
  const [blocks, setBlocks] = useState<ProgramBlockDraft[]>(() => defaultBlocks(12));
  const [weekRows, setWeekRows] = useState<ProgramWeekDraft[]>(() =>
    defaultWeeks(12, defaultBlocks(12)),
  );
  const [busy, setBusy] = useState(false);
  const [creatorOpen, setCreatorOpen] = useState(false);

  function reload() {
    return api<{ programs: Program[] }>("/programs").then((data) => setPrograms(data.programs));
  }

  useEffect(() => {
    let live = true;
    Promise.all([
      api<{ programs: Program[] }>("/programs"),
      api<Athlete[]>("/athletes"),
      api<Group[]>("/groups"),
      api<WeekTemplate[]>("/week-templates"),
      api<{ events: SportEvent[] }>("/events").catch(() => ({ events: [] as SportEvent[] })),
    ])
      .then(([programData, athleteData, groupData, templateData, eventData]) => {
        if (!live) return;
        setPrograms(programData.programs);
        setAthletes(athleteData.filter((row) => !row.hidden));
        setGroups(groupData);
        setTemplates(templateData);
        setEvents(eventData.events.filter((event) => event.kind === "competition"));
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : "Nie udało się wczytać programów.");
      });
    return () => {
      live = false;
    };
  }, []);

  function regenerate(nextWeeks: number, nextStep: number) {
    const nextBlocks = defaultBlocks(nextWeeks);
    setBlocks(nextBlocks);
    setWeekRows(defaultWeeks(nextWeeks, nextBlocks, nextStep));
  }

  function selectTargetEvent(id: string) {
    setTargetEventId(id);
    const event = events.find((row) => row.id === id);
    if (!event) return;
    const start = new Date(`${mondayOf(startDate)}T12:00:00`);
    const target = new Date(event.starts_at);
    const diffWeeks = Math.floor((target.getTime() - start.getTime()) / (7 * 24 * 3600 * 1000)) + 1;
    const next = Math.min(52, Math.max(1, diffWeeks));
    setWeeks(next);
    regenerate(next, percentStep);
  }

  async function create(generate: boolean, publish: boolean) {
    setError(null);
    if (generate && !templateId) {
      setError("Do wygenerowania przypisań wskaż szablon tygodnia bazowego.");
      return;
    }
    setBusy(true);
    try {
      const program = await api<Program>("/programs", {
        method: "POST",
        body: JSON.stringify({
          name,
          weeks,
          start_date: mondayOf(startDate),
          athlete_id: athleteId || null,
          group_id: groupId || null,
          template_id: templateId || null,
          target_event_id: targetEventId || null,
          visibility,
          blocks,
          week_rows: weekRows,
        }),
      });
      if (generate) {
        const result = await api<{ created: number; skipped_weeks: number }>(
          `/programs/${program.id}/generate`,
          {
            method: "POST",
            body: JSON.stringify({ template_id: templateId, publish }),
          },
        );
        feedback.toast(
          `Program „${name}”: wygenerowano ${result.created} sesji` +
            (publish ? " i opublikowano. Zawodnicy dostali powiadomienie." : " (szkic)."),
        );
      } else {
        feedback.toast(`Utworzono szkic programu „${name}”.`);
      }
      setCreatorOpen(false);
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Nie udało się utworzyć programu.");
    } finally {
      setBusy(false);
    }
  }
  return {
    programs,
    athletes,
    groups,
    templates,
    events,
    targetEventId,
    selectTargetEvent,
    error,
    setError,
    name,
    setName,
    weeks,
    setWeeks,
    startDate,
    setStartDate,
    athleteId,
    setAthleteId,
    groupId,
    setGroupId,
    templateId,
    setTemplateId,
    visibility,
    setVisibility,
    percentStep,
    setPercentStep,
    blocks,
    setBlocks,
    weekRows,
    setWeekRows,
    busy,
    creatorOpen,
    setCreatorOpen,
    reload,
    regenerate,
    create,
  };
}
