"use client";

import { useEffect, useState } from "react";
import { Card } from "@/components/ui";
import { api } from "@/lib/api";
import type { MyProgram } from "@/lib/types";

/** Zawodnik: karta bieżącego programu — blok, tydzień, odliczanie. */
export function MyProgramCard() {
  const [data, setData] = useState<MyProgram | null>(null);
  useEffect(() => {
    let live = true;
    api<MyProgram>("/programs/me/current")
      .then((next) => {
        if (live) setData(next);
      })
      .catch(() => {
        if (live) setData({ program: null });
      });
    return () => {
      live = false;
    };
  }, []);
  const program = data?.program;
  if (!program) return null;
  return (
    <Card className="relative overflow-hidden rounded-[24px] p-4 sm:p-6">
      <span aria-hidden className="pointer-events-none absolute -top-20 -right-14 h-44 w-44 rounded-full bg-accent/15 blur-3xl" />
      <div className="relative flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
            <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
            Program treningowy
          </p>
          <h2 className="mt-1.5 text-xl font-extrabold tracking-[-0.01em] break-words">{program.name}</h2>
          <p className="text-sm text-mute">
            Tydzień {program.current_week} z {program.weeks}
            {program.block
              ? ` · blok: ${program.block.name} (tyg. ${program.block.start_week}–${program.block.end_week})`
              : ""}
            {program.week_goal ? ` · cel: ${program.week_goal}` : ""}
          </p>
          {program.block?.goal ? (
            <p className="text-sm text-mute">Cel bloku: {program.block.goal}</p>
          ) : null}
        </div>
        {program.days_to_test != null ? (
          <div className="rounded-2xl bg-raised px-4 py-3 text-center">
            <p className="text-2xl font-black text-accent-text">{program.days_to_test}</p>
            <p className="text-xs text-mute">
              dni do sprawdzianu
              {program.next_test_date ? ` (${program.next_test_date})` : ""}
            </p>
          </div>
        ) : null}
      </div>
      <div className="relative mt-3 h-2 overflow-hidden rounded-full bg-line/60">
        <div
          className="h-full rounded-full bg-accent"
          style={{ width: `${Math.round((program.current_week / program.weeks) * 100)}%` }}
        />
      </div>
    </Card>
  );
}
