"use client";

import { useEffect } from "react";

/**
 * Granica błędów panelu. Po wdrożeniu nowej wersji otwarta karta może
 * próbować pobrać chunk/RSC starego buildu — wtedy jedno automatyczne
 * przeładowanie pobiera świeżą powłokę zamiast martwego ekranu
 * „This page couldn't load”.
 */
export default function PanelError({
  error,
  retry,
}: {
  error: unknown;
  retry?: () => void;
}) {
  useEffect(() => {
    const message = error instanceof Error ? error.message : String(error ?? "");
    const staleBuild =
      /chunk|dynamically imported module|failed to fetch|loading css|_next\/static/i.test(
        message,
      );
    if (!staleBuild) return;
    try {
      const key = "slavsztanga-stale-reload";
      if (sessionStorage.getItem(key)) return;
      sessionStorage.setItem(key, "1");
    } catch {
      return;
    }
    window.location.reload();
  }, [error]);

  return (
    <div className="flex flex-col items-start gap-4 rounded-[24px] border border-line bg-card p-6">
      <div>
        <h1 className="text-2xl font-black tracking-[-0.02em]">Nie udało się wczytać strony</h1>
        <p className="mt-2 max-w-xl text-sm leading-relaxed text-mute">
          To zwykle chwilowy problem po aktualizacji platformy. Odśwież stronę —
          dane konta i treningów są bezpieczne na serwerze.
        </p>
      </div>
      <div className="flex flex-wrap gap-2">
        <button
          type="button"
          onClick={() => window.location.reload()}
          className="inline-flex min-h-12 items-center rounded-full bg-accent px-6 text-[15px] font-bold text-on-accent shadow-[var(--shadow-accent)] transition-colors hover:bg-[var(--accent-hover)] active:scale-[0.98]"
        >
          Odśwież stronę
        </button>
        {retry ? (
          <button
            type="button"
            onClick={() => retry()}
            className="inline-flex min-h-12 items-center rounded-full border border-line bg-card px-6 text-[15px] font-bold transition-colors hover:bg-ink active:bg-raised"
          >
            Spróbuj ponownie
          </button>
        ) : null}
      </div>
    </div>
  );
}
