"use client";

import { useState, useSyncExternalStore, type ReactNode } from "react";

/** Zwijana sekcja: mała strzałka zwija do paska z tytułem, stan w localStorage. */
export function CollapsibleSection({
  id,
  title,
  count,
  children,
  defaultOpen = true,
}: {
  id: string;
  title: string;
  count?: number;
  children: ReactNode;
  defaultOpen?: boolean;
}) {
  const key = `slav-collapsed:${id}`;
  const saved = useSyncExternalStore(
    () => () => {},
    () => {
      try {
        return window.localStorage.getItem(key);
      } catch {
        return null;
      }
    },
    () => null,
  );
  const [override, setOverride] = useState<boolean | null>(null);
  const open = override ?? (saved != null ? saved === "1" : defaultOpen);
  function toggle() {
    const next = !open;
    setOverride(next);
    try {
      window.localStorage.setItem(key, next ? "1" : "0");
    } catch {}
  }
  return (
    <section aria-label={title}>
      <button
        type="button"
        aria-expanded={open}
        onClick={toggle}
        className="flex min-h-14 w-full items-center gap-2.5 rounded-[24px] border border-line bg-card px-5 text-left shadow-[var(--shadow-card)] transition-colors duration-200 hover:border-[var(--line-strong)] hover:bg-ink active:bg-raised"
      >
        <span aria-hidden className={`text-xs text-mute transition-transform duration-200 ${open ? "rotate-90" : ""}`}>›</span>
        <span className="text-[15px] font-extrabold tracking-[-0.01em]">{title}</span>
        {count != null ? (
          <span className="rounded-full bg-raised px-2.5 py-0.5 text-[11px] font-black text-mute tabular-nums">{count}</span>
        ) : null}
      </button>
      {open ? <div className="mt-3">{children}</div> : null}
    </section>
  );
}
