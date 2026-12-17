"use client";

import { useCallback, useEffect, useState } from "react";
import { Banner, Button, Card } from "@/components/ui";
import { useFeedback } from "@/components/feedback";
import {
  currentWebPushEndpoint,
  disableWebPush,
  enableWebPush,
  fetchWebPushConfig,
  installWebCrashReporting,
  registerServiceWorker,
  webPushSupported,
} from "@/lib/pwa";

/** Rejestruje service workera (powłoka offline) raz po wejściu na stronę. */
export function ServiceWorkerRegister() {
  useEffect(() => {
    void registerServiceWorker();
    installWebCrashReporting();
  }, []);
  return null;
}

type PushState = "loading" | "unsupported" | "disabled-server" | "off" | "on" | "denied";

/** Karta „Powiadomienia w przeglądarce” (Web Push per konto). */
export function WebPushCard() {
  const feedback = useFeedback();
  const [state, setState] = useState<PushState>("loading");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  const refresh = useCallback(async () => {
    if (!webPushSupported()) {
      setState("unsupported");
      return;
    }
    try {
      const config = await fetchWebPushConfig();
      if (!config.enabled) {
        setState("disabled-server");
        return;
      }
      if (Notification.permission === "denied") {
        setState("denied");
        return;
      }
      const endpoint = await currentWebPushEndpoint();
      setState(endpoint ? "on" : "off");
    } catch {
      setState("off");
    }
  }, []);

  useEffect(() => {
    let live = true;
    if (!webPushSupported()) {
      queueMicrotask(() => {
        if (live) setState("unsupported");
      });
      return () => {
        live = false;
      };
    }
    fetchWebPushConfig()
      .then(async (config) => {
        if (!live) return;
        if (!config.enabled) setState("disabled-server");
        else if (Notification.permission === "denied") setState("denied");
        else setState((await currentWebPushEndpoint()) ? "on" : "off");
      })
      .catch(() => {
        if (live) setState("off");
      });
    return () => {
      live = false;
    };
  }, []);

  async function toggle() {
    setPending(true);
    setError(null);
    try {
      if (state === "on") {
        await disableWebPush();
        feedback.toast("Wyłączono powiadomienia w tej przeglądarce");
      } else {
        const problem = await enableWebPush();
        if (problem) {
          setError(problem);
        } else {
          feedback.toast("Powiadomienia w przeglądarce włączone dla Twojego konta");
        }
      }
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Nie udało się zmienić ustawienia.");
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-lg font-extrabold">Powiadomienia w przeglądarce</h2>
          <p className="mt-1 text-sm text-mute">
            {state === "on"
              ? "Włączone dla Twojego konta na tej przeglądarce — plan, wiadomości i zawody przyjdą też tutaj, obok aplikacji Android."
              : state === "unsupported"
                ? "Ta przeglądarka nie obsługuje Web Push. Na iPhonie dodaj SlavSztangę do ekranu początkowego (Udostępnij → Do ekranu początkowego) i otwórz ją stamtąd."
                : state === "disabled-server"
                  ? "Serwer nie ma jeszcze kluczy VAPID, więc Web Push jest wyłączony. Powiadomienia w aplikacji Android działają normalnie."
                  : state === "denied"
                    ? "Przeglądarka blokuje powiadomienia dla tej witryny. Zezwól na nie w ustawieniach witryny, potem wróć tutaj."
                    : "Włącz, aby dostawać powiadomienia swojego konta także w przeglądarce — osobno dla każdego konta i urządzenia."}
          </p>
        </div>
        {state !== "loading" && state !== "unsupported" && state !== "disabled-server" ? (
          <Button tone={state === "on" ? "line" : undefined} disabled={pending} onClick={() => void toggle()}>
            {pending ? "Chwila…" : state === "on" ? "Wyłącz" : "Włącz powiadomienia"}
          </Button>
        ) : null}
      </div>
      {error ? (
        <div className="mt-3">
          <Banner kind="error">{error}</Banner>
        </div>
      ) : null}
      <p className="mt-3 text-xs text-faint">
        SlavSztangę możesz też zainstalować jak aplikację: menu przeglądarki → „Zainstaluj aplikację”
        (na telefonie: „Dodaj do ekranu głównego”). Działa wtedy powłoka offline.
      </p>
    </Card>
  );
}
