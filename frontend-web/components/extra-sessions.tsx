"use client";
import { useEffect, useState } from "react";
import { Badge, Card, Empty, PageTitle, Pending } from "@/components/ui";
import { api } from "@/lib/api";

type Exercise = { exercise_name: string; sets: number; reps: number; load_type: string; load_value: number; notes?: string };
type Performed = { exercise_name: string; set_index: number; reps: number; weight_kg: number; skipped: boolean; success: boolean };
type ExtraSession = {
  assignment_id: string; display_name: string; date: string; plan_name: string;
  location_label: string; location_name?: string; session_type_label: string;
  starts_at_time?: string | null; confirmation_status: string;
  exercises: Exercise[]; performed_sets: Performed[];
};

export function ExtraSessionsScreen() {
  const [rows, setRows] = useState<ExtraSession[] | null>(null);
  useEffect(() => {
    let live = true;
    api<{ sessions: ExtraSession[] }>("/sessions/extra")
      .then((d) => { if (live) setRows(d.sessions); })
      .catch(() => { if (live) setRows([]); });
    return () => { live = false; };
  }, []);
  return (
    <>
      <PageTitle title="Treningi dodatkowe" hint="Własne treningi zawodników poza planami treningowymi — ćwiczenia i wykonane serie." />
      {rows === null ? <Pending /> : rows.length === 0 ? (
        <Empty title="Brak treningów dodatkowych" text="Gdy zawodnik doda własny trening, pojawi się tutaj, a nie w planach." />
      ) : (
        <div className="grid gap-4">
          {rows.map((row) => (
            <Card key={row.assignment_id}>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h2 className="text-lg font-extrabold">{row.display_name} · {row.plan_name}</h2>
                  <p className="mt-1 text-sm text-mute">
                    {row.date.slice(0, 10)}{row.starts_at_time ? ` · ${row.starts_at_time}` : ""} · {row.location_label}
                    {row.location_name ? ` · ${row.location_name}` : ""}
                  </p>
                </div>
                <div className="flex gap-2">
                  <Badge>{row.session_type_label}</Badge>
                  {row.confirmation_status === "pending" ? <Badge tone="warn">Do potwierdzenia</Badge> : null}
                </div>
              </div>
              {row.exercises.length ? (
                <ul className="mt-4 grid gap-2">
                  {row.exercises.map((ex, i) => (
                    <li key={i} className="rounded-2xl border border-line px-4 py-3 text-sm">
                      <span className="font-bold">{ex.exercise_name}</span>{" "}
                      {ex.sets} × {ex.reps}
                      {ex.load_value ? ` · ${ex.load_value}${ex.load_type === "percent" ? "% rekordu" : " kg"}` : ""}
                      {ex.notes ? <span className="text-mute"> · {ex.notes}</span> : null}
                    </li>
                  ))}
                </ul>
              ) : <p className="mt-4 text-sm text-mute">Bez wpisanych ćwiczeń.</p>}
              {row.performed_sets.length ? (
                <div className="mt-4">
                  <h3 className="text-sm font-extrabold">Wykonane serie</h3>
                  <ul className="mt-2 grid gap-1 text-sm text-mute">
                    {row.performed_sets.map((s, i) => (
                      <li key={i}>{s.exercise_name} — seria {s.set_index + 1}: {s.reps} × {s.weight_kg} kg{s.skipped ? " (pominięta)" : s.success ? "" : " (niezaliczona)"}</li>
                    ))}
                  </ul>
                </div>
              ) : null}
            </Card>
          ))}
        </div>
      )}
    </>
  );
}
