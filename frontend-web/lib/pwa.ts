import { api } from "./api";
import { urlBase64ToUint8Array } from "./pwa-key";

export { urlBase64ToUint8Array };

/** PWA + Web Push: rejestracja service workera i subskrypcja per konto. */


export function webPushSupported(): boolean {
  return (
    typeof window !== "undefined" &&
    "serviceWorker" in navigator &&
    "PushManager" in window &&
    "Notification" in window
  );
}

export async function registerServiceWorker(): Promise<ServiceWorkerRegistration | null> {
  if (typeof window === "undefined" || !("serviceWorker" in navigator)) return null;
  try {
    return await navigator.serviceWorker.register("/sw.js", { scope: "/" });
  } catch {
    return null;
  }
}

export type WebPushConfig = {
  enabled: boolean;
  public_key: string | null;
  subscriptions: number;
};

export async function fetchWebPushConfig(): Promise<WebPushConfig> {
  return api<WebPushConfig>("/push/web/config");
}

async function saveSubscription(subscription: PushSubscription): Promise<void> {
  const json = subscription.toJSON();
  await api("/push/web/subscribe", {
    method: "POST",
    body: JSON.stringify({
      endpoint: subscription.endpoint,
      keys: { p256dh: json.keys?.p256dh ?? "", auth: json.keys?.auth ?? "" },
      user_agent: navigator.userAgent,
    }),
  });
}

/**
 * Włącza powiadomienia w tej przeglądarce dla zalogowanego konta.
 * Zwraca czytelny komunikat błędu po polsku albo null przy sukcesie.
 */
export async function enableWebPush(): Promise<string | null> {
  if (!webPushSupported()) {
    return "Ta przeglądarka nie obsługuje powiadomień Web Push. Na iPhonie dodaj SlavSztangę do ekranu początkowego i otwórz ją stamtąd.";
  }
  const config = await fetchWebPushConfig();
  if (!config.enabled || !config.public_key) {
    return "Web Push nie jest jeszcze włączony na serwerze (brak kluczy VAPID). Daj znać trenerowi.";
  }
  const permission = await Notification.requestPermission();
  if (permission !== "granted") {
    return "Przeglądarka nie dostała zgody na powiadomienia. Zezwól na nie w ustawieniach witryny.";
  }
  const registration = await registerServiceWorker();
  if (!registration) return "Nie udało się uruchomić service workera.";
  const existing = await registration.pushManager.getSubscription();
  const subscription =
    existing ??
    (await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: urlBase64ToUint8Array(config.public_key) as BufferSource,
    }));
  await saveSubscription(subscription);
  return null;
}

/** Wyłącza powiadomienia tej przeglądarki i usuwa subskrypcję z konta. */
export async function disableWebPush(): Promise<void> {
  if (!webPushSupported()) return;
  const registration = await navigator.serviceWorker.getRegistration("/");
  const subscription = await registration?.pushManager.getSubscription();
  if (!subscription) return;
  try {
    await api("/push/web/unsubscribe", {
      method: "POST",
      body: JSON.stringify({ endpoint: subscription.endpoint }),
    });
  } finally {
    await subscription.unsubscribe().catch(() => undefined);
  }
}

/**
 * Po zalogowaniu: jeśli przeglądarka ma już zgodę i subskrypcję,
 * przepnij ją na bieżące konto (push jest personalny). Bez zgody
 * niczego nie wymuszamy — włączenie jest decyzją użytkownika.
 */
export async function syncWebPushSubscription(): Promise<void> {
  if (!webPushSupported() || Notification.permission !== "granted") return;
  try {
    const registration = await registerServiceWorker();
    const subscription = await registration?.pushManager.getSubscription();
    if (subscription) await saveSubscription(subscription);
  } catch {
    // synchronizacja subskrypcji jest best-effort
  }
}

export async function currentWebPushEndpoint(): Promise<string | null> {
  if (!webPushSupported()) return null;
  const registration = await navigator.serviceWorker.getRegistration("/");
  const subscription = await registration?.pushManager.getSubscription();
  return subscription?.endpoint ?? null;
}

/** Raport błędu JS do backendu (panel Dev tools), maks. kilka na sesję. */
let crashReportsSent = 0;
export function installWebCrashReporting() {
  if (typeof window === "undefined") return;
  const send = (message: string, stack: string) => {
    if (crashReportsSent >= 5 || !message) return;
    crashReportsSent += 1;
    void fetch("/api/v1/crash-reports", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        app: "web",
        app_version: process.env.NEXT_PUBLIC_APP_VERSION ?? "",
        version_code: 0,
        platform: navigator.userAgent.slice(0, 120),
        message: message.slice(0, 500),
        stack: stack.slice(0, 20000),
      }),
      keepalive: true,
    }).catch(() => undefined);
  };
  window.addEventListener("error", (event) => {
    send(event.message || "Błąd JavaScript", event.error?.stack ?? "");
  });
  window.addEventListener("unhandledrejection", (event) => {
    const reason = event.reason as { message?: string; stack?: string } | undefined;
    send(reason?.message ?? String(event.reason ?? "Unhandled rejection"), reason?.stack ?? "");
  });
}
