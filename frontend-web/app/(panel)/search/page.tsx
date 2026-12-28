"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { PremiumDatePicker } from "@/components/date-picker";
import { CollapsibleBlock } from "@/components/collapsible";
import { Banner, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { t } from "@/lib/i18n/pl";
import { pathAllowed } from "@/lib/routes";
import { useSession } from "@/lib/session";

type Hit = { id: string; slug?: string | null; name: string; date?: string; kind?: string; hidden?: boolean };
type Result = { exercises: Hit[]; athletes: Hit[]; plans: Hit[]; logs?: Hit[]; events?: Hit[] };

function SearchBody() {
  const session = useSession();
  const params = useSearchParams();
  const router = useRouter();
  const q = params.get("q") ?? "";
  const [draft, setDraft] = useState(q);
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [data, setData] = useState<Result | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const query = new URLSearchParams();
    if (q) query.set("q", q);
    if (from) query.set("from", from);
    if (to) query.set("to", to);
    let live = true;
    api<Result>(`/search?${query}`)
      .then((next) => { if (live) setData(next); })
      .catch((err: unknown) => { if (live) setError(err instanceof Error ? err.message : t.error); });
    return () => { live = false; };
  }, [q, from, to]);

  if (error) return <Banner kind="error">{error}</Banner>;
  const logs = data?.logs ?? [];
  const events = data?.events ?? [];
  // Link tylko, gdy tryb może otworzyć cel; inaczej zwykła karta bez
  // martwego odnośnika. Ukryte konta widzi tylko superadmin.
  const isSuperadmin = session.user?.role === "superadmin";
  const link = (href: string) => (pathAllowed(session.mode, href) ? href : null);
  const groups: { title: string; rows: { href: string | null; label: string }[] }[] = data ? [
    { title: "Zawodnicy", rows: data.athletes.filter((r) => isSuperadmin || !r.hidden).map((r) => ({ href: link(athleteHref(r.slug, r.id)), label: r.name })) },
    { title: "Plany", rows: data.plans.map((r) => ({ href: link(`/plans/${r.id}`), label: r.name })) },
    { title: "Wydarzenia", rows: events.map((r) => ({ href: link(`/events/${r.id}`), label: `${r.name}${r.date ? ` · ${r.date}` : ""}` })) },
    { title: "Dziennik", rows: logs.map((r) => ({ href: link(`/history/${r.id}`), label: `${r.date ?? ""} · ${r.name}` })) },
    { title: "Ćwiczenia", rows: data.exercises.map((r) => ({ href: link("/dictionary"), label: r.name })) },
  ].filter((group) => group.rows.length) : [];
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.search} hint={q ? `Wyniki dla „${q}”` : "Zawodnik, plan, wydarzenie, ćwiczenie…"} />
      <form className="flex max-w-xl gap-2" onSubmit={(e) => { e.preventDefault(); const value = String(new FormData(e.currentTarget).get("q") ?? draft); router.push(`/search?q=${encodeURIComponent(value.trim())}`); }}>
        <input key={q} name="q" aria-label={t.search} className={fieldClass} defaultValue={q} onChange={(e) => setDraft(e.target.value)} placeholder="Szukaj…" autoComplete="off" />
        <button type="submit" className="min-h-12 shrink-0 rounded-xl bg-accent px-4 text-sm font-bold text-on-accent">Szukaj</button>
      </form>
      <details className="max-w-xl">
        <summary className="min-h-12 cursor-pointer py-2 text-sm font-semibold text-mute">Zakres dat (dziennik)</summary>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Od"><PremiumDatePicker value={from} onChange={setFrom} /></Field>
          <Field label="Do"><PremiumDatePicker value={to} onChange={setTo} /></Field>
        </div>
      </details>
      {!data ? <Pending /> : groups.length === 0 ? (
        <Empty title={t.noResults} text="Spróbuj innej nazwy albo usuń zakres dat." action="Wyczyść wyszukiwanie" onAction={() => router.push("/search")} />
      ) : groups.map((group) => (
        <CollapsibleBlock key={group.title} id={`search-${group.title}`} title={group.title} count={group.rows.length}>
          <div className="grid gap-2">
            {group.rows.map((row, i) => (
              row.href ? (
                <Link key={`${row.href}-${i}`} href={row.href}><Card className="py-3 font-semibold">{row.label}</Card></Link>
              ) : (
                <Card key={`${row.label}-${i}`} className="py-3 font-semibold">{row.label}</Card>
              )
            ))}
          </div>
        </CollapsibleBlock>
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
