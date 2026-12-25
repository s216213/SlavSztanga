"use client";

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import { mondayOf } from "@/lib/calendar";
import { todayIso } from "@/lib/format";
import { defaultBlocks, defaultWeeks, type ProgramBlockDraft, type ProgramWeekDraft } from "@/lib/programs";
import type { Athlete, Group, Program, WeekTemplate } from "@/lib/types";

export function useProgramsScreen() {
  const feedback = useFeedback();
  const [programs, setPrograms] = useState<Program[] | null>(null);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [templates, setTemplates] = useState<WeekTemplate[]>([]);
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
    ])
      .then(([programData, athleteData, groupData, templateData]) => {
        if (!live) return;
        setPrograms(programData.programs);
        setAthletes(athleteData);
        setGroups(groupData);
        setTemplates(templateData);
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

  async function create(generate: boolean, publish: boolean) {
    setError(null);
    if (!athleteId && !groupId) {
      setError("Wskaż zawodnika albo grupę programu.");
      return;
    }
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
