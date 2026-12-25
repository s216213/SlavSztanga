"use client";

import { useEffect, useState } from "react";
import { Button, Card, Field, fieldClass } from "@/components/ui";
import { SessionFieldsPicker, defaultSessionFields, sessionFieldsBody, type SessionFieldsValue } from "@/components/sessions";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import type { Exercise } from "@/lib/types";

/** Zawodnik: „Dodaj własny trening" — miejsce, godzina i ćwiczenia ze słownika.
 * Sesja pozaklubowa czeka na potwierdzenie trenera. */
export function OwnTrainingCard({ onAdded }: { onAdded: () => void }) {
  const [open, setOpen] = useState(false);
  const [date, setDate] = useState(todayIso());
  const [title, setTitle] = useState("");
  const [fields, setFields] = useState<SessionFieldsValue>({
    ...defaultSessionFields,
    location_type: "public_gym",
    session_type: "own",
  });
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [items, setItems] = useState<
    { exercise_id: string; sets: string; reps: string; load_value: string }[]
  >([]);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!open || exercises.length > 0) return;
    let live = true;
    api<Exercise[]>("/exercises")
      .then((rows) => {
        if (live) setExercises(rows);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, [open, exercises.length]);

  async function submit() {
    setBusy(true);
    setMessage(null);
    try {
      const result = await api<{ confirmation_status: string; duplicate?: boolean }>(
        "/sessions/own",
        {
          method: "POST",
          body: JSON.stringify({
            date,
            title: title.trim() || null,
            ...sessionFieldsBody(fields),
            items: items
              .filter((item) => item.exercise_id)
              .map((item) => ({
                exercise_id: item.exercise_id,
                sets: Number(item.sets) || 1,
                reps: Number(item.reps) || 1,
                load_type: "kg",
                load_value: Number(item.load_value.replace(",", ".")) || 0,
              })),
          }),
        },
      );
      setMessage(
        result.duplicate
          ? "Taka sesja już istnieje — nie dodano duplikatu."
          : result.confirmation_status === "pending"
            ? "Dodano własny trening. Sesja pozaklubowa czeka na potwierdzenie trenera."
            : "Dodano własny trening.",
      );
      onAdded();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Własny trening</h2>
          <p className="text-sm text-mute">
            Trening poza planem trenera: siłownia publiczna, dom albo inne miejsce. Sesję
            pozaklubową potwierdza trener.
          </p>
        </div>
        <Button tone="line" onClick={() => setOpen((value) => !value)}>
          {open ? "Ukryj formularz" : "Dodaj własny trening"}
        </Button>
      </div>
      {open ? (
        <div className="mt-4 grid gap-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field label="Data">
              <input
                className={fieldClass}
                type="date"
                value={date}
                onChange={(e) => setDate(e.target.value)}
              />
            </Field>
            <Field label="Tytuł (opcjonalnie)">
              <input
                className={fieldClass}
                value={title}
                maxLength={120}
                placeholder="np. Dodatkowa siłownia — przysiady"
                onChange={(e) => setTitle(e.target.value)}
              />
            </Field>
          </div>
          <SessionFieldsPicker value={fields} onChange={setFields} />
          {items.map((item, index) => (
            <div key={index} className="grid gap-2 rounded-2xl border border-line bg-raised p-3 sm:grid-cols-5">
              <Field label="Ćwiczenie">
                <select
                  className={fieldClass}
                  value={item.exercise_id}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, exercise_id: e.target.value } : row)),
                    )
                  }
                >
                  <option value="">— wybierz —</option>
                  {exercises.map((exercise) => (
                    <option key={exercise.id} value={exercise.id}>
                      {exercise.name}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Serie">
                <input
                  className={fieldClass}
                  inputMode="numeric"
                  value={item.sets}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, sets: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <Field label="Powtórzenia">
                <input
                  className={fieldClass}
                  inputMode="numeric"
                  value={item.reps}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, reps: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <Field label="Ciężar (kg)">
                <input
                  className={fieldClass}
                  inputMode="decimal"
                  value={item.load_value}
                  onChange={(e) =>
                    setItems((current) =>
                      current.map((row, i) => (i === index ? { ...row, load_value: e.target.value } : row)),
                    )
                  }
                />
              </Field>
              <div className="flex items-end">
                <Button
                  tone="ghost"
                  onClick={() => setItems((current) => current.filter((_, i) => i !== index))}
                >
                  Usuń
                </Button>
              </div>
            </div>
          ))}
          <div className="flex flex-wrap gap-2">
            <Button
              tone="line"
              onClick={() =>
                setItems((current) => [
                  ...current,
                  { exercise_id: exercises[0]?.id ?? "", sets: "3", reps: "5", load_value: "" },
                ])
              }
            >
              Dodaj ćwiczenie
            </Button>
            <Button disabled={busy} onClick={() => void submit()}>
              {busy ? "Dodawanie…" : "Zapisz własny trening"}
            </Button>
          </div>
          {message ? <p className="text-sm text-good">{message}</p> : null}
        </div>
      ) : null}
    </Card>
  );
}
