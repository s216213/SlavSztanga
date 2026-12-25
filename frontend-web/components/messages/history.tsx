"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Card, Icon } from "@/components/ui";
import { api } from "@/lib/api";
import { athleteHref } from "@/lib/athletes";
import { relativeTimePl } from "@/lib/notifications";
import { useSession } from "@/lib/session";
import type { Note } from "@/lib/types";
import { NoteKindIcon, CardHeading } from "./kinds";
import type { SentRow } from "./kinds";

/** Historia wysyłek trenera (bez treści — tylko metadane z audytu). */
export function SentHistory() {
  const { mode } = useSession();
  const [rows, setRows] = useState<SentRow[] | null>(null);
  useEffect(() => {
    if (mode === "athlete") return;
    api<{ sent: SentRow[] }>("/messages/sent").then((data) => setRows(data.sent)).catch(() => setRows([]));
  }, [mode]);
  if (mode === "athlete") return null;
  const labels: Record<string, string> = {
    reminder: "Przypomnienie",
    announcement: "Ogłoszenie",
    plan_request: "Prośba o plan (własna)",
    presence: "Zgłoszenie obecności (własne)",
    question: "Pytanie (własne)",
  };
  return (
    <Card className="rounded-[24px] p-4 sm:p-6">
      <CardHeading
        icon="history"
        title="Historia wysyłek"
        hint="Ostatnie przypomnienia, ogłoszenia i własne zgłoszenia."
      />
      {rows == null ? (
        <p className="mt-4 flex items-center gap-2 text-sm text-mute">
          <span aria-hidden className="h-2 w-2 animate-pulse rounded-full bg-accent" />
          Ładowanie…
        </p>
      ) : rows.length === 0 ? (
        <div className="mt-4 rounded-2xl border border-dashed border-line px-4 py-6 text-center">
          <p className="font-semibold">Brak wysyłek</p>
          <p className="mt-1 text-sm text-mute">Wyślij przypomnienie albo ogłoszenie powyżej.</p>
        </div>
      ) : (
        <ul className="mt-4 divide-y divide-line/70 overflow-hidden rounded-2xl border border-line bg-ink/40">
          {rows.slice(0, 20).map((row) => {
            const kind = row.details.kind ?? "";
            return (
              <li key={row.id} className="flex items-center gap-3 px-3.5 py-3">
                <NoteKindIcon kind={kind} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-semibold">
                    {labels[kind] ?? kind ?? "Wiadomość"}
                  </span>
                  {row.details.recipients != null ? (
                    <span className="block text-xs text-mute">Odbiorców: {row.details.recipients}</span>
                  ) : null}
                </span>
                <span
                  className="shrink-0 text-xs whitespace-nowrap text-faint"
                  title={new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}
                >
                  {relativeTimePl(row.created_at)}
                </span>
              </li>
            );
          })}
        </ul>
      )}
    </Card>
  );
}

const actionPrimary =
  "inline-flex min-h-11 items-center gap-2 rounded-xl bg-accent px-4 text-[13px] font-bold text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)] transition-all duration-200 hover:bg-[var(--accent-hover)] hover:-translate-y-px active:translate-y-0";

const actionLine =
  "inline-flex min-h-11 items-center gap-2 rounded-xl border border-line bg-raised/50 px-4 text-[13px] font-bold text-paper transition-all duration-200 hover:border-accent/50 hover:text-accent-text";

/** Akcje przy zgłoszeniu zawodnika w skrzynce trenera. */
export function NoteActions({ note }: { note: Note }) {
  const athleteId = note.entity_type === "athlete" ? note.entity_id : null;
  if (note.kind === "plan_request") {
    return (
      <div className="mt-3.5 flex flex-wrap gap-2">
        <Link href="/plans" className={actionPrimary}>
          <Icon name="plans" />
          Przypisz plan
        </Link>
        {athleteId ? (
          <Link href={athleteHref(note.entity_slug, athleteId)} className={actionLine}>
            <Icon name="athletes" />
            Karta zawodnika
          </Link>
        ) : null}
      </div>
    );
  }
  if (["presence", "question"].includes(note.kind) && athleteId) {
    return (
      <div className="mt-3.5 flex flex-wrap gap-2">
        <Link href={athleteHref(note.entity_slug, athleteId)} className={actionLine}>
          <Icon name="athletes" />
          Karta zawodnika
        </Link>
        <Link href="/notifications" className={actionLine}>
          <Icon name="reply" />
          Odpowiedz przypomnieniem
        </Link>
      </div>
    );
  }
  return null;
}
