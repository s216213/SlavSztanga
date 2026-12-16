"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { Banner, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";

type Hit = { id: string; name: string; date?: string; kind?: string };
type Result = { exercises: Hit[]; athletes: Hit[]; plans: Hit[]; logs?: Hit[] };

function SearchBody() {
  const params = useSearchParams();
  const q = params.get("q") ?? "";
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [data, setData] = useState<Result | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const query = new URLSearchParams();
    if (q) query.set("q", q);
    if (from) query.set("from", from);
    if (to) query.set("to", to);
    api<Result>(`/search?${query}`)
      .then(setData)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [q, from, to]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!data) return <Pending />;
  const logs = data.logs ?? [];
  const empty = data.exercises.length + data.athletes.length + data.plans.length + logs.length === 0;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.search} hint={q ? `Wyniki dla „${q}”` : "Wpisz frazę w pasku u góry"} />
      <div className="grid gap-3 sm:grid-cols-2 sm:max-w-xl">
        <Field label="Od">
          <input className={fieldClass} type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
        </Field>
        <Field label="Do">
          <input className={fieldClass} type="date" value={to} onChange={(e) => setTo(e.target.value)} />
        </Field>
      </div>
      {empty ? <Empty title={t.noResults} text="Spróbuj innej nazwy ćwiczenia, planu albo zawodnika, albo usuń zakres dat." href="/dictionary" action="Przejrzyj słownik ćwiczeń" /> : null}
      {data.athletes.map((row) => (
        <Link key={row.id} href={`/athletes/${row.id}`}>
          <Card>Zawodnik · {row.name}</Card>
        </Link>
      ))}
      {data.plans.map((row) => (
        <Link key={row.id} href={`/plans/${row.id}`}>
          <Card>Plan · {row.name}</Card>
        </Link>
      ))}
      {logs.map((row) => (
        <Link key={row.id} href={`/history/${row.id}`}>
          <Card>Wpis dziennika · {row.date} · {row.name}</Card>
        </Link>
      ))}
      {data.exercises.map((row) => (
        <Card key={row.id}>Ćwiczenie · {row.name}</Card>
      ))}
    </div>
  );
}

export default function Page() {
  return (
    <Suspense fallback={<Pending />}>
      <SearchBody />
    </Suspense>
  );
}
