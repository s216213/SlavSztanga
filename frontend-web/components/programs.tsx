"use client";

// Etap B (web): kreator programu miesięcznego/wielomiesięcznego — bloki,
// tygodnie z progresją, oś tygodni, podgląd obciążenia, generowanie
// przypisań, publikacja etapami, operacje zbiorcze i realizacja.
// Zawodnik: karta bieżącego programu (blok/tydzień/odliczanie).

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import {
  SessionFieldsPicker,
  defaultSessionFields,
  type SessionFieldsValue,
} from "@/components/sessions";
import { api } from "@/lib/api";
import { mondayOf } from "@/lib/calendar";
import { shiftDate, todayIso } from "@/lib/format";
import { LOCATION_LABELS, SESSION_TYPE_LABELS, SESSION_TYPES } from "@/lib/sessions";
import {
  BLOCK_COLORS,
  BLOCK_KINDS,
  BLOCK_LABELS,
  blockForWeek,
  defaultBlocks,
  defaultWeeks,
  progressionLabel,
  type BlockKind,
  type ProgramBlockDraft,
  type ProgramWeekDraft,
} from "@/lib/programs";
import type {
  Athlete,
  Group,
  MyProgram,
  Program,
  ProgramRealization,
  WeekTemplate,
} from "@/lib/types";

export function ProgramsScreen() {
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
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Nie udało się utworzyć programu.");
    } finally {
      setBusy(false);
    }
  }

  if (!programs && !error) return <Pending />;

  return (
    <div className="flex flex-col gap-6">
      <PageTitle
        title="Programy treningowe"
        hint="Program miesięczny / wielomiesięczny: bloki, progresja tygodni, publikacja etapami"
      />
      {error ? <Banner kind="error">{error}</Banner> : null}

      <Card>
        <h2 className="text-xl font-semibold">Kreator programu</h2>
        <p className="mt-1 text-sm text-mute">
          Wybierz długość, zawodnika albo grupę i szablon tygodnia bazowego. Bloki i progresja
          tygodni wypełnią się automatycznie (akumulacja → intensyfikacja → deload → start),
          możesz je poprawić przed utworzeniem.
        </p>
        <div className="mt-4 grid gap-3 sm:grid-cols-3">
          <Field label="Nazwa programu">
            <input className={fieldClass} value={name} onChange={(e) => setName(e.target.value)} />
          </Field>
          <Field label="Liczba tygodni (1–52)">
            <input
              className={fieldClass}
              type="number"
              min={1}
              max={52}
              value={weeks}
              onChange={(e) => {
                const next = Math.min(52, Math.max(1, Number(e.target.value) || 1));
                setWeeks(next);
                regenerate(next, percentStep);
              }}
            />
          </Field>
          <Field label="Poniedziałek startu">
            <input
              className={fieldClass}
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(mondayOf(e.target.value))}
            />
          </Field>
          <Field label="Zawodnik">
            <select className={fieldClass} value={athleteId} onChange={(e) => setAthleteId(e.target.value)}>
              <option value="">—</option>
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Grupa">
            <select className={fieldClass} value={groupId} onChange={(e) => setGroupId(e.target.value)}>
              <option value="">—</option>
              {groups.map((group) => (
                <option key={group.id} value={group.id}>
                  {group.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Szablon tygodnia bazowego">
            <select className={fieldClass} value={templateId} onChange={(e) => setTemplateId(e.target.value)}>
              <option value="">— wybierz szablon —</option>
              {templates.map((template) => (
                <option key={template.id} value={template.id}>
                  {template.name} ({template.days.length} sesji/tydz.)
                </option>
              ))}
            </select>
          </Field>
          <Field label="Widoczność dla zawodnika">
            <select className={fieldClass} value={visibility} onChange={(e) => setVisibility(e.target.value)}>
              <option value="14_days">Sesje do 14 dni w przód</option>
              <option value="block">Cały opublikowany blok</option>
            </select>
          </Field>
          <Field label="Progresja % co tydzień (pkt proc.)">
            <input
              className={fieldClass}
              type="number"
              step="0.5"
              min={0}
              max={10}
              value={percentStep}
              onChange={(e) => {
                const next = Number(e.target.value) || 0;
                setPercentStep(next);
                setWeekRows(defaultWeeks(weeks, blocks, next));
              }}
            />
          </Field>
        </div>

        <h3 className="mt-6 font-semibold">Bloki programu</h3>
        <div className="mt-2 grid gap-2">
          {blocks.map((block, index) => (
            <div
              key={index}
              className="grid items-end gap-2 rounded-2xl border border-line bg-raised p-3 sm:grid-cols-5"
              style={{ borderLeft: `6px solid ${BLOCK_COLORS[block.kind]}` }}
            >
              <Field label="Rodzaj bloku">
                <select
                  className={fieldClass}
                  value={block.kind}
                  onChange={(e) =>
                    setBlocks((current) =>
                      current.map((row, i) =>
                        i === index ? { ...row, kind: e.target.value as BlockKind } : row,
                      ),
                    )
                  }
                >
                  {BLOCK_KINDS.map((kind) => (
                    <option key={kind} value={kind}>
                      {BLOCK_LABELS[kind]}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Od tygodnia">
                <input
                  className={fieldClass}
                  type="number"
                  min={1}
                  max={weeks}
                  value={block.start_week}
                  onChange={(e) =>
                    setBlocks((current) =>
                      current.map((row, i) =>
                        i === index ? { ...row, start_week: Number(e.target.value) || 1 } : row,
                      ),
                    )
                  }
                />
              </Field>
              <Field label="Do tygodnia">
                <input
                  className={fieldClass}
                  type="number"
                  min={1}
                  max={weeks}
                  value={block.end_week}
                  onChange={(e) =>
                    setBlocks((current) =>
                      current.map((row, i) =>
                        i === index ? { ...row, end_week: Number(e.target.value) || 1 } : row,
                      ),
                    )
                  }
                />
              </Field>
              <Field label="Cel bloku">
                <input
                  className={fieldClass}
                  value={block.goal}
                  onChange={(e) =>
                    setBlocks((current) =>
                      current.map((row, i) => (i === index ? { ...row, goal: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <Button
                tone="ghost"
                onClick={() => setBlocks((current) => current.filter((_, i) => i !== index))}
              >
                Usuń blok
              </Button>
            </div>
          ))}
        </div>
        <div className="mt-2">
          <Button
            tone="line"
            onClick={() =>
              setBlocks((current) => [
                ...current,
                { kind: "accumulation", start_week: 1, end_week: weeks, goal: "" },
              ])
            }
          >
            Dodaj blok
          </Button>
        </div>

        <h3 className="mt-6 font-semibold">Oś tygodni i progresja</h3>
        <p className="text-sm text-mute">
          Kolor = blok. Edytuj cel i progresję każdego tygodnia; deload mnoży obciążenie,
          sprawdzian oznacza tydzień testowy/startowy.
        </p>
        <div className="mt-3 grid gap-2 md:grid-cols-2 xl:grid-cols-3">
          {weekRows.map((week, index) => {
            const block = blockForWeek(blocks, week.week_no);
            const color = block ? BLOCK_COLORS[block.kind] : "#64748b";
            return (
              <div
                key={week.week_no}
                className="rounded-2xl border border-line bg-raised p-3"
                style={{ borderTop: `6px solid ${color}` }}
              >
                <p className="font-semibold">
                  Tydzień {week.week_no}
                  <span className="ml-2 text-xs font-medium text-mute">
                    {block ? BLOCK_LABELS[block.kind] : "bez bloku"} · od{" "}
                    {shiftDate(mondayOf(startDate), (week.week_no - 1) * 7)}
                  </span>
                </p>
                <p className="text-xs text-mute">{progressionLabel(week)}</p>
                <div className="mt-2 grid grid-cols-3 gap-2">
                  <Field label="+ pkt proc.">
                    <input
                      className={fieldClass}
                      type="number"
                      step="0.5"
                      value={week.percent_delta}
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index ? { ...row, percent_delta: Number(e.target.value) || 0 } : row,
                          ),
                        )
                      }
                    />
                  </Field>
                  <Field label="+ kg">
                    <input
                      className={fieldClass}
                      type="number"
                      step="0.5"
                      value={week.kg_delta}
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index ? { ...row, kg_delta: Number(e.target.value) || 0 } : row,
                          ),
                        )
                      }
                    />
                  </Field>
                  <Field label="Deload ×">
                    <input
                      className={fieldClass}
                      type="number"
                      step="0.05"
                      min="0.3"
                      max="1"
                      value={week.deload_factor ?? ""}
                      placeholder="—"
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index
                              ? {
                                  ...row,
                                  deload_factor: e.target.value ? Number(e.target.value) : null,
                                }
                              : row,
                          ),
                        )
                      }
                    />
                  </Field>
                  <Field label="Serie ±">
                    <input
                      className={fieldClass}
                      type="number"
                      value={week.sets_delta}
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index ? { ...row, sets_delta: Number(e.target.value) || 0 } : row,
                          ),
                        )
                      }
                    />
                  </Field>
                  <Field label="Powt. ±">
                    <input
                      className={fieldClass}
                      type="number"
                      value={week.reps_delta}
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index ? { ...row, reps_delta: Number(e.target.value) || 0 } : row,
                          ),
                        )
                      }
                    />
                  </Field>
                  <label className="flex items-end gap-2 pb-2 text-sm">
                    <input
                      type="checkbox"
                      checked={week.is_test}
                      onChange={(e) =>
                        setWeekRows((current) =>
                          current.map((row, i) =>
                            i === index ? { ...row, is_test: e.target.checked } : row,
                          ),
                        )
                      }
                    />
                    Sprawdzian
                  </label>
                </div>
                <Field label="Cel tygodnia">
                  <input
                    className={fieldClass}
                    value={week.goal}
                    onChange={(e) =>
                      setWeekRows((current) =>
                        current.map((row, i) => (i === index ? { ...row, goal: e.target.value } : row)),
                      )
                    }
                  />
                </Field>
              </div>
            );
          })}
        </div>

        <div className="mt-5 flex flex-wrap gap-2">
          <Button tone="line" disabled={busy} onClick={() => void create(false, false)}>
            Utwórz szkic
          </Button>
          <Button tone="line" disabled={busy} onClick={() => void create(true, false)}>
            Utwórz i wygeneruj sesje (szkic)
          </Button>
          <Button disabled={busy} onClick={() => void create(true, true)}>
            Utwórz, wygeneruj i opublikuj
          </Button>
        </div>
      </Card>

      {programs?.length === 0 ? (
        <Empty
          title="Brak programów"
          text="Utwórz pierwszy program powyżej: bloki, progresja i publikacja etapami w jednym miejscu."
        />
      ) : null}
      {programs?.map((program) => (
        <ProgramCard
          key={program.id}
          program={program}
          templates={templates}
          onChanged={reload}
        />
      ))}
    </div>
  );
}

function ProgramCard({
  program,
  templates,
  onChanged,
}: {
  program: Program;
  templates: WeekTemplate[];
  onChanged: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [busy, setBusy] = useState<string | null>(null);
  const [realization, setRealization] = useState<ProgramRealization | null>(null);
  const [shiftFrom, setShiftFrom] = useState(1);
  const [shiftWeeks, setShiftWeeks] = useState(1);
  const [locationSessionType, setLocationSessionType] = useState("additional");
  const [locationFields, setLocationFields] = useState<SessionFieldsValue>({
    ...defaultSessionFields,
    location_type: "public_gym",
    session_type: "additional",
  });
  const maxVolume = Math.max(1, ...program.week_rows.map((week) => week.planned_volume_reps));

  async function act(key: string, run: () => Promise<string>) {
    setBusy(key);
    try {
      feedback.toast(await run());
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Operacja nie powiodła się.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="text-xl font-semibold">{program.name}</h3>
          <p className="text-sm text-mute">
            {program.athlete_name ?? "Grupa"} · {program.weeks} tygodni · {program.start_date} –{" "}
            {program.end_date} · widoczność:{" "}
            {program.visibility === "block" ? "cały blok" : "+14 dni"}
          </p>
        </div>
        <Badge tone={program.status === "published" ? "good" : "warn"}>
          {program.status === "published" ? "Opublikowany" : "Szkic"}
        </Badge>
      </div>

      {/* Oś bloków */}
      <div className="mt-4 flex overflow-hidden rounded-2xl border border-line">
        {program.blocks.map((block) => (
          <div
            key={block.id}
            className="min-w-0 p-2.5"
            style={{
              flexGrow: block.end_week - block.start_week + 1,
              backgroundColor: `${BLOCK_COLORS[block.kind as BlockKind] ?? "#64748b"}22`,
              borderTop: `6px solid ${BLOCK_COLORS[block.kind as BlockKind] ?? "#64748b"}`,
            }}
          >
            <p className="truncate text-sm font-bold">{block.name}</p>
            <p className="text-xs text-mute">
              tyg. {block.start_week}–{block.end_week} ·{" "}
              {block.status === "published"
                ? "opublikowany"
                : block.status === "cancelled"
                  ? "anulowany"
                  : "szkic"}
            </p>
            {block.goal ? <p className="truncate text-xs text-mute">{block.goal}</p> : null}
          </div>
        ))}
      </div>

      {/* Oś tygodni z podglądem obciążenia */}
      <div className="mt-3 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {program.week_rows.map((week) => {
          const block = program.blocks.find((row) => row.id === week.block_id);
          const color = block ? BLOCK_COLORS[block.kind as BlockKind] : "#64748b";
          return (
            <div
              key={week.week_no}
              className="rounded-xl border border-line bg-raised p-2.5"
              style={{ borderLeft: `5px solid ${color}` }}
            >
              <p className="text-sm font-bold">
                Tydzień {week.week_no}
                {week.is_test ? <span className="ml-1 text-accent-text">· sprawdzian</span> : null}
              </p>
              <p className="text-xs text-mute">
                {week.week_start} · {week.planned_sessions} sesji
                {week.goal ? ` · ${week.goal}` : ""}
              </p>
              <div className="mt-1.5 h-2 overflow-hidden rounded-full bg-line/60">
                <div
                  className="h-full rounded-full"
                  style={{
                    width: `${Math.round((week.planned_volume_reps / maxVolume) * 100)}%`,
                    backgroundColor: color,
                  }}
                />
              </div>
              <p className="mt-1 text-[11px] text-faint">
                obciążenie: {week.planned_volume_reps} powt. w planach
              </p>
            </div>
          );
        })}
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        <Button
          tone="line"
          disabled={busy != null}
          onClick={() =>
            void act("generate", async () => {
              const result = await api<{ created: number; skipped_weeks: number }>(
                `/programs/${program.id}/generate`,
                {
                  method: "POST",
                  body: JSON.stringify({
                    template_id: program.template_id ?? templates[0]?.id ?? null,
                    publish: false,
                  }),
                },
              );
              return `Wygenerowano ${result.created} sesji (pominięte tygodnie: ${result.skipped_weeks}).`;
            })
          }
        >
          Generuj sesje z szablonu
        </Button>
        <Button
          disabled={busy != null}
          onClick={() =>
            void act("publish", async () => {
              await api(`/programs/${program.id}/publish`, {
                method: "POST",
                body: JSON.stringify({}),
              });
              return "Program opublikowany — zawodnicy dostali powiadomienie.";
            })
          }
        >
          Publikuj cały program
        </Button>
        <Button
          tone="line"
          disabled={busy != null}
          onClick={() =>
            void act("realization", async () => {
              const data = await api<ProgramRealization>(
                `/programs/${program.id}/realization`,
              );
              setRealization(data);
              return `Realizacja: ${data.done}/${data.planned} sesji (${data.completion_percent}%).`;
            })
          }
        >
          Realizacja
        </Button>
        <Button
          tone="ghost"
          disabled={busy != null}
          onClick={() =>
            void act("visibility", async () => {
              const next = program.visibility === "block" ? "14_days" : "block";
              await api(`/programs/${program.id}`, {
                method: "PATCH",
                body: JSON.stringify({ visibility: next }),
              });
              return next === "block"
                ? "Widoczność: cały opublikowany blok."
                : "Widoczność: sesje do 14 dni w przód.";
            })
          }
        >
          Zmień widoczność
        </Button>
      </div>

      {/* Publikacja etapami + anulowanie bloku */}
      <div className="mt-3 grid gap-2 sm:grid-cols-2">
        {program.blocks.map((block) => (
          <div
            key={block.id}
            className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line p-3"
          >
            <p className="text-sm font-semibold">
              {block.name} (tyg. {block.start_week}–{block.end_week})
            </p>
            <div className="flex gap-2">
              {block.status === "draft" ? (
                <Button
                  tone="line"
                  disabled={busy != null}
                  onClick={() =>
                    void act(`publish-${block.id}`, async () => {
                      await api(`/programs/${program.id}/publish`, {
                        method: "POST",
                        body: JSON.stringify({ block_id: block.id }),
                      });
                      return `Opublikowano blok „${block.name}”.`;
                    })
                  }
                >
                  Publikuj blok
                </Button>
              ) : null}
              {block.status !== "cancelled" ? (
                <Button
                  tone="danger"
                  disabled={busy != null}
                  onClick={() =>
                    void feedback
                      .confirm(
                        `Anulować przyszłe sesje bloku „${block.name}”? Historia zostaje, przyszłe przypisania trafią do archiwum.`,
                      )
                      .then((ok) => {
                        if (!ok) return;
                        void act(`cancel-${block.id}`, async () => {
                          const result = await api<{ archived: number }>(
                            `/programs/${program.id}/cancel-block`,
                            {
                              method: "POST",
                              body: JSON.stringify({ block_id: block.id }),
                            },
                          );
                          return `Anulowano blok — zarchiwizowano ${result.archived} przyszłych sesji.`;
                        });
                      })
                  }
                >
                  Anuluj blok
                </Button>
              ) : null}
            </div>
          </div>
        ))}
      </div>

      {/* Operacje zbiorcze */}
      <div className="mt-4 grid gap-4 lg:grid-cols-2">
        <div className="rounded-2xl border border-line bg-raised p-4">
          <p className="font-semibold">Przesuń tydzień programu</p>
          <div className="mt-2 grid grid-cols-3 items-end gap-2">
            <Field label="Od tygodnia">
              <input
                className={fieldClass}
                type="number"
                min={1}
                max={program.weeks}
                value={shiftFrom}
                onChange={(e) => setShiftFrom(Number(e.target.value) || 1)}
              />
            </Field>
            <Field label="O tygodni">
              <input
                className={fieldClass}
                type="number"
                min={-4}
                max={4}
                value={shiftWeeks}
                onChange={(e) => setShiftWeeks(Number(e.target.value) || 0)}
              />
            </Field>
            <Button
              tone="line"
              disabled={busy != null || shiftWeeks === 0}
              onClick={() =>
                void act("shift", async () => {
                  const result = await api<{ moved: number }>(
                    `/programs/${program.id}/shift-week`,
                    {
                      method: "POST",
                      body: JSON.stringify({ from_week: shiftFrom, shift_weeks: shiftWeeks }),
                    },
                  );
                  return `Przesunięto ${result.moved} sesji o ${shiftWeeks} tygodni.`;
                })
              }
            >
              Przesuń
            </Button>
          </div>
        </div>
        <div className="rounded-2xl border border-line bg-raised p-4">
          <p className="font-semibold">Zmień miejsce typu sesji</p>
          <div className="mt-2 grid gap-2">
            <Field label="Typ sesji">
              <select
                className={fieldClass}
                value={locationSessionType}
                onChange={(e) => setLocationSessionType(e.target.value)}
              >
                {SESSION_TYPES.map((type) => (
                  <option key={type} value={type}>
                    {SESSION_TYPE_LABELS[type]}
                  </option>
                ))}
              </select>
            </Field>
            <SessionFieldsPicker value={locationFields} onChange={setLocationFields} compact />
            <Button
              tone="line"
              disabled={busy != null}
              onClick={() =>
                void act("location", async () => {
                  const result = await api<{ updated: number }>(
                    `/programs/${program.id}/change-location`,
                    {
                      method: "POST",
                      body: JSON.stringify({
                        session_type: locationSessionType,
                        location_type: locationFields.location_type,
                        location_name: locationFields.location_name,
                        starts_at_time: locationFields.starts_at_time || null,
                      }),
                    },
                  );
                  return `Zmieniono miejsce ${result.updated} sesji na ${LOCATION_LABELS[locationFields.location_type as keyof typeof LOCATION_LABELS]}.`;
                })
              }
            >
              Zmień miejsce sesji
            </Button>
          </div>
        </div>
      </div>

      {realization ? (
        <div className="mt-4 rounded-2xl border border-line bg-raised p-4">
          <p className="font-semibold">
            Realizacja: {realization.done}/{realization.planned} wykonane (
            {realization.completion_percent}%) · pominięte {realization.missed} · dodatkowe
            własne {realization.extra_sessions}
          </p>
          <div className="mt-2 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
            {realization.week_rows.map((week) => (
              <p key={week.week_no} className="text-sm text-mute">
                Tydzień {week.week_no}: wykonane {week.done}, pominięte {week.missed},
                nadchodzące {week.upcoming}
              </p>
            ))}
          </div>
        </div>
      ) : null}
    </Card>
  );
}

/** Zawodnik: karta bieżącego programu — blok, tydzień, odliczanie. */
export function MyProgramCard() {
  const [data, setData] = useState<MyProgram | null>(null);
  useEffect(() => {
    let live = true;
    api<MyProgram>("/programs/me/current")
      .then((next) => {
        if (live) setData(next);
      })
      .catch(() => {
        if (live) setData({ program: null });
      });
    return () => {
      live = false;
    };
  }, []);
  const program = data?.program;
  if (!program) return null;
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-xs font-bold tracking-wide text-accent-text uppercase">
            Program treningowy
          </p>
          <h2 className="text-xl font-semibold">{program.name}</h2>
          <p className="text-sm text-mute">
            Tydzień {program.current_week} z {program.weeks}
            {program.block
              ? ` · blok: ${program.block.name} (tyg. ${program.block.start_week}–${program.block.end_week})`
              : ""}
            {program.week_goal ? ` · cel: ${program.week_goal}` : ""}
          </p>
          {program.block?.goal ? (
            <p className="text-sm text-mute">Cel bloku: {program.block.goal}</p>
          ) : null}
        </div>
        {program.days_to_test != null ? (
          <div className="rounded-2xl bg-raised px-4 py-3 text-center">
            <p className="text-2xl font-black text-accent-text">{program.days_to_test}</p>
            <p className="text-xs text-mute">
              dni do sprawdzianu
              {program.next_test_date ? ` (${program.next_test_date})` : ""}
            </p>
          </div>
        ) : null}
      </div>
      <div className="mt-3 h-2 overflow-hidden rounded-full bg-line/60">
        <div
          className="h-full rounded-full bg-accent"
          style={{ width: `${Math.round((program.current_week / program.weeks) * 100)}%` }}
        />
      </div>
    </Card>
  );
}
