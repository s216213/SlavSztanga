"use client";

import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { Button } from "@/components/ui";

type Toast = { id: number; text: string; undo?: () => void };
type ConfirmState = { text: string; resolve: (value: boolean) => void };

type FeedbackApi = {
  toast: (text: string, undo?: () => void) => void;
  confirm: (text: string) => Promise<boolean>;
};

const FeedbackContext = createContext<FeedbackApi | null>(null);

export function FeedbackProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);
  const [confirmState, setConfirmState] = useState<ConfirmState | null>(null);

  const toast = useCallback((text: string, undo?: () => void) => {
    const id = Date.now() + Math.random();
    // Ten sam komunikat dwa razy z rzędu = jeden toast, nie stos duplikatów.
    setToasts((current) => [...current.filter((item) => item.text !== text), { id, text, undo }]);
    window.setTimeout(() => {
      setToasts((current) => current.filter((item) => item.id !== id));
    }, 5000);
  }, []);

  const confirm = useCallback(
    (text: string) =>
      new Promise<boolean>((resolve) => {
        setConfirmState({ text, resolve });
      }),
    [],
  );

  const cancelRef = useRef<HTMLButtonElement | null>(null);
  useEffect(() => {
    if (!confirmState) return;
    cancelRef.current?.focus();
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        // Potwierdzenie jest nad modalem — Esc zamyka tylko je.
        event.stopPropagation();
        confirmState.resolve(false);
        setConfirmState(null);
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => window.removeEventListener("keydown", onKey, true);
  }, [confirmState]);

  useEffect(() => {
    feedbackBridge.toast = toast;
    feedbackBridge.confirm = confirm;
  }, [toast, confirm]);

  return (
    <FeedbackContext.Provider value={{ toast, confirm }}>
      {children}
      <div className="fixed right-4 bottom-24 z-[90] flex w-[min(24rem,calc(100%-2rem))] flex-col gap-2 sm:bottom-6" aria-live="polite">
        {toasts.map((item) => (
          <div key={item.id} className="toast-in flex items-center justify-between gap-3 rounded-[24px] border border-line bg-[var(--text)] px-5 py-3.5 text-[var(--bg)] shadow-[var(--shadow-overlay)]">
            <p>{item.text}</p>
            {item.undo ? (
              <button
                type="button"
                className="min-h-12 shrink-0 rounded-full px-3 font-bold text-[color-mix(in_srgb,var(--accent-text)_55%,var(--bg))] hover:underline"
                onClick={() => {
                  item.undo?.();
                  setToasts((current) => current.filter((toastItem) => toastItem.id !== item.id));
                }}
              >
                Cofnij
              </button>
            ) : null}
          </div>
        ))}
      </div>
      {confirmState ? (
        <div
          className="fade-in fixed inset-0 z-[80] grid place-items-center bg-[var(--overlay)] p-4"
          role="dialog"
          aria-modal="true"
          aria-label="Potwierdzenie"
          onClick={() => {
            confirmState.resolve(false);
            setConfirmState(null);
          }}
        >
          <div className="palette-in w-full max-w-md rounded-[28px] border border-line bg-card p-6 shadow-[var(--shadow-overlay)] sm:p-7" onClick={(e) => e.stopPropagation()}>
            <p className="text-lg leading-relaxed font-semibold">{confirmState.text}</p>
            <div className="mt-6 flex flex-wrap justify-end gap-2">
              <button
                ref={cancelRef}
                type="button"
                className="inline-flex min-h-12 items-center justify-center rounded-full border border-line bg-card px-6 text-[15px] font-bold transition-colors hover:bg-ink active:bg-raised"
                onClick={() => {
                  confirmState.resolve(false);
                  setConfirmState(null);
                }}
              >
                Anuluj
              </button>
              <Button
                tone="danger"
                onClick={() => {
                  confirmState.resolve(true);
                  setConfirmState(null);
                }}
              >
                Potwierdź
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </FeedbackContext.Provider>
  );
}

const feedbackBridge: FeedbackApi = {
  toast: () => undefined,
  confirm: async () => false,
};

export function useFeedback() {
  const context = useContext(FeedbackContext);
  return context ?? feedbackBridge;
}
