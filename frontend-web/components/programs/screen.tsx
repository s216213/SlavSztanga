"use client";

import { PremiumDatePicker } from "@/components/date-picker";
import { Modal } from "@/components/modal";
import { Banner, Button, Empty, Field, Icon, Pending, fieldClass } from "@/components/ui";
import { mondayOf } from "@/lib/calendar";
import { shiftDate } from "@/lib/format";
import { BLOCK_COLORS, BLOCK_KINDS, BLOCK_LABELS, blockForWeek, defaultWeeks, progressionLabel, type BlockKind } from "@/lib/programs";
import { ProgramCard } from "./program-card";
import { useProgramsScreen } from "./use-programs-screen";

export function ProgramsScreen() {
  const {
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
  } = useProgramsScreen();

  if (!programs && !error) return <Pending />;

  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Plany długoterminowe
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
              Programy i bloki
            </h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              Program miesięczny / wielomiesięczny: bloki akumulacja → intensyfikacja →
              deload → start, progresja tygodni i publikacja etapami.
            </p>
          </div>
          <div className="flex items-center gap-3">
            <div className="min-w-[76px] rounded-2xl border border-accent/40 bg-accent/10 px-3.5 py-3 text-center shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]">
              <p className="text-2xl leading-none font-black tracking-tight text-accent-text tabular-nums">
                {programs?.length ?? 0}
              </p>
              <p className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">Programy</p>
            </div>
            <Button onClick={() => { setError(null); setCreatorOpen(true); }}>
              <Icon name="plus" />
              Nowy program
            </Button>
          </div>
        </div>
      </header>
      {error && !creatorOpen ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}

      <Modal
        open={creatorOpen}
        onClose={() => { if (!busy) setCreatorOpen(false); }}
        icon="progress"
        wide
        title="Kreator programu"
        hint="Bloki i progresja tygodni wypełnią się automatycznie — poprawisz je przed utworzeniem."
      >
        {error ? (
          <div className="mb-4">
            <Banner kind="error">{error}</Banner>
          </div>
        ) : null}
        <p className="text-sm text-mute">
          Wybierz długość, zawodnika albo grupę i szablon tygodnia bazowego. Bloki i progresja
          tygodni wypełnią się automatycznie (akumulacja → intensyfikacja → deload → start),
          możesz je poprawić przed utworzeniem.
        </p>
        <div className="mt-4 grid gap-3 sm:grid-cols-2">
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
            <PremiumDatePicker value={startDate} onChange={(value) => setStartDate(mondayOf(value))} />
          </Field>
          <Field label="Zawodnik (opcjonalnie)">
            <select className={fieldClass} value={athleteId} onChange={(e) => setAthleteId(e.target.value)}>
              <option value="">—</option>
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Grupa (opcjonalnie)">
            <select className={fieldClass} value={groupId} onChange={(e) => setGroupId(e.target.value)}>
              <option value="">—</option>
              {groups.map((group) => (
                <option key={group.id} value={group.id}>
                  {group.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Zawody docelowe (opcjonalnie)">
            <select className={fieldClass} value={targetEventId} onChange={(e) => selectTargetEvent(e.target.value)}>
              <option value="">— bez zawodów docelowych —</option>
              {events.map((event) => (
                <option key={event.id} value={event.id}>
                  {event.name} ({event.starts_at.slice(0, 10)})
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
              className="grid items-end gap-2 rounded-2xl border border-line bg-ink/40 p-3 sm:grid-cols-2"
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
        <div className="mt-3 grid gap-2">
          {weekRows.map((week, index) => {
            const block = blockForWeek(blocks, week.week_no);
            const color = block ? BLOCK_COLORS[block.kind] : "#64748b";
            return (
              <details
                key={week.week_no}
                className="group rounded-2xl border border-line bg-ink/40"
                style={{ borderLeft: `6px solid ${color}` }}
              >
                <summary className="flex min-h-11 cursor-pointer list-none flex-wrap items-center gap-x-2 gap-y-0.5 px-3.5 py-2.5 [&::-webkit-details-marker]:hidden">
                  <span className="font-extrabold tracking-[-0.01em]">Tydzień {week.week_no}</span>
                  <span className="text-xs font-medium text-mute">
                    {block ? BLOCK_LABELS[block.kind] : "bez bloku"} · od{" "}
                    {shiftDate(mondayOf(startDate), (week.week_no - 1) * 7)}
                  </span>
                  <span className="ml-auto text-xs font-semibold text-accent-text">
                    {progressionLabel(week)}
                  </span>
                  <span aria-hidden className="text-mute transition-transform group-open:rotate-180">▾</span>
                </summary>
                <div className="px-3.5 pb-3.5">
                <div className="mt-2 grid grid-cols-2 gap-2 sm:grid-cols-3">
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
                  <label className="flex min-h-11 items-center gap-2 text-sm font-semibold">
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
              </details>
            );
          })}
        </div>

        <div className="mt-5 flex flex-wrap gap-2">
          <Button disabled={busy} onClick={() => void create(true, true)}>
            {busy ? "Tworzenie…" : "Utwórz, wygeneruj i opublikuj"}
          </Button>
          <Button tone="line" disabled={busy} onClick={() => void create(true, false)}>
            Utwórz i wygeneruj sesje (szkic)
          </Button>
          <Button tone="line" disabled={busy} onClick={() => void create(false, false)}>
            Utwórz szkic
          </Button>
          <Button tone="ghost" disabled={busy} onClick={() => setCreatorOpen(false)}>
            Anuluj
          </Button>
        </div>
      </Modal>

      <div className="flex items-end gap-4 px-1">
        <div className="min-w-0">
          <p className="text-[11px] font-black tracking-[0.2em] text-accent-text uppercase">Biblioteka</p>
          <h3 className="mt-1 text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">Twoje programy</h3>
        </div>
        <span aria-hidden className="mb-2 hidden h-px flex-1 bg-[linear-gradient(90deg,var(--line),transparent)] sm:block" />
      </div>
      {programs?.length === 0 ? (
        <Empty
          title="Brak programów"
          text="Utwórz pierwszy program: bloki, progresja i publikacja etapami w jednym miejscu."
          action="Nowy program"
          onAction={() => { setError(null); setCreatorOpen(true); }}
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
