"use client";

import { useCallback, useEffect, useState } from "react";
import { Badge, Banner, Button, Card, Empty, PageTitle } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { ProgressionProposal } from "@/lib/types";
import { kgText } from "./kg";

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
  if (compact && proposals != null && proposals.length === 0 && !error) return null;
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
              <li key={proposal.id} className="rounded-2xl border border-line bg-raised p-4">
                <div className="flex flex-wrap items-center gap-2">
                  <p className="font-bold">{proposal.athlete_name}</p>
                  <Badge>{proposal.exercise_name}</Badge>
                  <Badge tone={meta.tone}>
                    {meta.label}{" "}
                    {proposal.delta_kg !== 0
                      ? `${proposal.delta_kg > 0 ? "+" : ""}${kgText(proposal.delta_kg)} kg (${proposal.delta_percent > 0 ? "+" : ""}${kgText(proposal.delta_percent)}%)`
                      : ""}
                  </Badge>
                  <span className="ml-auto text-lg font-semibold text-accent-text">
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
    </div>
  );
}
