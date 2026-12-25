"use client";

/**
 * Cofanie zgłoszenia na wydarzenie (karta zgłoszenia w detailu):
 * - zawodnik prosi o cofnięcie (POST /events/{id}/withdraw) — zgłoszenie
 *   zostaje aktywne do decyzji trenera, trener dostaje push;
 * - trener zatwierdza/odrzuca prośbę (withdrawal-decision) albo cofa
 *   zgłoszenie od razu (DELETE entries/{athlete_id}); zawodnik dostaje push.
 * Po każdej akcji onChanged() (load w detailu) odświeża listę jadących.
 */

import { useState } from "react";
import { Badge, Button } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { EventEntry } from "@/lib/types";

const ACTIVE_ENTRY_STATUSES = ["invited", "confirmed", "registered"];

export function EntryWithdrawalActions({
  eventId,
  entry,
  manage,
  own,
  myEntryStatus,
  readOnly,
  onChanged,
}: {
  eventId: string;
  entry: EventEntry;
  /** Trener/staff zarządzający wydarzeniem (can_manage). */
  manage: boolean;
  /** To zgłoszenie zalogowanego zawodnika. */
  own: boolean;
  myEntryStatus?: string | null;
  readOnly?: boolean;
  onChanged: () => void;
}) {
  const feedback = useFeedback();
  const [busy, setBusy] = useState<string | null>(null);
  const pending = Boolean(entry.withdrawal_requested_at);
  // Własne aktywne zgłoszenie w widoku zawodnika; trener (manage) cofa
  // zgłoszenia od razu, więc nie pokazuje mu się prośba do samego siebie.
  const athleteOwn =
    own && !manage && myEntryStatus != null && ACTIVE_ENTRY_STATUSES.includes(myEntryStatus);

  if (!manage && !athleteOwn) return null;

  async function run(key: string, action: () => Promise<void>, success: string, failure: string) {
    setBusy(key);
    try {
      await action();
      feedback.toast(success);
      onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : failure);
    } finally {
      setBusy(null);
    }
  }

  async function requestWithdrawal() {
    const ok = await feedback.confirm(
      "Cofnąć zgłoszenie? Trener dostanie prośbę o zatwierdzenie — zgłoszenie zniknie dopiero po jego decyzji.",
    );
    if (!ok) return;
    await run(
      "request",
      () => api(`/events/${eventId}/withdraw`, { method: "POST", body: "{}" }),
      "Wysłano prośbę o cofnięcie zgłoszenia. Trener dostał powiadomienie.",
      "Nie udało się wysłać prośby o cofnięcie zgłoszenia.",
    );
  }

  async function decide(approve: boolean) {
    await run(
      approve ? "approve" : "reject",
      () =>
        api(`/events/${eventId}/entries/${entry.athlete_id}/withdrawal-decision`, {
          method: "POST",
          body: JSON.stringify({ approve }),
        }),
      approve
        ? "Zatwierdzono cofnięcie zgłoszenia. Zawodnik dostał powiadomienie."
        : "Odrzucono cofnięcie — zgłoszenie zostaje. Zawodnik dostał powiadomienie.",
      "Nie udało się zapisać decyzji o cofnięciu zgłoszenia.",
    );
  }

  async function withdrawNow() {
    const ok = await feedback.confirm(
      `Cofnąć zgłoszenie: ${entry.display_name}? Zawodnik dostanie powiadomienie.`,
    );
    if (!ok) return;
    await run(
      "remove",
      () => api(`/events/${eventId}/entries/${entry.athlete_id}`, { method: "DELETE" }),
      "Cofnięto zgłoszenie. Zawodnik dostał powiadomienie.",
      "Nie udało się cofnąć zgłoszenia.",
    );
  }

  const disabled = readOnly || busy != null;

  if (athleteOwn) {
    return (
      <div className="mt-3 flex flex-wrap items-center gap-2">
        {pending ? (
          <p role="status" className="rounded-xl border border-warn/40 bg-warn/10 px-3 py-2 text-sm font-semibold text-warn">
            Cofnięcie oczekuje na zatwierdzenie trenera
          </p>
        ) : (
          <Button tone="danger" disabled={disabled} onClick={() => void requestWithdrawal()}>
            Cofnij zgłoszenie
          </Button>
        )}
        {readOnly && !pending ? (
          <p className="text-xs text-faint">Podgląd jako zawodnik jest tylko do odczytu.</p>
        ) : null}
      </div>
    );
  }

  return (
    <div className="mt-3 flex flex-wrap items-center gap-2">
      {pending ? (
        <>
          <Badge tone="warn">Prośba o cofnięcie zgłoszenia</Badge>
          <Button disabled={disabled} onClick={() => void decide(true)}>
            Zatwierdź cofnięcie
          </Button>
          <Button tone="line" disabled={disabled} onClick={() => void decide(false)}>
            Odrzuć
          </Button>
        </>
      ) : null}
      <Button tone="ghost" disabled={disabled} onClick={() => void withdrawNow()}>
        Cofnij zgłoszenie
      </Button>
    </div>
  );
}
