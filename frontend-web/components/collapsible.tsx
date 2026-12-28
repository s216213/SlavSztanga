"use client";

import { useState, useSyncExternalStore, type ReactNode } from "react";
import { offlineOwner } from "@/lib/offline";

/** Stabilny identyfikator sekcji z tytułu (stan zwinięcia w localStorage). */
export function collapsibleId(title: string) {
  return title
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 80) || "sekcja";
}

/**
 * Stan zwinięcia sekcji: domyślnie otwarta, wybór zapamiętany lokalnie
 * per konto i jawny identyfikator ekranu/sekcji — ta sama nazwa sekcji
 * na innym ekranie albo innym koncie nie dzieli stanu.
 */
export function useCollapsible(id: string, defaultOpen = true) {
  const key = `slav-collapsed:${offlineOwner() ?? "anon"}:${id}`;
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
  const [overrideState, setOverrideState] = useState<{ key: string; value: boolean } | null>(null);
  const override = overrideState?.key === key ? overrideState.value : null;
  const open = override ?? (saved != null ? saved === "1" : defaultOpen);
  function toggle() {
    const next = !open;
    setOverrideState({ key, value: next });
    try {
      window.localStorage.setItem(key, next ? "1" : "0");
    } catch {}
  }
  return { open, toggle };
}

function Chevron({ open }: { open: boolean }) {
  return (
    <span
      aria-hidden
      className={`grid h-9 w-9 shrink-0 place-items-center rounded-full text-lg leading-none text-mute transition-transform duration-200 ${open ? "rotate-90" : ""}`}
    >
      ›
    </span>
  );
}

/** Zwijana sekcja: mała strzałka zwija do paska z tytułem, stan w localStorage. */
export function CollapsibleSection({
  id,
  title,
  subtitle,
  count,
  action,
  children,
  defaultOpen = true,
  className = "",
}: {
  id: string;
  title: string;
  subtitle?: string;
  count?: number;
  action?: ReactNode;
  children: ReactNode;
  defaultOpen?: boolean;
  className?: string;
}) {
  const { open, toggle } = useCollapsible(id, defaultOpen);
  return (
    <section aria-label={title} className={className}>
      <div className="flex min-h-14 w-full items-center gap-2 rounded-[24px] border border-line bg-card px-3 shadow-[var(--shadow-card)] transition-colors duration-200 hover:border-[var(--line-strong)]">
        <button
          type="button"
          aria-expanded={open}
          aria-label={`${open ? "Zwiń" : "Rozwiń"} sekcję ${title}`}
          onClick={toggle}
          className="flex min-h-14 min-w-0 flex-1 items-center gap-1.5 rounded-[20px] px-2 text-left active:bg-raised"
        >
          <Chevron open={open} />
          <span className="min-w-0">
            <span className="block truncate text-[15px] font-extrabold tracking-[-0.01em]">{title}</span>
            {subtitle ? <span className="block truncate text-[13px] text-mute">{subtitle}</span> : null}
          </span>
          {count != null ? (
            <span className="shrink-0 rounded-full bg-raised px-2.5 py-0.5 text-[11px] font-black text-mute tabular-nums">{count}</span>
          ) : null}
        </button>
        {action}
      </div>
      <div hidden={!open} className="mt-3">{children}</div>
    </section>
  );
}

/**
 * Duży blok strony z nagłówkiem poza kartą (lista, siatka, wykres).
 * Treść zostaje zamontowana po zwinięciu, więc formularze nie tracą stanu.
 */
export function CollapsibleBlock({
  id,
  title,
  subtitle,
  count,
  action,
  children,
  defaultOpen = true,
  className = "",
}: {
  /** Jawny identyfikator per ekran (np. "dashboard-todo"); bez niego brak zwijania. */
  id?: string;
  title: string;
  subtitle?: string;
  count?: number;
  action?: ReactNode;
  children: ReactNode;
  defaultOpen?: boolean;
  className?: string;
}) {
  const { open, toggle } = useCollapsible(id ?? `bez-zwijania-${collapsibleId(title)}`, defaultOpen);
  if (!id) {
    return (
      <section aria-label={title} className={className}>
        <div className="flex min-h-14 items-center gap-2 px-1">
          <span className="min-w-0 flex-1">
            <span className="block truncate text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">{title}</span>
            {subtitle ? <span className="block truncate text-sm text-mute">{subtitle}</span> : null}
          </span>
          {count != null ? (
            <span className="shrink-0 rounded-full bg-raised px-2.5 py-0.5 text-[11px] font-black text-mute tabular-nums">{count}</span>
          ) : null}
          {action}
        </div>
        <div className="mt-3">{children}</div>
      </section>
    );
  }
  return (
    <section aria-label={title} className={className}>
      <div className="flex min-h-14 items-center gap-2 px-1">
        <button
          type="button"
          aria-expanded={open}
          aria-label={`${open ? "Zwiń" : "Rozwiń"} sekcję ${title}`}
          onClick={toggle}
          className="flex min-h-14 min-w-0 flex-1 items-center gap-1.5 rounded-[20px] px-1 text-left transition-colors duration-200 hover:bg-ink active:bg-raised"
        >
          <Chevron open={open} />
          <span className="min-w-0">
            <span className="block truncate text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">{title}</span>
            {subtitle ? <span className="block truncate text-sm text-mute">{subtitle}</span> : null}
          </span>
          {count != null ? (
            <span className="shrink-0 rounded-full bg-raised px-2.5 py-0.5 text-[11px] font-black text-mute tabular-nums">{count}</span>
          ) : null}
        </button>
        {action}
      </div>
      <div hidden={!open} className="mt-3">{children}</div>
    </section>
  );
}
