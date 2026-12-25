"use client";

import { useEffect, useState } from "react";
import { LineChart } from "@/components/charts";
import { Banner, Card, PageTitle, Pending, VersionTag } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import type { Stats } from "./shared";

export function AdminHome() {
  const [stats, setStats] = useState<Stats | null>(null);
  const [coaches, setCoaches] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<Stats>("/admin/stats")
      .then(setStats)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    // Widok Trener mają konta coach i superadmin — liczymy obie role.
    Promise.all([
      api<{ total: number }>("/admin/users?role=coach&limit=1"),
      api<{ total: number }>("/admin/users?role=superadmin&limit=1"),
    ])
      .then(([coachRows, adminRows]) => setCoaches(coachRows.total + adminRows.total))
      .catch(() => setCoaches(null));
  }, []);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!stats) return <Pending />;
  const cards = [
    [t.users, stats.users],
    ["Trenerzy", coaches ?? "—"],
    [t.athletes, stats.athletes],
    ["Wpisy dziennika", stats.logs],
    [t.dictionary, stats.exercises],
  ] as const;
  return (
    <div>
      <PageTitle title={t.admin} />
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-5">
        {cards.map(([label, value]) => (
          <Card key={label}>
            <p className="text-mute">{label}</p>
            <p className="text-3xl font-semibold sm:text-4xl">{value}</p>
          </Card>
        ))}
      </div>
      <div className="mt-4 grid gap-3 lg:grid-cols-2">
        <Card className="p-4">
          <LineChart
            points={(stats.series ?? []).map((row) => ({ x: row.date, y: row.logs }))}
            label="Wpisy dziennika, 14 dni"
            unit="wpisów"
            emptyText="Brak wpisów z ostatnich 14 dni. Wykres pojawi się po pierwszym zapisanym treningu."
          />
        </Card>
        <Card className="p-4">
          <LineChart
            points={(stats.series ?? []).map((row) => ({ x: row.date, y: row.present }))}
            label="Obecni, 14 dni"
            unit="osób"
            emptyText="Brak oznaczonej obecności z ostatnich 14 dni. Wykres pojawi się po odhaczeniu treningu."
          />
        </Card>
      </div>
      <p className="mt-4 text-xs text-faint">
        <VersionTag />
      </p>
    </div>
  );
}
