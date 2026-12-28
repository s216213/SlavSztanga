"use client";

import { useCallback, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { BodyMassForm } from "@/components/body-mass-form";
import { Badge, Banner, Button, Card, Empty, Pending } from "@/components/ui";
import { api, readView } from "@/lib/api";
import { formatKg, todayIso } from "@/lib/format";
import { useFlags } from "@/lib/flags-context";
import { categoryDelta, checkpointFor, normalizeWeighIns, type WeighIn } from "@/lib/performance";
import type { EventEntry, SportEvent } from "@/lib/types";

async function fetchWeighIns(athleteId: string, events: SportEvent[]): Promise<WeighIn[]> {
  // Błędy propagujemy: pusty wynik po błędzie udawałby „brak masy".
  const perEvent = await Promise.all(events.map((event) =>
    api<unknown>(`/events/${event.id}/weigh-ins`).then(normalizeWeighIns)));
  const rows = perEvent.flat().filter((row) => row.athleteId === athleteId);
  if (rows.length) return rows;
  return normalizeWeighIns(await api<unknown>(`/athletes/${athleteId}/weigh-ins`));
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
    api<{ events: SportEvent[] }>("/events").then((d) => d.events)
      .then(async (all) => {
        const today = todayIso();
        const upcoming = all.filter((e) => e.kind === "competition" && e.starts_at.slice(0, 10) >= today)
          .sort((a, b) => a.starts_at.localeCompare(b.starts_at)).slice(0, 5);
        setEvents(upcoming);
        setRows(await fetchWeighIns(athleteId, upcoming));
        setError(null);
      }).catch((err: unknown) => { setRows([]); setError(err instanceof Error ? err.message : "Nie udało się wczytać ważenia."); });
  }, [athleteId]);
  useEffect(load, [load]);

  async function save(kg: number) {
    if (!target) return;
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
      {error ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">Nie udało się wczytać ważenia: {error}</Banner>
          </div>
          <Button tone="line" onClick={load}>Spróbuj ponownie</Button>
        </div>
      ) : null}
      <p className="text-sm text-mute">
        Checkpointy 14 / 7 / 1 dzień przed zawodami{flags.weigh_in_reminders ? " — przypomnienia włączone" : " — przypomnienia wyłączone flagą"}.
        {category ? ` Kategoria: ${category} kg.` : ""}
      </p>
      {!error && events.length === 0 && rows.length === 0 ? (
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
        {error ? <Banner kind="error">{error}</Banner> : null}
        <BodyMassForm
          initialKg={mass}
          busy={busy}
          hint="Ten sam wpis co masa ciała — zapisze się też w historii masy i Sinclair."
          onSave={(kg) => save(kg)}
          onCancel={() => setTarget(null)}
        />
      </Modal>
    </div>
  );
}

/** Trener w szczegółach zawodów: status ważenia każdego zgłoszonego vs kategoria. */
export function EventWeighIns({ eventId, entries }: { eventId: string; entries: EventEntry[] }) {
  const [rows, setRows] = useState<WeighIn[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  useEffect(() => {
    let live = true;
    api<unknown>(`/events/${eventId}/weigh-ins`)
      .then((data) => { if (live) { setRows(normalizeWeighIns(data)); setError(null); } })
      .catch((err: unknown) => {
        if (!live) return;
        setRows([]);
        setError(err instanceof Error ? err.message : "Nie udało się wczytać ważenia.");
      });
    return () => { live = false; };
  }, [eventId, reloadKey]);
  if (entries.length === 0) return null;
  if (error) {
    return (
      <Card className="rounded-[24px]">
        <h2 className="text-lg font-semibold">Ważenie — checkpointy 14 / 7 / 1 dzień</h2>
        <div className="mt-3 flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">Nie udało się wczytać ważenia: {error}</Banner>
          </div>
          <Button tone="line" onClick={() => setReloadKey((value) => value + 1)}>Spróbuj ponownie</Button>
        </div>
      </Card>
    );
  }
  if (!rows) return null;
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
