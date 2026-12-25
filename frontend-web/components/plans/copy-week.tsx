"use client";

import { useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Button, Card, Field, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { shiftDate, todayIso } from "@/lib/format";
import { mondayOf as mondayOfWeek, weekLabel } from "@/lib/calendar";
import { plCount } from "@/lib/numbers";
import type { Athlete } from "@/lib/types";

/** Kopiowanie tygodnia przypisań: tydzień źródłowy → docelowy, konflikty pomijane. */
export function CopyWeekCard({
  athletes,
  onCopied,
}: {
  athletes: Athlete[];
  onCopied: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [from, setFrom] = useState(() => mondayOfWeek(todayIso()));
  const [to, setTo] = useState(() => shiftDate(mondayOfWeek(todayIso()), 7));
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<string | null>(null);

  async function copy() {
    if (selected.size === 0) return;
    if (from === to) {
      feedback.toast("Tydzień docelowy musi być inny niż źródłowy.");
      return;
    }
    const ok = await feedback.confirm(
      `Skopiować przypisania z tygodnia ${weekLabel(from)} na ${weekLabel(to)} ` +
        `dla ${selected.size} zawodników? Istniejące przypisania tego samego planu zostaną pominięte.`,
    );
    if (!ok) return;
    setBusy(true);
    setResult(null);
    try {
      const data = await api<{ copied: number; skipped: number }>("/assignments/copy-week", {
        method: "POST",
        body: JSON.stringify({ from, to, athlete_ids: [...selected] }),
      });
      const summary =
        data.copied > 0
          ? `Skopiowano ${plCount(data.copied, "przypisanie", "przypisania", "przypisań")} na tydzień ${weekLabel(to)}.`
          : "Brak przypisań do skopiowania w tygodniu źródłowym.";
      const conflicts =
        data.skipped > 0
          ? ` Pominięto ${plCount(data.skipped, "konflikt", "konflikty", "konfliktów")} (plan już przypisany w tygodniu docelowym).`
          : "";
      setResult(summary + conflicts);
      feedback.toast(summary + conflicts);
      await onCopied();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się skopiować tygodnia.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <h2 className="text-xl font-semibold">Kopiuj tydzień przypisań</h2>
      <p className="mt-1 text-sm text-mute">
        Przypisania z tygodnia źródłowego trafią na tydzień docelowy dla zaznaczonych
        zawodników. Konflikty (ten sam plan już przypisany) są pomijane, nic się nie dubluje.
      </p>
      <div className="mt-4 grid gap-3 sm:grid-cols-2">
        <Field label={`Tydzień źródłowy (${weekLabel(from)})`}>
          <input
            className={fieldClass}
            type="date"
            value={from}
            onChange={(e) => setFrom(mondayOfWeek(e.target.value))}
          />
        </Field>
        <Field label={`Tydzień docelowy (${weekLabel(to)})`}>
          <input
            className={fieldClass}
            type="date"
            value={to}
            onChange={(e) => setTo(mondayOfWeek(e.target.value))}
          />
        </Field>
      </div>
      <div className="mt-3 flex flex-wrap gap-2">
        <Button
          tone="line"
          onClick={() => {
            setFrom(mondayOfWeek(todayIso()));
            setTo(shiftDate(mondayOfWeek(todayIso()), 7));
          }}
        >
          Ten tydzień → następny
        </Button>
        <Button
          tone="line"
          onClick={() => {
            setFrom(shiftDate(mondayOfWeek(todayIso()), -7));
            setTo(mondayOfWeek(todayIso()));
          }}
        >
          Poprzedni tydzień → ten
        </Button>
        <Button
          tone="ghost"
          onClick={() =>
            setSelected(
              selected.size === athletes.length
                ? new Set()
                : new Set(athletes.map((athlete) => athlete.user_id)),
            )
          }
        >
          {selected.size === athletes.length && athletes.length > 0
            ? "Odznacz wszystkich"
            : "Zaznacz wszystkich"}
        </Button>
      </div>
      {athletes.length === 0 ? (
        <p className="mt-3 text-sm text-mute">Brak zawodników do skopiowania przypisań.</p>
      ) : (
        <div className="mt-3 grid gap-2 sm:grid-cols-2">
          {athletes.map((athlete) => {
            const checked = selected.has(athlete.user_id);
            return (
              <label
                key={athlete.user_id}
                className={`flex min-h-11 cursor-pointer items-center gap-3 rounded-xl border px-3 py-2 ${checked ? "border-accent bg-raised" : "border-line"}`}
              >
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={(e) =>
                    setSelected((current) => {
                      const next = new Set(current);
                      if (e.target.checked) next.add(athlete.user_id);
                      else next.delete(athlete.user_id);
                      return next;
                    })
                  }
                />
                <span className="min-w-0">
                  <span className="block truncate font-medium">{athlete.display_name}</span>
                  {athlete.group_name ? (
                    <span className="block text-xs text-faint">{athlete.group_name}</span>
                  ) : null}
                </span>
                {checked ? <Badge tone="good">Wybrany</Badge> : null}
              </label>
            );
          })}
        </div>
      )}
      <div className="mt-4 flex flex-wrap items-center gap-3">
        <Button disabled={busy || selected.size === 0 || from === to} onClick={() => void copy()}>
          {busy ? "Kopiowanie…" : `Kopiuj tydzień (${selected.size})`}
        </Button>
        {selected.size === 0 ? (
          <p className="text-xs text-faint">Zaznacz zawodników, którym kopiujesz przypisania.</p>
        ) : null}
        {from === to ? (
          <p className="text-xs text-danger">Tydzień docelowy musi być inny niż źródłowy.</p>
        ) : null}
      </div>
      {result ? <p className="mt-3 text-sm text-good">{result}</p> : null}
    </Card>
  );
}
