"use client";

/**
 * Jeden wpis masy ciała dla całej platformy: ten sam formularz
 * w rekordach i przy ważeniu przed zawodami. Backend zalicza wpis
 * z dnia checkpointu (14/7/1 dzień) jako ważenie, a zapis ważenia
 * aktualizuje masę ciała — bez duplikatu formularzy i danych.
 */

import { FormEvent, useState } from "react";
import { Button, Field, fieldClass } from "@/components/ui";
import { todayIso } from "@/lib/format";
import { parseKg } from "@/lib/numbers";

export function BodyMassForm({
  initialKg = "",
  showDate = false,
  hint,
  busy = false,
  submitLabel = "Zapisz masę",
  onSave,
  onCancel,
}: {
  initialKg?: string;
  showDate?: boolean;
  hint?: string;
  busy?: boolean;
  submitLabel?: string;
  onSave: (kg: number, recordedOn: string) => Promise<void> | void;
  onCancel?: () => void;
}) {
  const [mass, setMass] = useState(initialKg);
  const [date, setDate] = useState(todayIso());
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const parsed = parseKg(mass, "Masa ciała", 20, 300);
    if ("error" in parsed) {
      setError(parsed.error);
      return;
    }
    setError(null);
    await onSave(parsed.value, date);
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-4">
      {hint ? <p className="text-sm text-mute">{hint}</p> : null}
      <div className="flex flex-wrap items-end gap-3">
        {showDate ? (
          <Field label="Data">
            <input
              className={fieldClass}
              type="date"
              value={date}
              onChange={(e) => setDate(e.target.value)}
            />
          </Field>
        ) : null}
        <Field label="Masa ciała (kg)" error={error}>
          <input
            className={fieldClass}
            inputMode="decimal"
            autoFocus={!showDate}
            placeholder="np. 64,5"
            value={mass}
            onChange={(e) => setMass(e.target.value)}
          />
        </Field>
      </div>
      <div className="flex gap-2">
        <Button type="submit" disabled={busy}>
          {busy ? "Zapisywanie…" : submitLabel}
        </Button>
        {onCancel ? (
          <Button tone="ghost" onClick={onCancel}>
            Anuluj
          </Button>
        ) : null}
      </div>
    </form>
  );
}
