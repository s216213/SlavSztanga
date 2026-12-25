"use client";

/**
 * Harmonogram treningów na ekranie Dziś zawodnika: kompaktowa karta
 * z dniami i godzinami ustalanymi przez trenera, szczegóły tygodnia
 * w modalu. Dane: GET /training-schedule/mine (aktywne wpisy klubu
 * i grupy zawodnika). Brak wpisów = brak karty (minimalizm).
 */

import { useEffect, useState } from "react";
import { Modal } from "@/components/modal";
import { Button, Card, Icon } from "@/components/ui";
import { api } from "@/lib/api";
import type { TrainingScheduleEntry } from "@/lib/types";

const DAYS = [
  [1, "Poniedziałek", "Pn"],
  [2, "Wtorek", "Wt"],
  [3, "Środa", "Śr"],
  [4, "Czwartek", "Cz"],
  [5, "Piątek", "Pt"],
  [6, "Sobota", "So"],
  [7, "Niedziela", "Nd"],
] as const;

function dayLabel(weekday: number, short = false): string {
  const day = DAYS.find(([value]) => value === weekday);
  return day ? (short ? day[2] : day[1]) : `Dzień ${weekday}`;
}

function time(value: string): string {
  return value.slice(0, 5);
}

function todayWeekday(): number {
  // JS: 0 = niedziela … 6 = sobota; API: 1 = poniedziałek … 7 = niedziela.
  const day = new Date().getDay();
  return day === 0 ? 7 : day;
}

export function AthleteTrainingScheduleCard() {
  const [entries, setEntries] = useState<TrainingScheduleEntry[]>([]);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    let live = true;
    api<{ schedule: TrainingScheduleEntry[] }>("/training-schedule/mine")
      .then((data) => {
        if (live) setEntries(data.schedule ?? []);
      })
      .catch(() => {
        if (live) setEntries([]);
      });
    return () => {
      live = false;
    };
  }, []);

  if (entries.length === 0) return null;

  const today = todayWeekday();
  const todayEntries = entries.filter((entry) => entry.weekday === today);
  const summary = entries
    .map((entry) => `${dayLabel(entry.weekday, true)} ${time(entry.start_time)}–${time(entry.end_time)}`)
    .join(" · ");
  const scope = entries[0].group_name ?? entries[0].club_name;

  return (
    <>
      <Card className="flex flex-wrap items-center gap-3 rounded-[24px] p-4 sm:p-5">
        <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-accent/15 text-accent-text">
          <Icon name="attendance" />
        </span>
        <div className="min-w-0 flex-1">
          <p className="font-bold">Harmonogram treningów</p>
          <p className="truncate text-sm text-mute">
            {todayEntries.length > 0
              ? `Dziś ${todayEntries.map((entry) => `${time(entry.start_time)}–${time(entry.end_time)}`).join(", ")} · ${summary}`
              : summary}
          </p>
          {scope ? <p className="truncate text-xs text-faint">{scope} · ustala trener</p> : null}
        </div>
        <Button tone="line" onClick={() => setOpen(true)}>Szczegóły</Button>
      </Card>

      <Modal open={open} onClose={() => setOpen(false)} title="Harmonogram treningów"
        hint="Stałe dni i godziny treningów ustalone przez trenera." icon="attendance">
        <div className="flex flex-col gap-2">
          {DAYS.map(([weekday, label]) => {
            const dayEntries = entries.filter((entry) => entry.weekday === weekday);
            const isToday = weekday === today;
            return (
              <div key={weekday}
                className={`flex min-h-12 items-center justify-between gap-3 rounded-2xl border px-4 py-2 ${isToday ? "border-accent/50 bg-accent/10" : "border-line"}`}>
                <p className="font-semibold">
                  {label}
                  {isToday ? <span className="ml-2 text-xs font-bold text-accent-text uppercase">dziś</span> : null}
                </p>
                <p className={dayEntries.length ? "font-bold" : "text-sm text-faint"}>
                  {dayEntries.length
                    ? dayEntries.map((entry) => `${time(entry.start_time)}–${time(entry.end_time)}`).join(", ")
                    : "wolne"}
                </p>
              </div>
            );
          })}
          {scope ? <p className="pt-1 text-sm text-mute">{scope}. Zmiany harmonogramu wprowadza trener.</p> : null}
        </div>
      </Modal>
    </>
  );
}
