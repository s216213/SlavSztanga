"use client";

import { useSearchParams } from "next/navigation";
import { useRef, useState, type PointerEvent as ReactPointerEvent, type ReactNode } from "react";
import { Icon } from "@/components/ui";
import type { LogSet, NoteAudience } from "@/lib/types";

export function useAthleteId() {
  const params = useSearchParams();
  return params.get("athlete");
}

export function useAthleteQuery() {
  const id = useAthleteId();
  return id ? `athlete_id=${id}` : "";
}

export function groupSets(sets: LogSet[]) {
  const groups: { name: string; sets: LogSet[] }[] = [];
  for (const set of sets) {
    const last = groups[groups.length - 1];
    if (last && last.name === set.exercise_name) last.sets.push(set);
    else groups.push({ name: set.exercise_name, sets: [set] });
  }
  return groups;
}

/**
 * Swipe w bok (mysz/dotyk) usuwa powiadomienie — jak gest w aplikacjach.
 * Przesunięcie odsłania czerwone tło z koszem; puszczenie za progiem usuwa,
 * Cofnij jest w toaście.
 */
export function SwipeToDelete({ onDelete, children }: { onDelete: () => void; children: ReactNode }) {
  const [offset, setOffset] = useState(0);
  const startX = useRef<number | null>(null);
  const [dragging, setDragging] = useState(false);

  function onPointerDown(event: ReactPointerEvent<HTMLDivElement>) {
    if ((event.target as HTMLElement).closest("a, button, input, select, textarea, label")) return;
    startX.current = event.clientX;
    setDragging(true);
    event.currentTarget.setPointerCapture(event.pointerId);
  }
  function onPointerMove(event: ReactPointerEvent<HTMLDivElement>) {
    if (!dragging || startX.current == null) return;
    const delta = event.clientX - startX.current;
    setOffset(Math.max(-160, Math.min(0, delta)));
  }
  function finish() {
    if (!dragging) return;
    setDragging(false);
    startX.current = null;
    if (offset <= -90) {
      setOffset(-160);
      onDelete();
    } else {
      setOffset(0);
    }
  }

  return (
    <div className="relative overflow-hidden">
      <div
        aria-hidden
        className="absolute inset-0 flex items-center justify-end gap-2 bg-[linear-gradient(90deg,transparent,rgba(255,107,99,0.28))] pr-6 font-bold text-danger"
        style={{ opacity: Math.min(1, Math.abs(offset) / 90) }}
      >
        <Icon name="trash" /> Usuń
      </div>
      <div
        className="relative touch-pan-y"
        style={{
          transform: `translateX(${offset}px)`,
          transition: dragging ? "none" : "transform 180ms ease",
        }}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={finish}
        onPointerCancel={finish}
      >
        {children}
      </div>
    </div>
  );
}

export type AudienceFilter = "all" | NoteAudience;

export const AUDIENCE_LABELS: Record<NoteAudience, string> = {
  athlete: "Zawodnik",
  coach: "Trener",
};
