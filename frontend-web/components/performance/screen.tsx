"use client";

import { useEffect, useMemo, useState } from "react";
import { tabListKeyDown } from "@/components/tabs";
import { useSearchParams } from "next/navigation";
import { Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useFlags } from "@/lib/flags-context";
import { useSession } from "@/lib/session";
import type { Athlete } from "@/lib/types";
import { StartsSection } from "./starts";
import { StatsSection } from "./stats";
import { WeighInSection } from "./weigh-in";

type Tab = "stats" | "starts" | "weigh";

/** Minimalne zakładki: Statystyki / Starty / Ważenie (flagi ukrywają sekcje). */
export function PerformanceScreen() {
  const session = useSession();
  const { flags } = useFlags();
  const params = useSearchParams();
  const paramAthlete = params.get("athlete");
  const paramTab = params.get("tab");
  const staff = session.mode !== "athlete";
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [picked, setPicked] = useState<string | null>(null);
  const [tab, setTab] = useState<Tab>(paramTab === "starts" || paramTab === "weigh" ? paramTab : "stats");

  useEffect(() => {
    if (staff) api<Athlete[]>("/athletes").then((rows) => setAthletes(rows.filter((row) => !row.hidden))).catch(() => setAthletes([]));
  }, [staff]);

  const athleteId = paramAthlete ?? picked ?? session.athlete?.user_id ?? athletes[0]?.user_id ?? null;
  const athlete = athletes.find((row) => row.user_id === athleteId);
  const own = athleteId != null && athleteId === session.athlete?.user_id;
  const tabs = useMemo(() => [
    ...(flags.stats ? [{ id: "stats" as Tab, label: "Statystyki" }] : []),
    ...(flags.start_history ? [{ id: "starts" as Tab, label: "Historia startów" }] : []),
    { id: "weigh" as Tab, label: "Ważenie" },
  ], [flags.stats, flags.start_history]);
  const active = tabs.some((item) => item.id === tab) ? tab : tabs[0].id;

  if (session.status === "loading") return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle
        title={staff && athlete ? athlete.display_name : "Postępy"}
        hint="Statystyki, historia startów i ważenie — szczegóły w oknach."
        action={staff && athletes.length > 1 ? (
          <div className="w-64 max-w-full">
            <Field label="Zawodnik">
              <select className={fieldClass} value={athleteId ?? ""} onChange={(e) => setPicked(e.target.value)}>
                {athletes.map((row) => <option key={row.user_id} value={row.user_id}>{row.display_name}</option>)}
              </select>
            </Field>
          </div>
        ) : undefined}
      />
      {!athleteId ? (
        <Empty title="Brak zawodnika" text={staff ? "Dodaj zawodnika, aby zobaczyć jego statystyki i starty." : "Twoje konto nie ma profilu zawodnika."}
          href={staff ? "/athletes/new" : undefined} action={staff ? "Dodaj zawodnika" : undefined} />
      ) : (
        <>
          <div className="scrollbar-none flex gap-2 overflow-x-auto" role="tablist" onKeyDown={tabListKeyDown} aria-label="Postępy">
            {tabs.map((item) => (
              <button key={item.id} type="button" role="tab" aria-selected={active === item.id} tabIndex={active === item.id ? 0 : -1} onClick={() => setTab(item.id)}
                className={`min-h-12 shrink-0 rounded-full px-4 text-sm font-semibold ${active === item.id ? "bg-accent text-on-accent" : "border border-line text-mute hover:text-paper"}`}>
                {item.label}
              </button>
            ))}
          </div>
          <div role="tabpanel" aria-label="Wybrana sekcja postępów">
          {active === "stats" ? <StatsSection key={`stats-${athleteId}`} athleteId={athleteId} /> : null}
          {active === "starts" ? <StartsSection key={`starts-${athleteId}`} athleteId={athleteId} canEdit={staff} /> : null}
          {active === "weigh" ? (
            <WeighInSection key={`weigh-${athleteId}`} athleteId={athleteId} own={own || !staff}
              category={athlete?.weight_category ?? session.athlete?.weight_category ?? null} />
          ) : null}
          </div>
        </>
      )}
    </div>
  );
}
