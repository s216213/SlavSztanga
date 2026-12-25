"use client";

import { useState } from "react";
import { Button, Card, Field, fieldClass } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import type { SportEvent } from "@/lib/types";
import { dayKey, toLocalInput, fromLocalInput, when } from "./shared";

/**
 * Godzina wyjazdu na zawody: trener ustawia najwcześniej tydzień przed
 * zawodami, zapis obowiązkowo wysyła push do zgłoszonych zawodników.
 * Zawodnik widzi ustawiony wyjazd.
 */
export function DepartureCard({
  event,
  manage,
  onSaved,
}: {
  event: SportEvent;
  manage: boolean;
  onSaved: () => void;
}) {
  const feedback = useFeedback();
  const [departureAt, setDepartureAt] = useState(toLocalInput(event.departure_at ?? null));
  const [place, setPlace] = useState(event.departure_place ?? "");
  const [busy, setBusy] = useState(false);

  if (event.kind !== "competition") return null;

  const eventDay = dayKey(new Date(event.starts_at));
  const opensDay = dayKey(new Date(new Date(`${eventDay}T12:00:00Z`).getTime() - 7 * 86_400_000));
  const today = dayKey(new Date());
  const open = today >= opensDay && today <= eventDay;

  async function save(clear: boolean) {
    setBusy(true);
    try {
      const result = await api<{ event: SportEvent; notified: number }>(
        `/events/${event.id}/departure`,
        {
          method: "PATCH",
          body: JSON.stringify({
            departure_at: clear ? null : fromLocalInput(departureAt),
            departure_place: clear ? "" : place,
          }),
        },
      );
      feedback.toast(
        result.notified > 0
          ? `Zapisano wyjazd. Push wysłany do ${result.notified} zgłoszonych zawodników.`
          : "Zapisano wyjazd. Brak zgłoszonych zawodników — push pójdzie przy zgłoszeniu.",
      );
      onSaved();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać wyjazdu.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <h2 className="text-lg font-semibold">Wyjazd na zawody</h2>
      {event.departure_at ? (
        <p className="mt-1 text-sm">
          <span className="font-bold text-accent-text">{when(event.departure_at)}</span>
          {event.departure_place ? ` · zbiórka: ${event.departure_place}` : ""}
        </p>
      ) : (
        <p className="mt-1 text-sm text-mute">
          {open
            ? "Godzina wyjazdu jeszcze nieustawiona."
            : `Godzinę wyjazdu trener ustawi od ${opensDay.split("-").reverse().join(".")} (tydzień przed zawodami).`}
        </p>
      )}
      {manage && open ? (
        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <Field label="Data i godzina wyjazdu">
            <input
              className={fieldClass}
              type="datetime-local"
              value={departureAt}
              onChange={(e) => setDepartureAt(e.target.value)}
            />
          </Field>
          <Field label="Miejsce zbiórki">
            <input
              className={fieldClass}
              value={place}
              onChange={(e) => setPlace(e.target.value)}
              maxLength={200}
              placeholder="Np. hala CKS Slavia"
            />
          </Field>
          <div className="flex flex-wrap gap-2 sm:col-span-2">
            <Button disabled={busy || !departureAt} onClick={() => void save(false)}>
              {busy ? "Zapisywanie…" : "Zapisz i wyślij push do zawodników"}
            </Button>
            {event.departure_at ? (
              <Button tone="danger" disabled={busy} onClick={() => void save(true)}>
                Odwołaj wyjazd (push)
              </Button>
            ) : null}
          </div>
          <p className="text-xs text-faint sm:col-span-2">
            Zapis, zmiana i odwołanie wyjazdu obowiązkowo wysyłają push do zgłoszonych zawodników.
          </p>
        </div>
      ) : null}
    </Card>
  );
}
