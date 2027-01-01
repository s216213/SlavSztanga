"use client";

/** Plany: jeden segment Dzień/Bloki (szablony są zakładką planów dnia), bez hero-kart. */

import Link from "next/link";
import { PlansScreen } from "@/components/plans";
import { ProgramsScreen } from "@/components/programs";

export type PlansTab = "day" | "long";

const TABS: { key: PlansTab; href: string; label: string }[] = [
  { key: "day", href: "/plans", label: "Dzień" },
  { key: "long", href: "/programs", label: "Bloki" },
];

export function PlansHub({ tab }: { tab: PlansTab }) {
  return (
    <div className="flex flex-col gap-5">
      <header>
        <h1 className="text-3xl leading-none font-semibold tracking-[-0.03em] sm:text-4xl">Plany</h1>
        <nav aria-label="Rodzaj planów" className="mt-4 inline-flex rounded-full border border-line bg-card p-1">
          {TABS.map((item) => {
            const active = item.key === tab;
            return (
              <Link
                key={item.key}
                href={item.href}
                aria-current={active ? "page" : undefined}
                className={`flex min-h-12 items-center rounded-full px-6 text-[15px] font-bold transition-colors duration-200 ${
                  active ? "bg-accent text-on-accent" : "text-mute hover:text-paper"
                }`}
              >
                {item.label}
              </Link>
            );
          })}
        </nav>
      </header>
      {tab === "day" ? <PlansScreen /> : <ProgramsScreen />}
    </div>
  );
}
