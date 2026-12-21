/** PWA: rejestracja service workera (powłoka offline). */
import { apiOrigin } from "./api";

export async function registerServiceWorker(): Promise<ServiceWorkerRegistration | null> {
  if (typeof window === "undefined" || !("serviceWorker" in navigator)) return null;
  try {
    return await navigator.serviceWorker.register("/sw.js", { scope: "/" });
  } catch {
    return null;
  }
}

/** Raport błędu JS do backendu (panel Dev tools), maks. kilka na sesję. */
let crashReportsSent = 0;
export function installWebCrashReporting() {
  if (typeof window === "undefined") return;
  const send = (message: string, stack: string) => {
    if (crashReportsSent >= 5 || !message) return;
    crashReportsSent += 1;
    void fetch(`${apiOrigin()}/api/v1/crash-reports`, {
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
