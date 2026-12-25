"use client";

/**
 * Onboarding 60 s: trzy kroki przy pierwszym wejściu na konto,
 * pomijalny jednym kliknięciem, możliwy do ponownego pokazania
 * z ustawień konta (zdarzenie slavsztanga-onboarding).
 */

import Link from "next/link";
import { useEffect, useState } from "react";
import { Icon } from "@/components/ui";
import { onboardingKey } from "@/lib/appearance";
import { useSession } from "@/lib/session";

type Step = { icon: string; title: string; text: string; href: string; action: string };

function stepsFor(mode: string): Step[] {
  if (mode === "athlete") {
    return [
      { icon: "today", title: "Plan na dziś jest pierwszy", text: "Otwórz „Dziś” — zobaczysz trening, a plan na jutro pojawi się wieczorem od 18:00.", href: "/today", action: "Zobacz dziś" },
      { icon: "checkCheck", title: "Raportuj serie wprost z planu", text: "Wpisz ciężar i powtórzenia po każdej serii. Trener widzi postęp bez dodatkowych wiadomości.", href: "/today", action: "Raportuj trening" },
      { icon: "bell", title: "Nic Ci nie umknie", text: "Powiadomienia zbierają plany, zawody i wiadomości trenera. Szybkie szukanie: ⌘K albo lupa.", href: "/notifications", action: "Otwórz powiadomienia" },
    ];
  }
  return [
    { icon: "athletes", title: "Zawodnicy pod ręką", text: "Karty zawodników prowadzą do profilu, rekordów i historii. Nowego dodasz jednym przyciskiem.", href: "/athletes", action: "Zobacz zawodników" },
    { icon: "plans", title: "Plany i szablony tygodnia", text: "Hub planów łączy dzień, bibliotekę i szablony Pn/Śr/Pt — tydzień przypiszesz grupie naraz.", href: "/plans", action: "Otwórz plany" },
    { icon: "search", title: "Szybkie wyszukiwanie ⌘K", text: "Zawodnik, plan, wydarzenie i ćwiczenie z każdego ekranu. Powiadomienia są pogrupowane po dniach.", href: "/notifications", action: "Otwórz powiadomienia" },
  ];
}

export function Onboarding() {
  const session = useSession();
  const userId = session.user?.id;
  const [dismissed, setDismissed] = useState(false);
  const [reopened, setReopened] = useState(false);
  const [step, setStep] = useState(0);

  useEffect(() => {
    const reopen = () => { setStep(0); setDismissed(false); setReopened(true); };
    window.addEventListener("slavsztanga-onboarding", reopen);
    return () => window.removeEventListener("slavsztanga-onboarding", reopen);
  }, []);

  // Shell montuje onboarding dopiero po wczytaniu sesji, więc odczyt
  // localStorage w renderze nie rozjeżdża hydratacji.
  let seen = true;
  if (userId) {
    try { seen = Boolean(localStorage.getItem(onboardingKey(userId))); } catch { seen = true; }
  }
  const open = Boolean(userId) && !dismissed && (reopened || !seen);
  if (!open || !userId) return null;
  const steps = stepsFor(session.mode);
  const current = steps[step];
  const last = step === steps.length - 1;

  function finish() {
    try {
      localStorage.setItem(onboardingKey(userId!), new Date().toISOString());
    } catch { /* ignoruj */ }
    setDismissed(true);
    setReopened(false);
  }

  return (
    <div className="fixed inset-0 z-[60] grid place-items-end bg-black/60 backdrop-blur-sm sm:place-items-center sm:p-4" role="dialog" aria-modal="true" aria-label="Wprowadzenie w 60 sekund">
      <div className="sheet-up w-full max-w-lg rounded-t-[28px] border border-line bg-card p-6 pb-[calc(24px+env(safe-area-inset-bottom))] shadow-[var(--ss-shadow-raised)] sm:rounded-[28px] sm:pb-6">
        <div className="flex items-center justify-between gap-3">
          <p className="text-[11px] font-black tracking-[0.18em] text-accent-text uppercase">
            SlavSztanga w 60 sekund · {step + 1}/{steps.length}
          </p>
          <button type="button" onClick={finish} className="min-h-11 rounded-full px-3 text-sm font-semibold text-mute hover:bg-raised hover:text-paper">
            Pomiń
          </button>
        </div>
        <div className="mt-2 flex gap-1.5" aria-hidden>
          {steps.map((item, index) => (
            <span key={item.title} className={`h-1.5 flex-1 rounded-full ${index <= step ? "bg-accent" : "bg-line"}`} />
          ))}
        </div>
        <span className="ss-empty-icon mt-6 !mx-0" aria-hidden><Icon name={current.icon} /></span>
        <h2 className="mt-4 text-2xl font-black tracking-[-0.02em]">{current.title}</h2>
        <p className="mt-2 leading-relaxed text-mute">{current.text}</p>
        <div className="mt-6 flex flex-wrap gap-2">
          {last ? (
            <Link href={current.href} onClick={finish} className="inline-flex min-h-12 flex-1 items-center justify-center gap-2 rounded-full bg-accent px-5 text-sm font-bold text-on-accent">
              {current.action}<Icon name="arrowRight" />
            </Link>
          ) : (
            <button type="button" onClick={() => setStep(step + 1)} className="inline-flex min-h-12 flex-1 items-center justify-center gap-2 rounded-full bg-accent px-5 text-sm font-bold text-on-accent">
              Dalej<Icon name="arrowRight" />
            </button>
          )}
          <Link href={current.href} onClick={finish} className="inline-flex min-h-12 items-center justify-center rounded-full border border-line px-5 text-sm font-semibold">
            {current.action}
          </Link>
        </div>
      </div>
    </div>
  );
}
