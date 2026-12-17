"use client";

import { useEffect } from "react";
import { installWebCrashReporting, registerServiceWorker } from "@/lib/pwa";

/** Rejestruje service workera (powłoka offline) raz po wejściu na stronę. */
export function ServiceWorkerRegister() {
  useEffect(() => {
    void registerServiceWorker();
    installWebCrashReporting();
  }, []);
  return null;
}
