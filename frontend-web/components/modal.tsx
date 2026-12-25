"use client";

/**
 * Wspólny modal premium (ciemny panel + limonka): formularze i potwierdzenia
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
      <section aria-label={title} className="app-card rounded-[24px] border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] p-5">
        <div className="mb-4 flex items-start gap-3">
          {icon ? <span aria-hidden className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text"><Icon name={icon} /></span> : null}
          <div className="min-w-0 flex-1"><h2 className="text-lg font-extrabold">{title}</h2>{hint ? <p className="mt-1 text-sm text-mute">{hint}</p> : null}</div>
          <button type="button" onClick={onClose} aria-label="Zamknij" className="grid min-h-11 min-w-11 place-items-center rounded-full border border-line text-mute"><Icon name="close" /></button>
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
        className="fade-in absolute inset-0 cursor-default bg-black/70 backdrop-blur-sm"
      />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        tabIndex={-1}
        className={`sheet-up relative flex max-h-[92dvh] w-full flex-col overflow-hidden rounded-t-[28px] border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] shadow-[0_32px_80px_-24px_rgba(0,0,0,0.95)] outline-none sm:rounded-[28px] ${
          wide ? "sm:max-w-2xl" : "sm:max-w-lg"
        }`}
      >
        <span
          aria-hidden
          className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]"
        />
        <span
          aria-hidden
          className="pointer-events-none absolute -top-20 -right-14 h-44 w-44 rounded-full bg-accent/15 blur-3xl"
        />
        <div className="relative flex items-start gap-3 px-5 pt-5 pb-4 sm:px-6 sm:pt-6">
          {icon ? (
            <span
              aria-hidden
              className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]"
            >
              <Icon name={icon} />
            </span>
          ) : null}
          <div className="min-w-0 flex-1">
            <h2 className="text-lg leading-tight font-extrabold tracking-[-0.01em]">{title}</h2>
            {hint ? <p className="mt-1 text-sm leading-relaxed text-mute">{hint}</p> : null}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Zamknij"
            className="grid min-h-11 min-w-11 shrink-0 place-items-center rounded-full border border-line text-mute transition hover:border-accent/50 hover:text-paper"
          >
            <Icon name="close" />
          </button>
        </div>
        <div className="relative overflow-y-auto px-5 pb-[calc(20px+env(safe-area-inset-bottom))] sm:px-6 sm:pb-6">{children}</div>
      </div>
    </div>,
    document.body,
  );
}
