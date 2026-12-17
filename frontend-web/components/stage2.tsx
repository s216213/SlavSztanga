"use client";

/**
 * Etap 2 weba: plan startu na zawodach (rozgrzewka, próby, talerze na
 * pomoście), propozycje progresji do akceptacji trenera i codzienna
 * gotowość zawodnika z alertami. Ciemny motyw + limonka, jak reszta weba.
 */

import { useCallback, useEffect, useMemo, useState } from "react";
import { Badge, Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { LineChart } from "@/components/charts";
import { useFeedback } from "@/components/feedback";
import { api, readView } from "@/lib/api";
import { formatKg, todayIso } from "@/lib/format";
import { plateColor, platesPerSide, readinessLabel, readinessScore } from "@/lib/stage2";
import { useSession } from "@/lib/session";
import type {
  AthleteReadiness,
  ProgressionProposal,
  ReadinessCheckin,
  StartPlan,
} from "@/lib/types";

const LIFTS = [
  { key: "snatch", label: "Rwanie" },
  { key: "clean_and_jerk", label: "Podrzut" },
] as const;

type LiftKey = (typeof LIFTS)[number]["key"];

function kgText(value: number | null | undefined): string {
  if (value == null) return "—";
  return formatKg(value).replace(".", ",");
}

function parseKg(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
}

/** Wizualizacja sztangi: gryf + talerze IWF na obie strony + zaciski. */
export function BarbellPlates({
  kg,
  barKg = 20,
  collarKg = 2.5,
  compact = false,
}: {
  kg: number;
  barKg?: number;
  collarKg?: number;
  compact?: boolean;
}) {
  const load = platesPerSide(kg, barKg, collarKg);
  const height = (plate: number) => (compact ? 18 : 26) + Math.min(plate, 25) * (compact ? 1.1 : 1.6);
  const side = (reverse: boolean) => (
    <span className={`flex items-center gap-[2px] ${reverse ? "flex-row-reverse" : ""}`} aria-hidden>
      {load.platesPerSide.map((plate, index) => (
        <span
          key={index}
          title={`${kgText(plate)} kg`}
          className="rounded-[3px] border border-black/40"
          style={{
            width: plate >= 10 ? 10 : 7,
            height: height(plate),
            backgroundColor: plateColor(plate),
          }}
        />
      ))}
      {collarKg > 0 ? (
        <span className="rounded-[2px] bg-zinc-400" style={{ width: 6, height: compact ? 20 : 28 }} />
      ) : null}
    </span>
  );
  return (
    <span className="inline-flex flex-col gap-1">
      <span
        className="inline-flex items-center"
        role="img"
        aria-label={`Sztanga ${kgText(kg)} kg: gryf ${barKg} kg, na stronę ${
          load.platesPerSide.map((plate) => kgText(plate)).join(" + ") || "brak talerzy"
        }${collarKg > 0 ? `, zaciski ${kgText(collarKg)} kg` : ""}`}
      >
        {side(true)}
        <span className="h-[6px] w-14 rounded bg-zinc-300 sm:w-20" aria-hidden />
        {side(false)}
      </span>
      <span className="text-xs text-mute">
        {load.platesPerSide.length
          ? `na stronę: ${load.platesPerSide.map((plate) => kgText(plate)).join(" + ")} kg`
          : "sam gryf"}
        {collarKg > 0 ? ` · zaciski ${kgText(collarKg)} kg` : ""}
        {!load.exact ? (
          <span className="text-warn"> · brakuje {kgText(load.remainderKg)} kg do celu (załadowano {kgText(load.loadedKg)} kg)</span>
        ) : null}
      </span>
    </span>
  );
}

/** Kalkulator talerzy na pomoście: kg → talerze na stronę z wizualizacją. */
export function PlateCalculator() {
  const [kg, setKg] = useState("100");
  const [bar, setBar] = useState(20);
  const [collars, setCollars] = useState(true);
  const value = parseKg(kg);
  return (
    <Card>
      <h2 className="text-lg font-semibold">Kalkulator talerzy na pomoście</h2>
      <p className="mt-1 text-sm text-mute">
        Wpisz ciężar próby — pokażemy talerze na jedną stronę w kolejności zakładania.
      </p>
      <div className="mt-3 grid gap-3 sm:grid-cols-3">
        <Field label="Ciężar (kg)">
          <input
            className={fieldClass}
            inputMode="decimal"
            value={kg}
            onChange={(event) => setKg(event.target.value)}
          />
        </Field>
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
            <option value="yes">Tak — 2,5 kg na stronę</option>
            <option value="no">Bez zacisków</option>
          </select>
        </Field>
      </div>
      <div className="mt-4 overflow-x-auto pb-1">
        {value ? (
          <BarbellPlates kg={value} barKg={bar} collarKg={collars ? 2.5 : 0} />
        ) : (
          <p className="text-sm text-mute">Podaj ciężar większy od zera.</p>
        )}
      </div>
    </Card>
  );
}

type StepDraft = {
  lift: LiftKey;
  kind: "warmup" | "attempt";
  weight: string;
  reps: string;
  minutes: string;
};

function draftsFromPlan(plan: StartPlan): StepDraft[] {
  return plan.steps.map((step) => ({
    lift: step.lift,
    kind: step.kind,
    weight: String(step.weight_kg).replace(".", ","),
    reps: String(step.reps),
    minutes: step.minutes_before == null ? "" : String(step.minutes_before),
  }));
}

function draftsFromSuggestion(plan: StartPlan): StepDraft[] {
  const drafts: StepDraft[] = [];
  for (const suggestion of plan.suggestions) {
    const lift = suggestion.lift as LiftKey;
    for (const step of suggestion.warmup) {
      drafts.push({
        lift,
        kind: "warmup",
        weight: String(step.weight_kg).replace(".", ","),
        reps: String(step.reps),
        minutes: String(step.minutes_before),
      });
    }
    for (const attempt of suggestion.attempts_kg) {
      drafts.push({ lift, kind: "attempt", weight: String(attempt), reps: "1", minutes: "" });
    }
  }
  return drafts;
}

function StepTimeline({ plan }: { plan: StartPlan }) {
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      {LIFTS.map(({ key, label }) => {
        const warmup = plan.steps.filter((step) => step.lift === key && step.kind === "warmup");
        const attempts = plan.steps.filter((step) => step.lift === key && step.kind === "attempt");
        const suggestion = plan.suggestions.find((row) => row.lift === key);
        return (
          <div key={key} className="rounded-2xl border border-line bg-raised/60 p-4">
            <p className="font-bold">{label}</p>
            {suggestion ? <p className="mt-1 text-xs text-faint">{suggestion.rationale}</p> : null}
            {warmup.length ? (
              <>
                <p className="mt-3 text-xs font-semibold tracking-wide text-mute uppercase">Rozgrzewka</p>
                <ol className="mt-1 grid gap-1 text-sm">
                  {warmup.map((step, index) => (
                    <li key={index} className="flex flex-wrap items-baseline gap-x-2">
                      <span className="font-semibold text-accent-text">{kgText(step.weight_kg)} kg</span>
                      <span className="text-mute">× {step.reps}</span>
                      {step.minutes_before != null ? (
                        <span className="text-faint">· {step.minutes_before} min przed próbą</span>
                      ) : null}
                    </li>
                  ))}
                </ol>
              </>
            ) : null}
            {attempts.length ? (
              <>
                <p className="mt-3 text-xs font-semibold tracking-wide text-mute uppercase">Kolejność podejść</p>
                <ol className="mt-2 grid gap-3">
                  {attempts.map((step, index) => (
                    <li key={index} className="rounded-xl border border-line bg-card p-3">
                      <p className="text-sm">
                        <span className="font-black text-accent-text">Próba {index + 1}: {kgText(step.weight_kg)} kg</span>
                        {index === 0 ? <span className="text-faint"> · deklarowana</span> : null}
                      </p>
                      <div className="mt-2 overflow-x-auto pb-1">
                        <BarbellPlates kg={step.weight_kg} barKg={plan.bar_kg} collarKg={plan.collar_kg} compact />
                      </div>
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
 * Plan startu jednego zawodnika na wydarzeniu. Trener edytuje (rozgrzewka,
 * próby, gryf, zaciski), zawodnik widzi własny plan z talerzami.
 */
export function StartPlanPanel({
  eventId,
  athleteId,
  canManage,
}: {
  eventId: string;
  athleteId: string;
  canManage: boolean;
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
        <Badge>Gryf {plan.bar_kg} kg{plan.collar_kg > 0 ? " + zaciski 2,5 kg" : ""}</Badge>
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
          <StepTimeline plan={plan} />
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
              {(["warmup", "attempt"] as const).map((kind) => (
                <div key={kind} className="mt-3">
                  <p className="text-xs font-semibold tracking-wide text-mute uppercase">
                    {kind === "warmup" ? "Rozgrzewka (kg × powt., min przed próbą)" : "Próby deklarowane (maks. 3)"}
                  </p>
                  <div className="mt-2 grid gap-2">
                    {drafts.map((draft, index) =>
                      draft.lift === key && draft.kind === kind ? (
                        <div key={index} className="flex flex-wrap items-center gap-2">
                          <input
                            aria-label={`${label} ${kind === "warmup" ? "rozgrzewka" : "próba"} kg`}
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
                          {kind === "warmup" ? (
                            <>
                              <input
                                aria-label="Minuty przed próbą"
                                className={`${fieldClass} w-20`}
                                inputMode="numeric"
                                placeholder="min"
                                value={draft.minutes}
                                onChange={(event) => patchDraft(index, { minutes: event.target.value })}
                              />
                              <span className="text-sm text-mute">min przed</span>
                            </>
                          ) : parseKg(draft.weight) ? (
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
                          weight: kind === "attempt" ? "80" : "40",
                          reps: "1",
                          minutes: kind === "warmup" ? "10" : "",
                        },
                      ])
                    }
                  >
                    + {kind === "warmup" ? "Krok rozgrzewki" : "Próba"}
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

// ---------------------------------------------------------------------------
// Automatyczna progresja
// ---------------------------------------------------------------------------

const DIRECTION_META: Record<string, { label: string; tone: "good" | "warn" | "danger" }> = {
  up: { label: "Progresja", tone: "good" },
  hold: { label: "Utrzymanie", tone: "warn" },
  deload: { label: "Deload", tone: "danger" },
};

export function ProgressionPanel({ compact = false }: { compact?: boolean }) {
  const feedback = useFeedback();
  const [proposals, setProposals] = useState<ProgressionProposal[] | null>(null);
  const [history, setHistory] = useState<ProgressionProposal[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [showHistory, setShowHistory] = useState(false);

  const load = useCallback(async () => {
    // Generowanie propozycji z dziennika (ostatnie 14 dni) — samo w sobie
    // niczego nie zmienia w planie; decyduje trener.
    await api("/progression/generate", { method: "POST", body: "{}" }).catch(() => null);
    const [pending, all] = await Promise.all([
      api<{ proposals: ProgressionProposal[] }>("/progression/proposals?status=pending"),
      api<{ proposals: ProgressionProposal[] }>("/progression/proposals?status=all"),
    ]);
    setProposals(pending.proposals);
    setHistory(all.proposals.filter((row) => row.status !== "pending").slice(0, 10));
  }, []);

  useEffect(() => {
    let live = true;
    void (async () => {
      try {
        await load();
      } catch (err: unknown) {
        if (live) {
          setError(err instanceof Error ? err.message : "Nie udało się wczytać propozycji progresji.");
        }
      }
    })();
    return () => {
      live = false;
    };
  }, [load]);

  async function decide(proposal: ProgressionProposal, accept: boolean) {
    setBusy(proposal.id);
    try {
      const result = await api<{ applied_assignments?: number }>(
        `/progression/proposals/${proposal.id}/${accept ? "accept" : "reject"}`,
        { method: "POST", body: "{}" },
      );
      feedback.toast(
        accept
          ? result.applied_assignments
            ? `Zaakceptowano. Zastosowano w ${result.applied_assignments} przypisaniach na najbliższe 7 dni.`
            : "Zaakceptowano ciężar — wejdzie do kolejnych planów."
          : "Odrzucono propozycję. Plan bez zmian.",
      );
      await load();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać decyzji.");
    } finally {
      setBusy(null);
    }
  }

  const visible = compact ? (proposals ?? []).slice(0, 5) : (proposals ?? []);
  return (
    <Card>
      <div className="flex flex-wrap items-center gap-2">
        <h2 className="text-lg font-semibold">Propozycje progresji</h2>
        {proposals?.length ? <Badge tone="info">{proposals.length} do decyzji</Badge> : null}
      </div>
      <p className="mt-1 text-sm text-mute">
        Algorytm liczy zaliczone i nieudane serie z dziennika z ostatnich 14 dni. Nic nie zmienia
        się samo — akceptacja jednym tapnięciem stosuje ciężar w przypisaniach zawodnika na
        najbliższe 7 dni (plan jest klonowany, szablony zostają bez zmian).
      </p>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {!proposals ? (
        <p className="mt-3 text-sm text-mute">Liczenie propozycji z dziennika…</p>
      ) : visible.length === 0 ? (
        <Empty
          title="Brak propozycji do decyzji"
          text="Pojawią się, gdy zawodnicy zaliczą co najmniej 3 serie robocze ćwiczenia w ostatnich 14 dniach."
        />
      ) : (
        <ul className="mt-3 grid gap-3">
          {visible.map((proposal) => {
            const meta = DIRECTION_META[proposal.direction] ?? DIRECTION_META.hold;
            return (
              <li key={proposal.id} className="rounded-2xl border border-line bg-raised/60 p-4">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="font-bold">{proposal.athlete_name}</p>
                  <Badge>{proposal.exercise_name}</Badge>
                  <Badge tone={meta.tone}>
                    {meta.label}{" "}
                    {proposal.delta_kg !== 0
                      ? `${proposal.delta_kg > 0 ? "+" : ""}${kgText(proposal.delta_kg)} kg (${proposal.delta_percent > 0 ? "+" : ""}${kgText(proposal.delta_percent)}%)`
                      : ""}
                  </Badge>
                  <span className="ml-auto text-lg font-black text-accent-text">
                    {kgText(proposal.current_kg)} → {kgText(proposal.proposed_kg)} kg
                  </span>
                </div>
                <p className="mt-2 text-sm text-mute">{proposal.rationale}</p>
                <p className="mt-1 text-xs text-faint">
                  Serie: {proposal.success_sets} zaliczonych, {proposal.failed_sets} nieudanych (
                  {Math.round(proposal.success_rate * 100)}%) · okres {proposal.based_from} –{" "}
                  {proposal.based_to}
                </p>
                <div className="mt-3 flex flex-wrap gap-2">
                  <Button disabled={busy === proposal.id} onClick={() => void decide(proposal, true)}>
                    {busy === proposal.id ? "Zapisywanie…" : "Akceptuj"}
                  </Button>
                  <Button tone="line" disabled={busy === proposal.id} onClick={() => void decide(proposal, false)}>
                    Odrzuć
                  </Button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {compact && (proposals?.length ?? 0) > 5 ? (
        <p className="mt-2 text-sm text-mute">…i {proposals!.length - 5} kolejnych w sekcji Progresja.</p>
      ) : null}
      {!compact && history.length ? (
        <div className="mt-4">
          <Button tone="ghost" onClick={() => setShowHistory((value) => !value)}>
            {showHistory ? "Ukryj historię decyzji" : `Historia decyzji (${history.length})`}
          </Button>
          {showHistory ? (
            <ul className="mt-2 grid gap-1 text-sm text-mute">
              {history.map((row) => (
                <li key={row.id}>
                  {row.athlete_name} · {row.exercise_name}: {kgText(row.current_kg)} →{" "}
                  {kgText(row.proposed_kg)} kg —{" "}
                  {row.status === "accepted"
                    ? `zaakceptowana${row.applied_assignments ? ` (zastosowana w ${row.applied_assignments} przypisaniach)` : ""}`
                    : "odrzucona"}
                </li>
              ))}
            </ul>
          ) : null}
        </div>
      ) : null}
    </Card>
  );
}

export function ProgressionScreen() {
  return (
    <div className="flex flex-col gap-5">
      <PageTitle
        title="Automatyczna progresja"
        hint="Propozycje ciężarów na następny tydzień z dziennika zawodników — akceptujesz albo odrzucasz, plan zmienia się tylko po Twojej zgodzie."
      />
      <ProgressionPanel />
      <PlateCalculator />
    </div>
  );
}

// ---------------------------------------------------------------------------
// Gotowość zawodnika
// ---------------------------------------------------------------------------

function ScoreBar({ score }: { score: number }) {
  const color = score >= 70 ? "bg-good" : score >= 50 ? "bg-warn" : "bg-danger";
  return (
    <span className="block">
      <span className="flex items-baseline justify-between text-sm">
        <span className="font-semibold">{readinessLabel(score)}</span>
        <span className="text-2xl font-black text-accent-text">{score}/100</span>
      </span>
      <span className="mt-1 block h-3 overflow-hidden rounded-full bg-line/60" role="img" aria-label={`Gotowość ${score} na 100`}>
        <span className={`block h-full rounded-full transition-[width] duration-700 ${color}`} style={{ width: `${score}%` }} />
      </span>
    </span>
  );
}

function ScalePicker({
  label,
  value,
  onChange,
  low,
  high,
}: {
  label: string;
  value: number;
  onChange: (value: number) => void;
  low: string;
  high: string;
}) {
  return (
    <div>
      <p className="text-xs font-semibold tracking-wide text-mute uppercase">{label}</p>
      <div className="mt-1 flex gap-1" role="radiogroup" aria-label={label}>
        {[1, 2, 3, 4, 5].map((option) => (
          <button
            key={option}
            type="button"
            role="radio"
            aria-checked={value === option}
            onClick={() => onChange(option)}
            className={`min-h-11 flex-1 rounded-xl border text-sm font-bold transition ${
              value === option
                ? "border-accent bg-accent text-on-accent"
                : "border-line bg-ink text-mute hover:text-paper"
            }`}
          >
            {option}
          </button>
        ))}
      </div>
      <p className="mt-1 flex justify-between text-[11px] text-faint">
        <span>{low}</span>
        <span>{high}</span>
      </p>
    </div>
  );
}

export function ReadinessCheckinCard({ compact = false }: { compact?: boolean }) {
  const feedback = useFeedback();
  const [history, setHistory] = useState<ReadinessCheckin[] | null>(null);
  const [sleep, setSleep] = useState("7,5");
  const [quality, setQuality] = useState(4);
  const [pain, setPain] = useState(1);
  const [fatigue, setFatigue] = useState(2);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const readOnly = readView() != null;

  const load = useCallback(() => {
    api<{ history: ReadinessCheckin[]; today: ReadinessCheckin | null }>("/readiness/me?days=30")
      .then((data) => {
        setHistory(data.history);
        if (data.today) {
          setSleep(String(data.today.sleep_hours).replace(".", ","));
          setQuality(data.today.sleep_quality);
          setPain(data.today.pain);
          setFatigue(data.today.fatigue);
          setNote(data.today.note ?? "");
        }
      })
      .catch((err: unknown) =>
        setError(err instanceof Error ? err.message : "Nie udało się wczytać gotowości."),
      );
  }, []);
  useEffect(load, [load]);

  const sleepValue = Number(sleep.replace(",", ".")) || 0;
  const preview = useMemo(
    () => readinessScore(sleepValue, quality, pain, fatigue),
    [sleepValue, quality, pain, fatigue],
  );
  const todayDone = history?.some((row) => row.checkin_date === todayIso());

  async function save() {
    setBusy(true);
    try {
      const result = await api<{ checkin: ReadinessCheckin; notified_coach: boolean }>(
        "/readiness/check-in",
        {
          method: "PUT",
          body: JSON.stringify({
            sleep_hours: sleepValue,
            sleep_quality: quality,
            pain,
            fatigue,
            note,
          }),
        },
      );
      feedback.toast(
        result.notified_coach
          ? `Zapisano check-in (${result.checkin.score}/100). Trener dostał alert gotowości.`
          : `Zapisano check-in. Gotowość ${result.checkin.score}/100.`,
      );
      load();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać check-inu.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-center gap-2">
        <h2 className="text-lg font-semibold">Gotowość na dziś</h2>
        {todayDone ? <Badge tone="good">Check-in zapisany — możesz edytować</Badge> : <Badge tone="warn">Brak dzisiejszego check-inu</Badge>}
        {preview.alert ? <Badge tone="danger">Alert trenera: {preview.reasons.join(", ")}</Badge> : null}
      </div>
      <p className="mt-1 text-sm text-mute">
        Krótki codzienny check-in: sen, ból i zmęczenie. Przy bólu ≥ 4, śnie &lt; 5 h albo
        zmęczeniu ≥ 4 trener dostaje powiadomienie personalne.
      </p>
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="mt-3">
        <ScoreBar score={preview.score} />
      </div>
      <div className="mt-4 grid gap-4 sm:grid-cols-2">
        <Field label="Sen (godziny)">
          <input
            className={fieldClass}
            inputMode="decimal"
            value={sleep}
            onChange={(event) => setSleep(event.target.value)}
          />
        </Field>
        <ScalePicker label="Jakość snu" value={quality} onChange={setQuality} low="1 — fatalna" high="5 — świetna" />
        <ScalePicker label="Ból" value={pain} onChange={setPain} low="1 — brak" high="5 — silny" />
        <ScalePicker label="Zmęczenie" value={fatigue} onChange={setFatigue} low="1 — świeży" high="5 — wykończony" />
      </div>
      <div className="mt-3">
        <Field label="Notatka (opcjonalnie)">
          <input
            className={fieldClass}
            value={note}
            maxLength={500}
            onChange={(event) => setNote(event.target.value)}
            placeholder="Np. lekki ból barku przy rwaniu"
          />
        </Field>
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <Button disabled={busy || readOnly} onClick={() => void save()}>
          {busy ? "Zapisywanie…" : todayDone ? "Zapisz zmiany check-inu" : "Zapisz check-in"}
        </Button>
        {readOnly ? <span className="text-xs text-faint">Podgląd jako zawodnik jest tylko do odczytu.</span> : null}
      </div>
      {!compact && history?.length ? (
        <div className="mt-5 grid gap-4">
          <LineChart
            label="Gotowość / forma (30 dni)"
            unit="/100"
            points={history.map((row) => ({ x: row.checkin_date.slice(5), y: row.score }))}
          />
          <ul className="grid gap-1 text-sm text-mute">
            {[...history].reverse().slice(0, 10).map((row) => (
              <li key={row.id} className="flex flex-wrap gap-x-2">
                <span className="font-semibold text-paper">{row.checkin_date}</span>
                <span>{row.score}/100</span>
                <span>
                  sen {kgText(row.sleep_hours)} h (jakość {row.sleep_quality}/5) · ból {row.pain}/5 ·
                  zmęczenie {row.fatigue}/5
                </span>
                {row.alert ? <Badge tone="danger">{row.alert_reasons.join(", ")}</Badge> : null}
                {row.note ? <span className="text-faint">„{row.note}”</span> : null}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </Card>
  );
}

export function CoachReadinessPanel() {
  const [athletes, setAthletes] = useState<AthleteReadiness[] | null>(null);
  const [alerts, setAlerts] = useState<{ athlete_id: string; detail: string }[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([
      api<{ athletes: AthleteReadiness[] }>("/readiness/athletes?days=30"),
      api<{ alerts: { athlete_id: string; detail: string }[] }>("/readiness/alerts"),
    ])
      .then(([readiness, alertData]) => {
        setAthletes(readiness.athletes);
        setAlerts(alertData.alerts);
      })
      .catch((err: unknown) =>
        setError(err instanceof Error ? err.message : "Nie udało się wczytać gotowości zawodników."),
      );
  }, []);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!athletes) return <Pending />;
  return (
    <div className="flex flex-col gap-5">
      <Card>
        <h2 className="text-lg font-semibold">Alerty gotowości ({alerts.length})</h2>
        <p className="mt-1 text-sm text-mute">
          Ból ≥ 4, sen &lt; 5 h albo zmęczenie ≥ 4 z dziś/wczoraj. Te same alerty trafiają do
          skrzynki trenera jako powiadomienia personalne i na pulpit dnia.
        </p>
        {alerts.length === 0 ? (
          <p className="mt-3 text-sm text-good">Brak alertów — drużyna wygląda na gotową.</p>
        ) : (
          <ul className="mt-3 grid gap-2">
            {alerts.map((alert) => (
              <li key={alert.athlete_id} className="rounded-xl border border-danger/40 bg-danger/10 px-3 py-2 text-sm">
                {alert.detail}
              </li>
            ))}
          </ul>
        )}
      </Card>
      <div className="grid gap-3 lg:grid-cols-2">
        {athletes.map((athlete) => (
          <Card key={athlete.athlete_id}>
            <div className="flex flex-wrap items-center gap-2">
              <p className="font-bold">{athlete.display_name}</p>
              {athlete.group_name ? <Badge>{athlete.group_name}</Badge> : null}
              {athlete.latest?.alert ? (
                <Badge tone="danger">{athlete.latest.alert_reasons.join(", ")}</Badge>
              ) : null}
            </div>
            {athlete.latest ? (
              <>
                <div className="mt-3">
                  <ScoreBar score={athlete.latest.score} />
                </div>
                <p className="mt-2 text-sm text-mute">
                  {athlete.latest.checkin_date}: sen {kgText(athlete.latest.sleep_hours)} h (jakość{" "}
                  {athlete.latest.sleep_quality}/5) · ból {athlete.latest.pain}/5 · zmęczenie{" "}
                  {athlete.latest.fatigue}/5
                  {athlete.latest.note ? ` · „${athlete.latest.note}”` : ""}
                </p>
                <p className="mt-1 text-xs text-faint">
                  Średnia z 30 dni: {athlete.average_score != null ? `${kgText(athlete.average_score)}/100` : "—"} ·
                  check-inów: {athlete.checkins}
                </p>
                {athlete.history.length > 1 ? (
                  <div className="mt-3">
                    <LineChart
                      label={`Gotowość: ${athlete.display_name}`}
                      unit="/100"
                      points={athlete.history.map((row) => ({
                        x: row.checkin_date.slice(5),
                        y: row.score,
                      }))}
                    />
                  </div>
                ) : null}
              </>
            ) : (
              <p className="mt-2 text-sm text-mute">Brak check-inów z ostatnich 30 dni.</p>
            )}
          </Card>
        ))}
      </div>
    </div>
  );
}

export function ReadinessScreen() {
  const { mode } = useSession();
  const staff = mode !== "athlete";
  return (
    <div className="flex flex-col gap-5">
      <PageTitle
        title="Gotowość zawodnika"
        hint={
          staff
            ? "Codzienne check-iny drużyny, wykresy formy i alerty przy złych wartościach."
            : "Codzienny check-in snu, bólu i zmęczenia oraz wykres Twojej gotowości."
        }
      />
      {staff ? <CoachReadinessPanel /> : <ReadinessCheckinCard />}
    </div>
  );
}
