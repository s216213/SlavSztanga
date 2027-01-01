"use client";

import type { ReactNode } from "react";
import { CollapsibleBlock } from "@/components/collapsible";

export const weekdays = [
  ["1", "Poniedziałek"],
  ["2", "Wtorek"],
  ["3", "Środa"],
  ["4", "Czwartek"],
  ["5", "Piątek"],
  ["6", "Sobota"],
  ["7", "Niedziela"],
] as const;

export function SectionHeading({
  eyebrow,
  title,
  hint,
  collapseId,
  children,
}: {
  eyebrow: string;
  title: string;
  hint?: string;
  /** Jawny identyfikator zwijania per ekran; bez niego sekcja otwarta zawsze. */
  collapseId?: string;
  children?: ReactNode;
}) {
  if (children) {
    return (
      <CollapsibleBlock id={collapseId} title={title} subtitle={hint ?? eyebrow} className="flex flex-col gap-4">
        <div className="flex flex-col gap-4">{children}</div>
      </CollapsibleBlock>
    );
  }
  return (
    <div className="flex items-end gap-4 px-1">
      <div className="min-w-0">
        <p className="text-[11px] font-semibold tracking-[0.2em] text-accent-text uppercase">{eyebrow}</p>
        <h2 className="mt-1 text-xl font-semibold tracking-[-0.02em] sm:text-2xl">{title}</h2>
        {hint ? <p className="mt-1 text-sm text-mute">{hint}</p> : null}
      </div>
      <span aria-hidden className="mb-2 hidden h-px flex-1 bg-[linear-gradient(90deg,var(--line),transparent)] sm:block" />
    </div>
  );
}
