"use client";

/**
 * Plany (premium 2.0): jedna strona, dwie wyraźne funkcje.
 * 1) Treningi jednodniowe (/plans) — plany dnia rozpisywane na bieżąco:
 *    przypisania na dzień, kreator planu dnia, szablony tygodnia.
 * 2) Plany długoterminowe (/programs) — programy i bloki na tygodnie/miesiące:
 *    progresja, oś tygodni, generowanie sesji, publikacja etapami.
 * Zakładki są linkami, więc deep linki i przycisk wstecz działają jak dotąd.
 */

import Link from "next/link";
import { Icon } from "@/components/ui";
import { PlansScreen } from "@/components/plans";
import { ProgramsScreen } from "@/components/programs";

export type PlansTab = "day" | "long";

const TABS: {
  key: PlansTab;
  href: string;
  icon: string;
  title: string;
  hint: string;
  points: string[];
}[] = [
  {
    key: "day",
    href: "/plans",
    icon: "today",
    title: "Treningi jednodniowe",
    hint: "Rozpisywane na bieżąco, dzień po dniu.",
    points: ["Przypisania na wybrany dzień", "Kreator planu dnia", "Szablony tygodnia i kopiowanie"],
  },
  {
    key: "long",
    href: "/programs",
    icon: "progress",
    title: "Plany długoterminowe",
    hint: "Programy i bloki na tygodnie oraz miesiące.",
    points: ["Bloki i progresja tygodni", "Generowanie sesji z szablonu", "Publikacja etapami i realizacja"],
  },
];

export function PlansHub({ tab }: { tab: PlansTab }) {
  return (
    <div className="flex flex-col gap-6">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span
          aria-hidden
          className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl"
        />
        <span
          aria-hidden
          className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]"
        />
        <div className="relative">
          <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
            <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
            Planowanie
          </p>
          <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
            Plany treningowe
          </h1>
          <p className="mt-2.5 max-w-2xl text-sm leading-relaxed text-mute">
            Dwie funkcje w jednym miejscu: treningi jednodniowe rozpisujesz na bieżąco,
            a plany długoterminowe układają bloki i progresję na całe tygodnie.
          </p>

          <nav aria-label="Rodzaj planów" className="mt-6 grid gap-3 sm:grid-cols-2">
            {TABS.map((item) => {
              const active = item.key === tab;
              return (
                <Link
                  key={item.key}
                  href={item.href}
                  aria-current={active ? "page" : undefined}
                  className={`group relative overflow-hidden rounded-[24px] border p-4 transition-all duration-300 ease-[cubic-bezier(.22,1,.36,1)] sm:p-5 ${
                    active
                      ? "border-accent/60 bg-[linear-gradient(140deg,rgba(212,245,66,0.16),rgba(212,245,66,0.04)_60%)] shadow-[0_20px_44px_-24px_rgba(212,245,66,0.55)]"
                      : "border-line bg-ink/50 hover:-translate-y-0.5 hover:border-accent/40 hover:bg-raised/70"
                  }`}
                >
                  {active ? (
                    <span
                      aria-hidden
                      className="absolute inset-x-0 top-0 h-[3px] bg-[linear-gradient(90deg,transparent,var(--accent),transparent)]"
                    />
                  ) : null}
                  <span className="flex items-start gap-3.5">
                    <span
                      aria-hidden
                      className={`grid h-12 w-12 shrink-0 place-items-center rounded-2xl border transition ${
                        active
                          ? "border-accent bg-accent text-on-accent shadow-[0_12px_28px_-12px_rgba(212,245,66,0.95)]"
                          : "border-line bg-raised text-mute group-hover:border-accent/40 group-hover:text-accent-text"
                      }`}
                    >
                      <Icon name={item.icon} />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="flex flex-wrap items-center gap-2">
                        <span className="text-lg leading-tight font-extrabold tracking-[-0.01em]">
                          {item.title}
                        </span>
                        {active ? (
                          <span className="rounded-full bg-accent px-2 py-0.5 text-[10px] font-black tracking-[0.14em] text-on-accent uppercase">
                            Aktywna
                          </span>
                        ) : null}
                      </span>
                      <span className="mt-1 block text-sm text-mute">{item.hint}</span>
                      <span className="mt-3 flex flex-wrap gap-1.5">
                        {item.points.map((point) => (
                          <span
                            key={point}
                            className={`rounded-full border px-2.5 py-1 text-[11px] font-semibold ${
                              active
                                ? "border-accent/40 bg-accent/10 text-accent-text"
                                : "border-line bg-raised/70 text-mute"
                            }`}
                          >
                            {point}
                          </span>
                        ))}
                      </span>
                    </span>
                    <span
                      aria-hidden
                      className={`mt-1 shrink-0 transition-transform duration-300 group-hover:translate-x-0.5 ${
                        active ? "text-accent-text" : "text-faint"
                      }`}
                    >
                      <Icon name="arrowRight" />
                    </span>
                  </span>
                </Link>
              );
            })}
          </nav>
        </div>
      </header>

      {tab === "day" ? <PlansScreen /> : <ProgramsScreen />}
    </div>
  );
}
