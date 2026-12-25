"use client";

import { useCallback, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Empty, Field, Pending, fieldClass } from "@/components/ui";
import { api, readView } from "@/lib/api";
import { formatKg, todayIso } from "@/lib/format";
import { useFlags } from "@/lib/flags-context";
import { categoryDelta, checkpointFor, normalizeWeighIns, type WeighIn } from "@/lib/performance";
import type { EventEntry, SportEvent } from "@/lib/types";

async function fetchWeighIns(athleteId: string, events: SportEvent[]): Promise<WeighIn[]> {
  const perEvent = await Promise.all(events.map((event) =>
    api<unknown>(`/events/${event.id}/weigh-ins`).then(normalizeWeighIns).catch(() => [] as WeighIn[])));
  const rows = perEvent.flat().filter((row) => row.athleteId === athleteId);
  if (rows.length) return rows;
  return normalizeWeighIns(await api<unknown>(`/athletes/${athleteId}/weigh-ins`).catch(() => []));
}

function statusBadge(row: WeighIn | undefined, category: string | null) {
  if (!row || row.weightKg == null) return <Badge tone="warn">brak masy</Badge>;
  const delta = categoryDelta(row.weightKg, category ?? row.category);
  if (delta != null && delta > 0) return <Badge tone="danger">+{formatKg(delta)} kg nad kategorię</Badge>;
  return <Badge tone="good">w kategorii</Badge>;
}

export function WeighInSection({ athleteId, own, category }: { athleteId: string; own: boolean; category?: string | null }) {
  const feedback = useFeedback();
  const { flags } = useFlags();
  const [rows, setRows] = useState<WeighIn[] | null>(null);
  const [events, setEvents] = useState<SportEvent[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [target, setTarget] = useState<SportEvent | null>(null);
  const [mass, setMass] = useState("");
  const [busy, setBusy] = useState(false);
  const readOnly = readView() != null;

  const load = useCallback(() => {
    api<{ events: SportEvent[] }>("/events").then((d) => d.events).catch(() => [] as SportEvent[])
      .then(async (all) => {
        const today = todayIso();
        const upcoming = all.filter((e) => e.kind === "competition" && e.starts_at.slice(0, 10) >= today)
          .sort((a, b) => a.starts_at.localeCompare(b.starts_at)).slice(0, 5);
        setEvents(upcoming);
        setRows(await fetchWeighIns(athleteId, upcoming));
      }).catch((err: unknown) => { setRows([]); setError(err instanceof Error ? err.message : "Nie udało się wczytać ważenia."); });
  }, [athleteId]);
  useEffect(load, [load]);

  async function save() {
    if (!target) return;
    const kg = Number(mass.trim().replace(",", "."));
    if (!Number.isFinite(kg) || kg < 20 || kg > 300) { setError("Podaj masę od 20 do 300 kg."); return; }
    const checkpoint = checkpointFor(target.starts_at.slice(0, 10), todayIso());
    setBusy(true); setError(null);
    try {
      await api(`/events/${target.id}/weigh-ins`, {
        method: "POST",
        body: JSON.stringify({ athlete_id: athleteId, bodyweight_kg: kg, checkpoint: checkpoint ? `${checkpoint}d` : "manual" }),
      });
      feedback.toast("Masa zapisana — trener widzi status ważenia");
      setTarget(null); setMass(""); load();
    } catch (err) { setError(err instanceof Error ? err.message : "Nie udało się zapisać masy."); }
    finally { setBusy(false); }
  }

  if (!rows) return <Pending />;
  return (
    <div className="flex flex-col gap-3">
      {error ? <Banner kind="error">{error}</Banner> : null}
      <p className="text-sm text-mute">
        Checkpointy 14 / 7 / 1 dzień przed zawodami{flags.weigh_in_reminders ? " — przypomnienia włączone" : " — przypomnienia wyłączone flagą"}.
        {category ? ` Kategoria: ${category} kg.` : ""}
      </p>
      {events.length === 0 && rows.length === 0 ? (
        <Empty title="Brak nadchodzących zawodów" text="Gdy trener opublikuje zawody, wpiszesz tu masę na checkpointach 14, 7 i 1 dzień przed startem." href="/events" action="Zobacz zawody" />
      ) : null}
      {events.map((event) => {
        const date = event.starts_at.slice(0, 10);
        const checkpoint = checkpointFor(date, todayIso());
        const mine = rows.filter((r) => r.eventId === event.id).sort((a, b) => (a.checkpointDays ?? 99) - (b.checkpointDays ?? 99));
        const latest = mine.at(-1);
        return (
          <Card key={event.id} className="rounded-[24px] py-4">
            <div className="flex flex-wrap items-center gap-2">
              <p className="font-bold">{event.name}</p>
              <Badge tone="info">{date}</Badge>
              {checkpoint ? <Badge tone="warn">checkpoint {checkpoint} d</Badge> : <Badge>przed checkpointami</Badge>}
              <span className="ml-auto">{statusBadge(latest, category ?? null)}</span>
            </div>
            <p className="mt-2 text-sm text-mute">
              {mine.length
                ? mine.map((r) => `${r.checkpointDays != null ? `${r.checkpointDays} d: ` : ""}${formatKg(r.weightKg)} kg`).join(" · ")
                : "Brak wpisanej masy."}
              {latest?.weightKg != null && categoryDelta(latest.weightKg, category ?? latest.category) != null
                ? ` · do limitu ${formatKg(-(categoryDelta(latest.weightKg, category ?? latest.category) ?? 0))} kg` : ""}
            </p>
            {own && !readOnly ? (
              <Button className="mt-3" onClick={() => { setTarget(event); setMass(latest?.weightKg?.toString().replace(".", ",") ?? ""); }}>
                Wpisz masę{checkpoint ? ` (${checkpoint} d przed)` : ""}
              </Button>
            ) : null}
          </Card>
        );
      })}
      {rows.filter((r) => !events.some((e) => e.id === r.eventId)).length ? (
        <Card className="rounded-[24px] py-4">
          <h3 className="font-bold">Historia ważenia</h3>
          <ul className="mt-2 grid gap-1 text-sm">
            {rows.filter((r) => !events.some((e) => e.id === r.eventId)).map((r) => (
              <li key={r.id} className="flex flex-wrap justify-between gap-2 rounded-xl border border-line px-3 py-2">
                <span>{r.eventName}{r.eventDate ? ` · ${r.eventDate}` : ""}{r.checkpointDays != null ? ` · ${r.checkpointDays} d` : ""}</span>
                <strong>{formatKg(r.weightKg)} kg</strong>
              </li>
            ))}
          </ul>
        </Card>
      ) : null}
      <Modal open={target != null} onClose={() => setTarget(null)} title="Wpisz masę" hint={target ? `${target.name} · ${target.starts_at.slice(0, 10)}${category ? ` · kategoria ${category} kg` : ""}` : undefined} icon="records">
        <div className="flex flex-col gap-4">
          {error ? <Banner kind="error">{error}</Banner> : null}
          <Field label="Masa ciała (kg)">
            <input className={fieldClass} inputMode="decimal" autoFocus value={mass} onChange={(e) => setMass(e.target.value)} placeholder="Np. 64,8" />
          </Field>
          {categoryDelta(Number(mass.replace(",", ".")) || null, category ?? null) != null ? (
            <p className="text-sm text-mute">
              {(categoryDelta(Number(mass.replace(",", ".")) || null, category ?? null) ?? 0) > 0
                ? `Nad kategorię o ${formatKg(categoryDelta(Number(mass.replace(",", ".")) || null, category ?? null))} kg.`
                : "W limicie kategorii."}
            </p>
          ) : null}
          <div className="flex gap-2">
            <Button disabled={busy} onClick={() => void save()}>{busy ? "Zapisywanie…" : "Zapisz masę"}</Button>
            <Button tone="ghost" onClick={() => setTarget(null)}>Anuluj</Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}

/** Trener w szczegółach zawodów: status ważenia każdego zgłoszonego vs kategoria. */
export function EventWeighIns({ eventId, entries }: { eventId: string; entries: EventEntry[] }) {
  const [rows, setRows] = useState<WeighIn[] | null>(null);
  useEffect(() => {
    let live = true;
    api<unknown>(`/events/${eventId}/weigh-ins`)
      .then((data) => { if (live) setRows(normalizeWeighIns(data)); })
      .catch(() => { if (live) setRows([]); });
    return () => { live = false; };
  }, [eventId]);
  if (!rows || entries.length === 0) return null;
  return (
    <Card className="rounded-[24px]">
      <h2 className="text-lg font-semibold">Ważenie — checkpointy 14 / 7 / 1 dzień</h2>
      <ul className="mt-3 grid gap-2">
        {entries.map((entry) => {
          const mine = rows.filter((r) => r.athleteId === entry.athlete_id)
            .sort((a, b) => (a.checkpointDays ?? 99) - (b.checkpointDays ?? 99));
          const latest = mine.at(-1);
          const category = entry.weight_category ?? entry.weight_category_profile;
          const fallback: WeighIn | undefined = latest ?? (entry.body_weight_kg != null
            ? { id: entry.athlete_id, eventId, eventName: "", eventDate: null, checkpointDays: null, weightKg: entry.body_weight_kg, category, status: "recorded", recordedAt: null, athleteId: entry.athlete_id, athleteName: entry.display_name }
            : undefined);
          return (
            <li key={entry.athlete_id} className="flex flex-wrap items-center gap-2 rounded-2xl border border-line px-4 py-3 text-sm">
              <span className="font-semibold">{entry.display_name}</span>
              {category ? <Badge tone="info">kat. {category}</Badge> : null}
              <span className="text-mute">
                {mine.length ? mine.map((r) => `${r.checkpointDays != null ? `${r.checkpointDays} d: ` : ""}${formatKg(r.weightKg)} kg`).join(" · ") : fallback ? `${formatKg(fallback.weightKg)} kg (ważenie startowe)` : "brak masy"}
              </span>
              <span className="ml-auto">{statusBadge(fallback, category)}</span>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
