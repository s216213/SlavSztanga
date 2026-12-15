"use client";

import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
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
    setToasts((current) => [...current, { id, text, undo }]);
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

  useEffect(() => {
    feedbackBridge.toast = toast;
    feedbackBridge.confirm = confirm;
  }, [toast, confirm]);

  return (
    <FeedbackContext.Provider value={{ toast, confirm }}>
      {children}
      <div className="fixed right-4 bottom-6 z-50 flex w-[min(24rem,calc(100%-2rem))] flex-col gap-2" aria-live="polite">
        {toasts.map((item) => (
          <div key={item.id} className="flex items-center justify-between gap-3 rounded-2xl border border-line bg-card px-4 py-3">
            <p>{item.text}</p>
            {item.undo ? (
              <button
                type="button"
                className="min-h-11 font-medium text-accent"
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
        <div className="fixed inset-0 z-50 grid place-items-center bg-black/50 p-4" role="dialog" aria-modal="true">
          <div className="w-full max-w-md rounded-2xl border border-line bg-card p-5">
            <p className="text-lg">{confirmState.text}</p>
            <div className="mt-4 flex justify-end gap-2">
              <Button
                tone="line"
                onClick={() => {
                  confirmState.resolve(false);
                  setConfirmState(null);
                }}
              >
                Anuluj
              </Button>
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
