"use client";

import { useState } from "react";
import { tabListKeyDown } from "@/components/tabs";
import { Banner, Button, Card, Empty, Icon, PageTitle, Pending } from "@/components/ui";
import { Modal } from "@/components/modal";
import { SessionBadge } from "@/components/sessions";
import { AnimatedNumber, ConfettiBurst, Medal } from "@/components/premium";
import { CoachContactCard } from "@/components/messages";
import { MyProgramCard } from "@/components/programs";
import { adjustKg, formatKg, shiftDate, todayIso, weekdayPl } from "@/lib/format";
import { useFlags } from "@/lib/flags-context";
import { lifts, t } from "@/lib/i18n/pl";
import { OwnTrainingCard } from "./own-training";
import { AthleteTrainingScheduleCard } from "./training-schedule-card";
import { useToday } from "./use-today";

export function TodayScreen() {
  const {
    schedule, drafts, setDrafts, wellbeing, setWellbeing, notes, setNotes, streak,
    error, info, candidates, celebrate, earned, pending, saving, saved,
    selectedAssignment, selectSession, loggedIds, markLogged, program, readOnly,
    reload, requestPlan, patchSet, save, confirm,
  } = useToday();
  const { flags } = useFlags();
  const [logging, setLogging] = useState<number | null>(null);
  const [finishOpen, setFinishOpen] = useState(false);
  const [moreOpen, setMoreOpen] = useState(false);
  const [started, setStarted] = useState(false);

  if (pending) return <Pending />;
  const todaySessions = schedule?.sessions.filter((item) => item.date === todayIso()) ?? [];
  const session = todaySessions.find((item) => item.assignment_id === selectedAssignment) ?? todaySessions[0] ?? null;
  const tomorrowSessions = schedule?.sessions.filter((item) => item.date === shiftDate(todayIso(), 1)) ?? [];
  const tomorrow = tomorrowSessions[0];
  const doneCount = drafts.filter((d) => d.skipped || loggedIds.has(d.item.item_id)).length;
  const progress = drafts.length ? Math.round((doneCount / drafts.length) * 100) : 0;
  const nextIndex = drafts.findIndex((d) => !d.skipped && !loggedIds.has(d.item.item_id));
  const draft = logging != null ? drafts[logging] : null;

  return (
    <div className="flex flex-col gap-4">
      <ConfettiBurst active={celebrate} />
      <PageTitle title={t.today} hint={session ? weekdayPl(session.date) : undefined}
        action={<Button tone="line" onClick={() => setMoreOpen(true)}><Icon name="more" /> Więcej</Button>} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      {earned.map((item) => <Banner key={item.id} kind="ok">{item.name}. {item.description}</Banner>)}
      {candidates.map((candidate) => (
        <Card key={candidate.log_set_id} className="flex flex-wrap items-center gap-3">
          <p className="flex items-center gap-2 text-lg font-bold">
            <Medal place={1} /> Nowy rekord — {lifts[candidate.lift] ?? candidate.lift}: <AnimatedNumber value={candidate.weight_kg} suffix=" kg" />
          </p>
          <Button onClick={() => void confirm(candidate)}>{t.confirmPr}</Button>
        </Card>
      ))}

      {!session ? (
        <Empty
          title="Brak zajęć dziś"
          text={tomorrow ? `Dzień regeneracji. Jutro czeka: ${tomorrow.plan_name}.` : `Dzień regeneracji. Plan na jutro zobaczysz dziś o ${flags.plan_tomorrow_hour}:00, jeśli trener go przypisze.`}
          action={!readOnly ? "Poproś o plan" : undefined}
          onAction={!readOnly ? () => void requestPlan() : undefined}
        />
      ) : (
        <>
          {todaySessions.length > 1 ? (
            <div className="scrollbar-none flex gap-2 overflow-x-auto" role="tablist" onKeyDown={tabListKeyDown} aria-label="Sesje na dziś">
              {todaySessions.map((row) => (
                <button key={row.assignment_id} type="button" role="tab" aria-selected={session.assignment_id === row.assignment_id} tabIndex={session.assignment_id === row.assignment_id ? 0 : -1}
                  onClick={() => selectSession(row)}
                  className={`min-h-12 shrink-0 rounded-full px-4 text-sm font-semibold ${session.assignment_id === row.assignment_id ? "bg-accent text-on-accent" : "border border-line text-mute"}`}>
                  {row.plan_name}
                </button>
              ))}
            </div>
          ) : null}

          <div role="tabpanel" aria-label={`Sesja: ${session.plan_name}`} className="flex flex-col gap-4">
          <Card className="rounded-[28px] p-5 sm:p-6">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="text-xs font-bold tracking-wide text-accent-text uppercase">{program ? `Program · tydzień ${program.current_week}/${program.weeks}` : "Plan na dziś"}</p>
                <h2 className="mt-1 text-3xl font-extrabold tracking-tight">{program?.name ?? session.plan_name}</h2>
                <div className="mt-2"><SessionBadge meta={session} /></div>
                {session.plan_notes ? <p className="mt-2 text-sm text-mute">{session.plan_notes}</p> : null}
              </div>
              {streak != null ? (
                <div className="rounded-2xl border border-accent/40 bg-accent/10 px-4 py-3 text-center">
                  <p className="text-2xl leading-none font-black text-accent-text">{streak}</p>
                  <p className="mt-1 text-[11px] font-bold tracking-wide text-mute uppercase">seria dni</p>
                </div>
              ) : null}
            </div>
            <div className="mt-5">
              <div className="flex justify-between text-xs font-semibold text-mute">
                <span>Postęp treningu</span><span>{doneCount}/{drafts.length} ćwiczeń · {progress}%</span>
              </div>
              <div className="mt-2 h-2.5 overflow-hidden rounded-full bg-line/60" role="progressbar" aria-valuenow={progress} aria-valuemin={0} aria-valuemax={100} aria-label="Postęp treningu">
                <div className="h-full rounded-full bg-accent transition-[width] duration-500" style={{ width: `${progress}%` }} />
              </div>
            </div>
            <Button
              className="mt-5 min-h-14 w-full text-base sm:w-auto sm:px-10"
              disabled={readOnly}
              onClick={() => {
                setStarted(true);
                if (nextIndex >= 0) setLogging(nextIndex);
                else setFinishOpen(true);
              }}
            >
              ▶ {saved ? "Popraw trening" : doneCount > 0 ? "Kontynuuj trening" : "Trenuj"}
            </Button>
            {readOnly ? <p className="mt-2 text-xs text-faint">Podgląd jako zawodnik — tylko odczyt.</p> : null}
          </Card>

          <section aria-label="Ćwiczenia" className="flex flex-col gap-2">
            <h2 className="px-1 text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">Ćwiczenia <span className="text-sm font-bold text-mute">({drafts.length})</span></h2>
            {drafts.map((row, index) => {
              const done = loggedIds.has(row.item.item_id);
              const status = row.skipped ? "Pominięte" : done ? "Zalogowane" : index === nextIndex && started ? "Następne" : "Do wykonania";
              const dot = row.skipped ? "bg-faint text-faint" : done ? "bg-good text-good" : index === nextIndex ? "bg-accent text-accent" : "bg-line text-line";
              return (
                <div key={row.item.item_id} className="app-card flex min-h-16 items-center gap-3 rounded-2xl border border-line bg-card px-4 py-3">
                  <span aria-hidden className={`status-dot h-2.5 w-2.5 shrink-0 rounded-full ${dot}`} />
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-bold">{row.item.exercise_name}</p>
                    <p className="truncate text-sm text-mute">
                      {row.item.section === "warmup" ? "Rozgrzewka · " : ""}{row.item.sets} × {row.item.reps}
                      {row.item.set_loads?.length
                        ? ` · ${row.item.set_loads.map((value, i) => row.item.set_load_types?.[i] === "percent" ? `${value}%${row.item.set_resolved_kg?.[i] != null ? ` = ${formatKg(row.item.set_resolved_kg[i]!)} kg` : ""}` : `${formatKg(value)} kg`).join(" / ")}`
                        : row.item.load_type === "percent"
                          ? ` · ${row.item.load_value}% ${row.item.source_name ?? "rekordu"}${row.item.resolved_kg != null ? ` = ${formatKg(row.item.resolved_kg)} kg` : ""}`
                          : ` · ${formatKg(row.item.load_value)} kg`}
                      {" · "}{status}
                    </p>
                  </div>
                  <Button tone={done ? "line" : "accent"} disabled={readOnly} onClick={() => setLogging(index)}>
                    {done ? "Popraw" : "Loguj"}
                  </Button>
                </div>
              );
            })}
          </section>

          <Button tone="line" className="min-h-12" disabled={readOnly} onClick={() => setFinishOpen(true)}>
            {saved ? "Zapisano — zakończ / popraw" : "Zakończ i zapisz trening"}
          </Button>
          {tomorrow ? <p className="text-sm text-mute">Jutro: <strong className="text-paper">{tomorrow.plan_name}</strong></p> : null}
          </div>
        </>
      )}

      <AthleteTrainingScheduleCard />

      {/* Szybkie logowanie serii — jeden arkusz na ćwiczenie. */}
      <Modal open={draft != null} onClose={() => setLogging(null)} title={draft?.item.exercise_name ?? "Serie"}
        hint={draft ? `${draft.item.sets} × ${draft.item.reps}${draft.item.load_type === "percent" ? ` · ${draft.item.load_value}% ${draft.item.source_name ?? "rekordu"}${draft.item.resolved_kg != null ? ` = ${formatKg(draft.item.resolved_kg)} kg` : ""}` : ""}${draft.item.previous ? ` · poprzednio ${formatKg(draft.item.previous.weight_kg)} kg × ${draft.item.previous.reps} (${draft.item.previous.date})` : ""}` : undefined}
        icon="today" wide>
        {draft && logging != null ? (
          <div className="flex flex-col gap-4">
            {draft.item.notes ? <p className="text-sm text-mute">{draft.item.notes}</p> : null}
            {draft.item.load_type === "percent" && draft.item.resolved_kg == null ? (
              <Banner kind="warn">Brak rekordu — plan pokazuje tylko procent. Wpisz faktyczny ciężar serii.</Banner>
            ) : null}
            <label className="flex min-h-12 items-center gap-2 text-sm font-semibold">
              <input type="checkbox" checked={draft.skipped} disabled={readOnly}
                onChange={(e) => setDrafts((cur) => cur.map((row, i) => (i === logging ? { ...row, skipped: e.target.checked } : row)))} />
              {t.skip} to ćwiczenie
            </label>
            {!draft.skipped ? draft.sets.map((set, setIndex) => (
              <div key={setIndex} className="rounded-2xl border border-line p-3">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="w-8 font-bold text-mute">{setIndex + 1}.</span>
                  <Button tone="line" disabled={readOnly} onClick={() => patchSet(logging, setIndex, { weight: String(adjustKg(Number(set.weight.replace(",", ".")) || 0, -1)).replace(".", ",") })}>−2,5</Button>
                  <input aria-label={`${t.kg} seria ${setIndex + 1}`} inputMode="decimal" placeholder="kg" disabled={readOnly}
                    className="min-h-12 w-24 rounded-xl border border-line bg-ink px-2 text-center text-lg font-semibold"
                    value={set.weight} onChange={(e) => patchSet(logging, setIndex, { weight: e.target.value })} />
                  <Button tone="line" disabled={readOnly} onClick={() => patchSet(logging, setIndex, { weight: String(adjustKg(Number(set.weight.replace(",", ".")) || 0, 1)).replace(".", ",") })}>+2,5</Button>
                  <span className="flex items-center gap-1">
                    <Button tone="line" disabled={readOnly} aria-label="Mniej powtórzeń" onClick={() => patchSet(logging, setIndex, { reps: String(Math.max(1, (Number(set.reps) || 1) - 1)) })}>−</Button>
                    <input aria-label={`Powtórzenia seria ${setIndex + 1}`} inputMode="numeric" disabled={readOnly}
                      className="min-h-12 w-14 rounded-xl border border-line bg-ink px-2 text-center font-semibold"
                      value={set.reps} onChange={(e) => patchSet(logging, setIndex, { reps: e.target.value })} />
                    <Button tone="line" disabled={readOnly} aria-label="Więcej powtórzeń" onClick={() => patchSet(logging, setIndex, { reps: String((Number(set.reps) || 0) + 1) })}>+</Button>
                  </span>
                  <span className="flex flex-wrap gap-1" role="group" aria-label={`Wynik serii ${setIndex + 1}`}>
                    <Button tone={!set.skipped && set.success ? "accent" : "line"} disabled={readOnly} onClick={() => patchSet(logging, setIndex, { success: true, skipped: false })}>Udana</Button>
                    <Button tone={!set.skipped && !set.success ? "accent" : "line"} disabled={readOnly} onClick={() => patchSet(logging, setIndex, { success: false, skipped: false })}>Nieudana</Button>
                    <Button tone={set.skipped ? "accent" : "line"} disabled={readOnly} onClick={() => patchSet(logging, setIndex, { skipped: true })}>Pominięta</Button>
                  </span>
                </div>
                <details className="mt-2">
                  <summary className="min-h-12 cursor-pointer py-2 text-sm font-semibold text-mute">RIR/RPE, notatka</summary>
                  <div className="flex flex-wrap gap-3 pb-1">
                    {([["rir", "RIR"], ["rpe", t.rpe]] as const).map(([key, label]) => (
                      <label key={key} className="text-sm text-mute">{label}
                        <input className="ml-2 w-16 rounded-xl border border-line bg-ink px-2 py-2" inputMode="decimal" disabled={readOnly}
                          value={set[key]} onChange={(e) => patchSet(logging, setIndex, { [key]: e.target.value })} />
                      </label>
                    ))}
                    <input aria-label="Notatka do serii" placeholder="Notatka" disabled={readOnly}
                      className="min-h-12 w-40 rounded-xl border border-line bg-ink px-2 text-sm"
                      value={set.note} onChange={(e) => patchSet(logging, setIndex, { note: e.target.value })} />
                  </div>
                </details>
              </div>
            )) : null}
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => {
                markLogged(draft.item.item_id);
                const next = drafts.findIndex((row, i) => i > logging && !row.skipped && !loggedIds.has(row.item.item_id));
                if (next >= 0) setLogging(next); else { setLogging(null); setFinishOpen(true); }
              }}>Gotowe — następne</Button>
              <Button tone="ghost" onClick={() => setLogging(null)}>Zamknij</Button>
            </div>
          </div>
        ) : null}
      </Modal>

      <Modal open={finishOpen} onClose={() => { if (!saving) setFinishOpen(false); }} title="Zakończ trening" hint="Ocena samopoczucia po treningu i notatka dla trenera." icon="check">
        <div className="flex flex-col gap-4">
          <div>
            <p className="mb-1 text-sm font-semibold text-mute">Samopoczucie po treningu</p>
            <p className="mb-2 text-xs text-faint">Skala 1–5: 1 = słabe, 5 = świetne. To ocena po treningu, nie poranny check-in.</p>
            <div className="flex gap-2" role="group" aria-label="Samopoczucie po treningu, skala 1 do 5">
              {[1, 2, 3, 4, 5].map((value) => (
                <button key={value} type="button" aria-pressed={wellbeing === value} aria-label={`Samopoczucie ${value} z 5`} onClick={() => setWellbeing(value)}
                  className={`min-h-12 min-w-12 rounded-xl font-bold ${wellbeing === value ? "bg-accent text-on-accent" : "border border-line"}`}>{value}</button>
              ))}
            </div>
          </div>
          <label className="flex flex-col gap-1 text-sm text-mute">{t.note}
            <textarea className="min-h-24 rounded-2xl border border-line bg-ink p-3 text-paper" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </label>
          {error ? <Banner kind="error">{error}</Banner> : null}
          <Button disabled={saving || readOnly} onClick={() => void save().then((ok) => { if (ok) setFinishOpen(false); })}>
            {saving ? t.loading : saved ? "Zapisz poprawki" : t.save}
          </Button>
        </div>
      </Modal>

      <Modal open={moreOpen} onClose={() => setMoreOpen(false)} title="Więcej" hint="Program, własny trening i kontakt z trenerem." icon="more" wide>
        <div className="flex flex-col gap-4">
          <MyProgramCard />
          {!readOnly ? <OwnTrainingCard onAdded={() => void reload()} /> : null}
          <CoachContactCard />
          <Button tone="line" onClick={() => void reload()}>Odśwież plan</Button>
        </div>
      </Modal>
    </div>
  );
}
