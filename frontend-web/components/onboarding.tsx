"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Button, Icon } from "@/components/ui";
import { useSession } from "@/lib/session";
import type { Mode } from "@/lib/types";

/**
 * Onboarding Redesign 2026: krótki przewodnik (3 kroki) pokazywany raz
 * na konto w danym trybie; ponowne otwarcie zdarzeniem
 * "slavsztanga-onboarding" (przycisk „Przewodnik" w nawigacji).
 * Stan trzymany lokalnie per konto+tryb — bez zmian w API.
 */

const STORAGE_PREFIX = "slavsztanga.onboarding.v1";

type Step = { icon: string; title: string; text: string; href: string; action: string };

const stepsByMode: Record<Mode, Step[]> = {
  athlete: [
    {
      icon: "today",
      title: "Plan na dziś jest pierwszy",
      text: "Otwierasz aplikację i od razu widzisz trening. Raportuj serie na bieżąco — trener widzi postęp bez dopytywania.",
      href: "/today",
      action: "Zobacz plan na dziś",
    },
    {
      icon: "records",
      title: "Rekordy zgłaszasz do akceptacji",
      text: "Nowy rekord zgłoś na ekranie Rekordy. Po akceptacji trenera staje się oficjalnym wynikiem i liczy się do Sinclaira.",
      href: "/records",
      action: "Przejdź do rekordów",
    },
    {
      icon: "events",
      title: "Zawody, obecność, skrzynka",
      text: "Zgłoszenia na zawody, ważenia i wiadomości od trenera masz w dolnej pigułkowej nawigacji. Reszta kryje się pod „Więcej”.",
      href: "/events",
      action: "Zobacz zawody",
    },
  ],
  coach: [
    {
      icon: "dashboard",
      title: "Pulpit dnia prowadzi Cię przez trening",
      text: "Kto zaczął, kto skończył, kto jest nieobecny — a zgłoszenia rekordów do akceptacji czekają na pulpicie.",
      href: "/dashboard",
      action: "Otwórz pulpit",
    },
    {
      icon: "plans",
      title: "Plany dnia i programy",
      text: "Treningi jednodniowe układaj w Plany dnia, dłuższe cykle w Programach. Procenty liczą się od rekordów zawodnika.",
      href: "/plans",
      action: "Przejdź do planów",
    },
    {
      icon: "athletes",
      title: "Zawodnicy, grupy, obecność",
      text: "Profile zawodników, grupy i lista obecności są w sekcji Klub. Wyszukiwarka ⌘K znajdzie każdego w sekundę.",
      href: "/athletes",
      action: "Zobacz zawodników",
    },
  ],
  admin: [
    {
      icon: "admin",
      title: "Superadmin działa tylko w webie",
      text: "Panel platformy, konta, ustawienia i dev tools istnieją wyłącznie tutaj — aplikacje mobilne ich nie mają.",
      href: "/admin",
      action: "Otwórz panel platformy",
    },
    {
      icon: "users",
      title: "Konta i role",
      text: "Zakładaj konta trenerów i zawodników, resetuj hasła i zarządzaj ukrytymi kontami w sekcji Konta.",
      href: "/admin/users",
      action: "Przejdź do kont",
    },
    {
      icon: "dev",
      title: "Flagi funkcji zamiast aktualizacji",
      text: "Nowe funkcje włączaj flagami w Dev tools — bez wymuszania aktualizacji aplikacji u zawodników.",
      href: "/admin/dev",
      action: "Otwórz dev tools",
    },
  ],
};

export function openOnboarding() {
  window.dispatchEvent(new Event("slavsztanga-onboarding"));
}

export function Onboarding() {
  const session = useSession();
  const [step, setStep] = useState(0);
  const [reopened, setReopened] = useState(false);
  const [dismissedKey, setDismissedKey] = useState<string | null>(null);
  const userId = session.user?.id;
  const mode = session.mode;
  const storageKey = userId ? `${STORAGE_PREFIX}.${userId}.${mode}` : null;
  // Sesja "ready" istnieje tylko po stronie klienta, więc odczyt localStorage
  // w renderze jest bezpieczny i nie wymaga efektu.
  const seen =
    storageKey && typeof window !== "undefined"
      ? Boolean(localStorage.getItem(storageKey))
      : true;
  const open =
    session.status === "ready" &&
    Boolean(userId) &&
    !session.user?.must_change_password &&
    (reopened || (!seen && dismissedKey !== storageKey));

  useEffect(() => {
    const reopen = () => {
      setStep(0);
      setReopened(true);
    };
    window.addEventListener("slavsztanga-onboarding", reopen);
    return () => window.removeEventListener("slavsztanga-onboarding", reopen);
  }, []);

  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") finish();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
    // finish zależy od bieżącego konta/trybu
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, storageKey]);

  if (!open) return null;
  const steps = stepsByMode[mode];
  const current = steps[step];
  const last = step === steps.length - 1;

  function finish() {
    if (storageKey) localStorage.setItem(storageKey, "done");
    setDismissedKey(storageKey);
    setReopened(false);
  }

  return (
    <div
      className="fixed inset-0 z-[60] grid place-items-end p-3 sm:place-items-center sm:p-6"
      role="dialog"
      aria-modal="true"
      aria-label="Przewodnik po SlavSztandze"
    >
      <button
        type="button"
        aria-label="Zamknij przewodnik"
        className="fade-in absolute inset-0 h-full w-full bg-[var(--overlay)]"
        onClick={finish}
      />
      <section className="sheet-up relative w-full max-w-lg rounded-[32px] border border-line bg-card p-6 shadow-[var(--shadow-overlay)] sm:p-8">
        <div className="flex items-start justify-between gap-4">
          <span className="grid h-14 w-14 shrink-0 place-items-center rounded-full bg-[var(--accent-container)] text-[var(--on-accent-container)]">
            <Icon name={current.icon} />
          </span>
          <button
            type="button"
            onClick={finish}
            className="min-h-12 rounded-full px-4 text-sm font-bold text-mute transition-colors hover:bg-ink hover:text-paper active:bg-raised"
          >
            Pomiń
          </button>
        </div>
        <p className="mt-6 text-xs font-black tracking-[0.18em] text-accent-text uppercase">
          SlavSztanga · krok {step + 1} z {steps.length}
        </p>
        <h2 className="mt-2 text-[26px] leading-tight font-black">{current.title}</h2>
        <p className="mt-3 text-[15px] leading-relaxed text-mute">{current.text}</p>
        <div className="mt-6 flex items-center gap-2" aria-hidden>
          {steps.map((item, index) => (
            <span
              key={item.title}
              className={`h-2 rounded-full transition-all duration-300 ${
                index === step ? "w-10 bg-accent" : "w-2 bg-line"
              }`}
            />
          ))}
        </div>
        <div className="mt-7 flex flex-wrap items-center gap-2">
          {step > 0 ? (
            <Button tone="line" onClick={() => setStep(step - 1)}>
              Wstecz
            </Button>
          ) : null}
          <Link
            href={current.href}
            onClick={finish}
            className="inline-flex min-h-12 items-center rounded-full border border-line bg-card px-6 text-[15px] font-bold transition-colors hover:bg-ink active:bg-raised"
          >
            {current.action}
          </Link>
          <Button
            className="ml-auto"
            onClick={() => (last ? finish() : setStep(step + 1))}
          >
            {last ? "Zaczynamy" : "Dalej"}
          </Button>
        </div>
      </section>
    </div>
  );
}
