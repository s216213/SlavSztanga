"use client";

import { useCallback, useEffect, useState } from "react";
import { Badge, Banner, Button, Field, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api, readView } from "@/lib/api";
import type { StartPlan } from "@/lib/types";
import { kgText, parseKg, BarbellPlates } from "./plates";

const LIFTS = [
  { key: "snatch", label: "Rwanie" },
  { key: "clean_and_jerk", label: "Podrzut" },
] as const;

type LiftKey = (typeof LIFTS)[number]["key"];

type StepDraft = {
  lift: LiftKey;
  kind: "attempt";
  weight: string;
  reps: string;
  minutes: string;
};

function draftsFromPlan(plan: StartPlan): StepDraft[] {
  return plan.steps.filter((step) => step.kind === "attempt").map((step) => ({
    lift: step.lift as LiftKey,
    kind: "attempt",
    weight: String(step.weight_kg).replace(".", ","),
    reps: String(step.reps),
    minutes: step.minutes_before == null ? "" : String(step.minutes_before),
  }));
}

function draftsFromSuggestion(plan: StartPlan): StepDraft[] {
  const drafts: StepDraft[] = [];
  for (const suggestion of plan.suggestions) {
    const lift = suggestion.lift as LiftKey;
    for (const attempt of suggestion.attempts_kg) {
      drafts.push({ lift, kind: "attempt", weight: String(attempt), reps: "1", minutes: "" });
    }
  }
  return drafts;
}

function StepTimeline({ plan, competitionDay = false }: { plan: StartPlan; competitionDay?: boolean }) {
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      {LIFTS.map(({ key, label }) => {
        const attempts = plan.steps.filter((step) => step.lift === key && step.kind === "attempt");
        const suggestion = plan.suggestions.find((row) => row.lift === key);
        return (
          <div key={key} className="rounded-2xl border border-line bg-raised/60 p-4">
            <p className="font-bold">{label}</p>
            {suggestion ? <p className="mt-1 text-xs text-faint">{suggestion.rationale}</p> : null}
            {attempts.length ? (
              <>
                <p className="mt-3 text-xs font-semibold tracking-wide text-mute uppercase">Kolejność podejść</p>
                <ol className="mt-2 grid gap-3">
                  {attempts.map((step, index) => (
                    <li key={index} className="rounded-xl border border-line bg-card p-3">
                      <p className="text-sm">
                        <span className={`font-black text-accent-text ${competitionDay ? "text-2xl" : ""}`}>Próba {index + 1}: {kgText(step.weight_kg)} kg</span>
                        {index === 0 ? <span className="text-faint"> · deklarowana</span> : null}
                      </p>
                      {competitionDay ? (
                        <p className="mt-1 text-xs text-faint">Ciężar na pomoście ustawia obsługa — skup się na podejściu.</p>
                      ) : (
                        <div className="mt-2 overflow-x-auto pb-1">
                          <BarbellPlates kg={step.weight_kg} barKg={plan.bar_kg} collarKg={plan.collar_kg} compact />
                        </div>
                      )}
                    </li>
                  ))}
                </ol>
              </>
            ) : (
              <p className="mt-2 text-sm text-mute">
                Brak zapisanych prób.
                {suggestion?.attempts_kg.length
                  ? ` Podpowiedź: ${suggestion.attempts_kg.map((kg) => kgText(kg)).join(" / ")} kg.`
                  : ""}
              </p>
            )}
          </div>
        );
      })}
    </div>
  );
}

/**
 * Plan startu jednego zawodnika na wydarzeniu. Trener edytuje (próby,
 * gryf, zaciski), zawodnik widzi własny plan. W dniu startu tryb
 * bez talerzy: tylko kolejność i ciężary podejść, dużym drukiem.
 */
export function StartPlanPanel({
  eventId,
  athleteId,
  canManage,
  startsAt,
}: {
  eventId: string;
  athleteId: string;
  canManage: boolean;
  /** Początek zawodów — w dniu startu tryb bez talerzy włącza się sam. */
  startsAt?: string;
}) {
  const feedback = useFeedback();
  const [plan, setPlan] = useState<StartPlan | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [drafts, setDrafts] = useState<StepDraft[]>([]);
  const [bar, setBar] = useState(20);
  const [collars, setCollars] = useState(true);
  const [notes, setNotes] = useState("");
  const [busy, setBusy] = useState(false);
  const isStartDay = startsAt
    ? new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Warsaw" }).format(new Date(startsAt)) ===
      new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Warsaw" }).format(new Date())
    : false;
  const [competitionDay, setCompetitionDay] = useState(isStartDay);
  const readOnly = readView() != null;

  const load = useCallback(() => {
    api<{ plans: StartPlan[] }>(`/events/${eventId}/start-plans`)
      .then((data) => {
        const found = data.plans.find((row) => row.athlete_id === athleteId) ?? null;
        setPlan(found);
        if (found) {
          setBar(found.bar_kg);
          setCollars(found.collar_kg > 0);
          setNotes(found.notes);
          setDrafts(found.saved ? draftsFromPlan(found) : draftsFromSuggestion(found));
        }
      })
      .catch((err: unknown) =>
        setError(err instanceof Error ? err.message : "Nie udało się wczytać planu startu."),
      );
  }, [eventId, athleteId]);
  useEffect(load, [load]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!plan) return <p className="text-sm text-mute">Wczytywanie planu startu…</p>;

  function patchDraft(index: number, patch: Partial<StepDraft>) {
    setDrafts((current) => current.map((draft, i) => (i === index ? { ...draft, ...patch } : draft)));
  }

  async function save() {
    const steps: {
      lift: string;
      kind: string;
      weight_kg: number;
      reps: number;
      minutes_before: number | null;
    }[] = [];
    for (const draft of drafts) {
      const kg = parseKg(draft.weight);
      if (!kg) {
        feedback.toast("Każdy krok planu startu musi mieć ciężar większy od zera.");
        return;
      }
      steps.push({
        lift: draft.lift,
        kind: draft.kind,
        weight_kg: kg,
        reps: Math.max(1, Number(draft.reps) || 1),
        minutes_before: draft.minutes ? Number(draft.minutes) : null,
      });
    }
    setBusy(true);
    try {
      const result = await api<{ plan: StartPlan }>(
        `/events/${eventId}/entries/${athleteId}/start-plan`,
        {
          method: "PUT",
          body: JSON.stringify({
            bar_kg: bar,
            collar_kg: collars ? 2.5 : 0,
            notes,
            steps,
          }),
        },
      );
      setPlan(result.plan);
      setDrafts(draftsFromPlan(result.plan));
      setEditing(false);
      feedback.toast("Zapisano plan startu. Zawodnik dostał powiadomienie personalne.");
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać planu startu.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mt-3 rounded-2xl border border-accent/30 bg-raised/40 p-4">
      <div className="flex flex-wrap items-center gap-2">
        <p className="font-bold">Plan startu</p>
        <Badge tone={plan.saved ? "good" : "warn"}>{plan.saved ? "Zapisany" : "Tylko podpowiedź"}</Badge>
        {competitionDay ? <Badge tone="info">Dzień startu — bez talerzy</Badge> : (
          <Badge>Gryf {plan.bar_kg} kg{plan.collar_kg > 0 ? " + zaciski 2,5 kg" : ""}</Badge>
        )}
        <Button tone="ghost" onClick={() => setCompetitionDay((value) => !value)}>
          {competitionDay ? "Pokaż talerze" : "Tryb dnia startu"}
        </Button>
        {canManage && !readOnly ? (
          <span className="ml-auto flex gap-2">
            <Button tone="line" onClick={() => setEditing((value) => !value)}>
              {editing ? "Ukryj edycję" : "Edytuj plan startu"}
            </Button>
          </span>
        ) : null}
      </div>
      {plan.notes && !editing ? <p className="mt-2 text-sm text-mute">{plan.notes}</p> : null}
      {!editing ? (
        <div className="mt-3">
          <StepTimeline plan={plan} competitionDay={competitionDay} />
        </div>
      ) : (
        <div className="mt-3 grid gap-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <Field label="Gryf">
              <select className={fieldClass} value={bar} onChange={(event) => setBar(Number(event.target.value))}>
                <option value={20}>Męski 20 kg</option>
                <option value={15}>Żeński 15 kg</option>
              </select>
            </Field>
            <Field label="Zaciski zawodnicze">
              <select
                className={fieldClass}
                value={collars ? "yes" : "no"}
                onChange={(event) => setCollars(event.target.value === "yes")}
              >
                <option value="yes">Tak — 2,5 kg</option>
                <option value="no">Bez zacisków</option>
              </select>
            </Field>
            <div className="flex items-end">
              <Button tone="line" onClick={() => plan && setDrafts(draftsFromSuggestion(plan))}>
                Użyj podpowiedzi z rekordów i formy
              </Button>
            </div>
          </div>
          {LIFTS.map(({ key, label }) => (
            <div key={key} className="rounded-2xl border border-line bg-card p-3">
              <p className="font-bold">{label}</p>
              <p className="mt-1 text-xs text-faint">
                {plan.suggestions.find((row) => row.lift === key)?.rationale}
              </p>
              {(["attempt"] as const).map((kind) => (
                <div key={kind} className="mt-3">
                  <p className="text-xs font-semibold tracking-wide text-mute uppercase">
                    Próby deklarowane (maks. 3)
                  </p>
                  <div className="mt-2 grid gap-2">
                    {drafts.map((draft, index) =>
                      draft.lift === key && draft.kind === kind ? (
                        <div key={index} className="flex flex-wrap items-center gap-2">
                          <input
                            aria-label={`${label} próba kg`}
                            className={`${fieldClass} w-24`}
                            inputMode="decimal"
                            value={draft.weight}
                            onChange={(event) => patchDraft(index, { weight: event.target.value })}
                          />
                          <span className="text-sm text-mute">kg ×</span>
                          <input
                            aria-label="Powtórzenia"
                            className={`${fieldClass} w-16`}
                            inputMode="numeric"
                            value={draft.reps}
                            onChange={(event) => patchDraft(index, { reps: event.target.value })}
                          />
                          {parseKg(draft.weight) && !competitionDay ? (
                            <BarbellPlates
                              kg={parseKg(draft.weight) ?? 0}
                              barKg={bar}
                              collarKg={collars ? 2.5 : 0}
                              compact
                            />
                          ) : null}
                          <Button
                            tone="ghost"
                            onClick={() => setDrafts((current) => current.filter((_, i) => i !== index))}
                          >
                            Usuń
                          </Button>
                        </div>
                      ) : null,
                    )}
                  </div>
                  <Button
                    tone="line"
                    className="mt-2"
                    onClick={() =>
                      setDrafts((current) => [
                        ...current,
                        {
                          lift: key,
                          kind,
                          weight: "80",
                          reps: "1",
                          minutes: "",
                        },
                      ])
                    }
                  >
                    + Próba
                  </Button>
                </div>
              ))}
            </div>
          ))}
          <Field label="Notatki do startu">
            <textarea
              className={`${fieldClass} min-h-20`}
              value={notes}
              maxLength={1000}
              onChange={(event) => setNotes(event.target.value)}
              placeholder="Np. spokojne otwarcie, drugi podrzut zależnie od rywali…"
            />
          </Field>
          <div className="flex flex-wrap gap-2">
            <Button disabled={busy} onClick={() => void save()}>
              {busy ? "Zapisywanie…" : "Zapisz plan startu"}
            </Button>
            <Button tone="ghost" onClick={() => setEditing(false)}>
              Anuluj
            </Button>
          </div>
          <p className="text-xs text-faint">
            Pierwsza próba każdego boju aktualizuje deklarację zgłoszenia. Zawodnik zobaczy plan
            i dostanie powiadomienie personalne.
          </p>
        </div>
      )}
    </div>
  );
}
