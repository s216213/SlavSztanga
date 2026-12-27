"use client";

/**
 * Wspólny modal premium (kremowy panel + czerwień): formularze i potwierdzenia
 * zamiast osadzonych kart na stronie. Telefon: arkusz od dołu, desktop:
 * wyśrodkowany panel. Zamykanie Esc i klikiem tła, fokus na pierwszym polu,
 * pułapka fokusu (Tab) i zwrot fokusu do elementu otwierającego.
 */

import { useEffect, useRef, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { Icon } from "@/components/ui";
import { useFlags } from "@/lib/flags-context";

export function Modal({
  open,
  onClose,
  title,
  hint,
  icon,
  wide = false,
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  hint?: string;
  icon?: string;
  wide?: boolean;
  children: ReactNode;
}) {
  const { flags } = useFlags();
  const panelRef = useRef<HTMLDivElement>(null);
  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open || !flags.modals) return;
    const previouslyFocused = document.activeElement as HTMLElement | null;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";

    const panel = panelRef.current;
    const focusables = () =>
      panel
        ? Array.from(
            panel.querySelectorAll<HTMLElement>(
              'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
            ),
          ).filter((el) => el.offsetParent !== null || el === document.activeElement)
        : [];
    // Fokus na pierwszym polu formularza, awaryjnie na przycisku zamykania.
    const firstField = panel?.querySelector<HTMLElement>(
      "input:not([disabled]):not([type='checkbox']):not([type='hidden']), select:not([disabled]), textarea:not([disabled])",
    );
    (firstField ?? focusables()[0] ?? panel)?.focus();

    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape") {
        event.preventDefault();
        onCloseRef.current();
        return;
      }
      if (event.key !== "Tab") return;
      const items = focusables();
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }
    document.addEventListener("keydown", onKey, true);
    return () => {
      document.removeEventListener("keydown", onKey, true);
      document.body.style.overflow = previousOverflow;
      previouslyFocused?.focus?.();
    };
  }, [open, flags.modals]);

  if (!open) return null;

  // Flaga modals=off: ten sam formularz inline na stronie, bez overlayu.
  if (!flags.modals) {
    return (
      <section aria-label={title} className="app-card border border-line bg-card p-6 sm:p-7">
        <div className="mb-4 flex items-start gap-3">
          {icon ? <span aria-hidden className="grid h-12 w-12 shrink-0 place-items-center rounded-full bg-[var(--accent-container)] text-[var(--on-accent-container)]"><Icon name={icon} /></span> : null}
          <div className="min-w-0 flex-1"><h2 className="text-lg font-extrabold">{title}</h2>{hint ? <p className="mt-1 text-sm text-mute">{hint}</p> : null}</div>
          <button type="button" onClick={onClose} aria-label="Zamknij" className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors hover:bg-ink hover:text-paper active:bg-raised"><Icon name="close" /></button>
        </div>
        {children}
      </section>
    );
  }

  return createPortal(
    <div className="fixed inset-0 z-[70] flex items-end justify-center sm:items-center sm:p-6" role="presentation">
      <button
        type="button"
        aria-label="Zamknij okno"
        onClick={onClose}
        className="fade-in absolute inset-0 cursor-default bg-[var(--overlay)]"
      />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        tabIndex={-1}
        className={`sheet-up relative flex max-h-[92dvh] w-full flex-col overflow-hidden rounded-t-[32px] border border-line bg-card shadow-[var(--shadow-overlay)] outline-none sm:rounded-[32px] ${
          wide ? "sm:max-w-2xl" : "sm:max-w-lg"
        }`}
      >
        <div className="relative flex items-start gap-4 px-5 pt-6 pb-4 sm:px-7 sm:pt-7">
          {icon ? (
            <span
              aria-hidden
              className="grid h-12 w-12 shrink-0 place-items-center rounded-full bg-[var(--accent-container)] text-[var(--on-accent-container)]"
            >
              <Icon name={icon} />
            </span>
          ) : null}
          <div className="min-w-0 flex-1">
            <h2 className="text-xl leading-tight font-extrabold tracking-[-0.02em]">{title}</h2>
            {hint ? <p className="mt-1 text-sm leading-relaxed text-mute">{hint}</p> : null}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Zamknij"
            className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors hover:bg-ink hover:text-paper active:bg-raised"
          >
            <Icon name="close" />
          </button>
        </div>
        <div className="relative overflow-y-auto overscroll-contain px-5 pb-[calc(24px+env(safe-area-inset-bottom))] sm:px-7 sm:pb-7">{children}</div>
      </div>
    </div>,
    document.body,
  );
}
