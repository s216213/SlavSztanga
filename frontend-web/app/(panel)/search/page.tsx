"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { Banner, Card, Empty, PageTitle, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";

type Hit = { id: string; name: string };
type Result = { exercises: Hit[]; athletes: Hit[]; plans: Hit[] };

function SearchBody() {
  const params = useSearchParams();
  const q = params.get("q") ?? "";
  const [data, setData] = useState<Result | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api<Result>(`/search?q=${encodeURIComponent(q)}`)
      .then(setData)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [q]);

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!data) return <Pending />;
  const empty = data.exercises.length + data.athletes.length + data.plans.length === 0;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.search} hint={q ? `Wyniki dla „${q}”` : "Wpisz frazę w pasku u góry"} />
      {empty ? <Empty title={t.noResults} text="Spróbuj innej nazwy ćwiczenia, planu albo zawodnika." /> : null}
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
