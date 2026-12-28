"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { Icon, Initials, VersionTag } from "@/components/ui";
import { openOnboarding } from "@/components/onboarding";
import { t } from "@/lib/i18n/pl";
import { ease, isActive, UnreadBadge } from "./nav";
import type { useShell } from "./use-shell";

type ShellState = ReturnType<typeof useShell>;

/** Arkusz „Więcej" (telefon) i paleta wyszukiwania ⌘K. */
export function ShellOverlays({
  shell,
  displayName,
  role,
  modeSelect,
}: {
  shell: ShellState;
  displayName: string;
  role: string;
  modeSelect: ReactNode;
}) {
  const {
    session,
    pathname,
    unread,
    theme,
    sheetOpen,
    paletteOpen,
    setSheetOpen,
    setPaletteOpen,
    paletteQuery,
    setPaletteQuery,
    setPaletteHits,
    paletteIndex,
    setPaletteIndex,
    paletteInputRef,
    sheetItems,
    paletteEntries,
    toggleTheme,
    paletteSubmit,
    paletteKeys,
  } = shell;
  return (
    <>
      {/* ── Arkusz „Więcej" (telefon) ──────────────────────────────── */}
      {sheetOpen ? (
        <div className="fixed inset-0 z-50 min-[1440px]:hidden" role="dialog" aria-modal="true" aria-label="Więcej sekcji">
          <button
            type="button"
            aria-label="Zamknij menu"
            className="fade-in absolute inset-0 h-full w-full bg-[var(--overlay)]"
            onClick={() => setSheetOpen(false)}
          />
          <div className="sheet-up absolute inset-x-0 bottom-0 max-h-[86dvh] overflow-y-auto overscroll-contain rounded-t-[32px] border-t border-line bg-card px-5 pt-3 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-[var(--shadow-overlay)]">
            <div aria-hidden className="mx-auto mb-4 h-1.5 w-12 rounded-full bg-line" />
            <div className="mb-4 flex items-center gap-3">
              <Initials name={displayName} />
              <div className="min-w-0 flex-1">
                <p className="truncate text-base font-bold">{displayName}</p>
                <p className="truncate text-sm text-mute">
                  {role} · CKS Slavia · Ruda Śląska
                </p>
              </div>
              <button
                type="button"
                aria-label="Zamknij menu"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-200 hover:bg-ink hover:text-paper active:bg-raised"
                onClick={() => setSheetOpen(false)}
              >
                <Icon name="close" />
              </button>
            </div>
            {modeSelect ? <div className="mb-4">{modeSelect}</div> : null}
            <nav aria-label="Pozostałe sekcje" className="flex flex-col gap-1">
              {sheetItems.map((item) => {
                const active = isActive(pathname, item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={`flex min-h-[54px] items-center gap-3 rounded-full px-4 text-[15px] font-bold transition-colors duration-200 ${ease} ${
                      active ? "bg-[var(--accent-container)] text-[var(--on-accent-container)]" : "text-paper hover:bg-ink active:bg-raised"
                    }`}
                  >
                    <Icon name={item.icon} />
                    <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    {item.badge ? <UnreadBadge unread={unread} className={active ? "bg-accent text-on-accent" : ""} /> : null}
                  </Link>
                );
              })}
            </nav>
            <div className="mt-4 flex gap-2 border-t border-line pt-4">
              <button
                type="button"
                className="min-h-12 flex-1 rounded-full border border-line bg-card text-sm font-bold transition-colors duration-200 hover:bg-ink active:bg-raised"
                onClick={() => { setSheetOpen(false); openOnboarding(); }}
              >
                Przewodnik
              </button>
              <button
                type="button"
                className="min-h-12 flex-1 rounded-full border border-line bg-card text-sm font-bold transition-colors duration-200 hover:bg-ink active:bg-raised"
                onClick={toggleTheme}
              >
                Motyw: {theme === "light" ? t.light : t.dark}
              </button>
              <button
                type="button"
                className="min-h-12 flex-1 rounded-full border border-line bg-card text-sm font-bold transition-colors duration-200 hover:bg-ink active:bg-raised"
                onClick={() => void session.logout()}
              >
                {t.signOut}
              </button>
            </div>
            {session.mode === "admin" ? (
              <p className="mt-4 text-center"><span className="inline-flex rounded-full bg-accent px-3 py-1 text-[11px] font-black tracking-wide text-on-accent uppercase">Superadmin · tylko web</span></p>
            ) : null}
            <p className="mt-4 text-center text-[11px] text-faint">
              <VersionTag />
            </p>
          </div>
        </div>
      ) : null}

      {/* ── Paleta wyszukiwania ⌘K ─────────────────────────────────── */}
      {paletteOpen ? (
        <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-label="Wyszukiwarka globalna">
          <button
            type="button"
            aria-label="Zamknij wyszukiwarkę"
            className="fade-in absolute inset-0 h-full w-full bg-[var(--overlay)]"
            onClick={() => setPaletteOpen(false)}
          />
          <div className="palette-in relative mx-auto mt-[max(16px,env(safe-area-inset-top))] w-[calc(100%-24px)] max-w-xl overflow-hidden rounded-[28px] border border-line bg-card shadow-[var(--shadow-overlay)] sm:mt-[10dvh]">
            <form onSubmit={paletteSubmit} className="flex items-center gap-2 border-b border-line px-4">
              <span className="shrink-0 text-mute">
                <Icon name="search" />
              </span>
              <label className="sr-only" htmlFor="palette-search">
                {t.search}
              </label>
              <input
                id="palette-search"
                ref={paletteInputRef}
                className="min-h-14 w-full min-w-0 bg-transparent text-base outline-none"
                placeholder="Szukaj zawodnika, planu, wydarzenia…"
                value={paletteQuery}
                onChange={(event) => {
                  setPaletteQuery(event.target.value);
                  setPaletteIndex(0);
                  if (event.target.value.trim().length < 2) setPaletteHits([]);
                }}
                onKeyDown={paletteKeys}
                autoComplete="off"
                enterKeyHint="search"
              />
              <kbd className="hidden shrink-0 rounded-lg border border-line bg-card px-2 py-0.5 text-[11px] font-bold text-mute sm:block">
                ESC
              </kbd>
              <button
                type="button"
                aria-label="Zamknij wyszukiwarkę"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-200 hover:bg-ink hover:text-paper active:bg-raised sm:hidden"
                onClick={() => setPaletteOpen(false)}
              >
                <Icon name="close" />
              </button>
            </form>
            <div className="max-h-[min(56dvh,480px)] overflow-y-auto overscroll-contain p-2" role="listbox" aria-label="Wyniki wyszukiwania">
              {paletteEntries.length === 0 ? (
                <p className="px-3 py-6 text-center text-sm text-mute">{t.noResults}</p>
              ) : (
                paletteEntries.map((entry, index) => (
                  <Link
                    key={`${entry.href}-${entry.label}-${index}`}
                    href={entry.href}
                    role="option"
                    aria-selected={index === paletteIndex}
                    onMouseEnter={() => setPaletteIndex(index)}
                    onClick={() => setPaletteOpen(false)}
                    className={`flex min-h-[54px] items-center gap-3 rounded-full px-4 transition-colors duration-200 ${ease} ${
                      index === paletteIndex ? "bg-[var(--accent-container)] text-paper" : "text-mute"
                    }`}
                  >
                    <span className={index === paletteIndex ? "text-accent-text" : ""}>
                      <Icon name={entry.icon} />
                    </span>
                    <span className="min-w-0 flex-1 truncate text-[15px] font-semibold text-paper">{entry.label}</span>
                    <span className="shrink-0 text-xs text-faint">{entry.hint}</span>
                  </Link>
                ))
              )}
            </div>
          </div>
        </div>
      ) : null}
    </>
  );
}
