"use client";

import { useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Button, Card, Field, fieldClass } from "@/components/ui";
import { SessionFieldsPicker, defaultSessionFields, type SessionFieldsValue } from "@/components/sessions";
import { api } from "@/lib/api";
import { LOCATION_LABELS, SESSION_TYPE_LABELS, SESSION_TYPES } from "@/lib/sessions";
import { BLOCK_COLORS, type BlockKind } from "@/lib/programs";
import type { Program, ProgramRealization, WeekTemplate } from "@/lib/types";

export function ProgramCard({
  program,
  templates,
  onChanged,
}: {
  program: Program;
  templates: WeekTemplate[];
  onChanged: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [busy, setBusy] = useState<string | null>(null);
  const [realization, setRealization] = useState<ProgramRealization | null>(null);
  const [shiftFrom, setShiftFrom] = useState(1);
  const [shiftWeeks, setShiftWeeks] = useState(1);
  const [locationSessionType, setLocationSessionType] = useState("additional");
  const [locationFields, setLocationFields] = useState<SessionFieldsValue>({
    ...defaultSessionFields,
    location_type: "public_gym",
    session_type: "additional",
  });
  const maxVolume = Math.max(1, ...program.week_rows.map((week) => week.planned_volume_reps));
  const [bulkOpen, setBulkOpen] = useState<"shift" | "location" | null>(null);

  async function act(key: string, run: () => Promise<string>) {
    setBusy(key);
    try {
      feedback.toast(await run());
      setBulkOpen(null);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Operacja nie powiodła się.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card className="rounded-[24px] p-4 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-xl font-extrabold tracking-[-0.01em] break-words">{program.name}</h3>
          <p className="text-sm text-mute">
            {program.athlete_name ?? (program.group_id ? "Grupa" : "Bez przypisania")}{program.target_event_name ? ` · cel: ${program.target_event_name}` : ""} · {program.weeks} tygodni · {program.start_date} –{" "}
            {program.end_date} · widoczność:{" "}
            {program.visibility === "block" ? "cały blok" : "+14 dni"}
          </p>
        </div>
        <Badge tone={program.status === "published" ? "good" : "warn"}>
          {program.status === "published" ? "Opublikowany" : "Szkic"}
        </Badge>
      </div>

      {/* Oś bloków */}
      <div className="mt-4 flex flex-col overflow-hidden rounded-2xl border border-line sm:flex-row">
        {program.blocks.map((block) => (
          <div
            key={block.id}
            className="min-w-0 border-line p-3 not-last:border-b sm:not-last:border-r sm:not-last:border-b-0"
            style={{
              flexGrow: block.end_week - block.start_week + 1,
              backgroundColor: `${BLOCK_COLORS[block.kind as BlockKind] ?? "#64748b"}22`,
              borderTop: `6px solid ${BLOCK_COLORS[block.kind as BlockKind] ?? "#64748b"}`,
            }}
          >
            <p className="text-sm font-extrabold break-words sm:truncate">{block.name}</p>
            <p className="text-xs text-mute">
              tyg. {block.start_week}–{block.end_week} ·{" "}
              {block.status === "published"
                ? "opublikowany"
                : block.status === "cancelled"
                  ? "anulowany"
                  : "szkic"}
            </p>
            {block.goal ? <p className="text-xs break-words text-mute sm:truncate">{block.goal}</p> : null}
          </div>
        ))}
      </div>

      {/* Oś tygodni z podglądem obciążenia — zwijana, na telefonie pionowa. */}
      <details className="group mt-3">
        <summary className="flex min-h-11 cursor-pointer list-none items-center gap-2 rounded-2xl border border-line bg-ink/40 px-4 text-sm font-bold [&::-webkit-details-marker]:hidden">
          Oś tygodni i obciążenie ({program.week_rows.length})
          <span aria-hidden className="ml-auto text-mute transition-transform group-open:rotate-180">▾</span>
        </summary>
        <div className="mt-2 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {program.week_rows.map((week) => {
          const block = program.blocks.find((row) => row.id === week.block_id);
          const color = block ? BLOCK_COLORS[block.kind as BlockKind] : "#64748b";
          return (
            <div
              key={week.week_no}
              className="rounded-xl border border-line bg-raised p-2.5"
              style={{ borderLeft: `5px solid ${color}` }}
            >
              <p className="text-sm font-bold">
                Tydzień {week.week_no}
                {week.is_test ? <span className="ml-1 text-accent-text">· sprawdzian</span> : null}
              </p>
              <p className="text-xs text-mute">
                {week.week_start} · {week.planned_sessions} sesji
                {week.goal ? ` · ${week.goal}` : ""}
              </p>
              <div className="mt-1.5 h-2 overflow-hidden rounded-full bg-line/60">
                <div
                  className="h-full rounded-full"
                  style={{
                    width: `${Math.round((week.planned_volume_reps / maxVolume) * 100)}%`,
                    backgroundColor: color,
                  }}
                />
              </div>
              <p className="mt-1 text-[11px] text-faint">
                obciążenie: {week.planned_volume_reps} powt. w planach
              </p>
            </div>
          );
        })}
        </div>
      </details>

      <div className="mt-4 flex flex-wrap gap-2">
        <Button
          tone="line"
          disabled={busy != null}
          onClick={() =>
            void act("generate", async () => {
              const result = await api<{ created: number; skipped_weeks: number }>(
                `/programs/${program.id}/generate`,
                {
                  method: "POST",
                  body: JSON.stringify({
                    template_id: program.template_id ?? templates[0]?.id ?? null,
                    publish: false,
                  }),
                },
              );
              return `Wygenerowano ${result.created} sesji (pominięte tygodnie: ${result.skipped_weeks}).`;
            })
          }
        >
          Generuj sesje z szablonu
        </Button>
        <Button
          disabled={busy != null}
          onClick={() =>
            void act("publish", async () => {
              await api(`/programs/${program.id}/publish`, {
                method: "POST",
                body: JSON.stringify({}),
              });
              return "Program opublikowany — zawodnicy dostali powiadomienie.";
            })
          }
        >
          Publikuj cały program
        </Button>
        <Button
          tone="line"
          disabled={busy != null}
          onClick={() =>
            void act("realization", async () => {
              const data = await api<ProgramRealization>(
                `/programs/${program.id}/realization`,
              );
              setRealization(data);
              return `Realizacja: ${data.done}/${data.planned} sesji (${data.completion_percent}%).`;
            })
          }
        >
          Realizacja
        </Button>
        {program.status === "draft" ? (
          <Button
            tone="danger"
            disabled={busy != null}
            onClick={() =>
              void feedback
                .confirm(
                  `Usunąć szkic programu „${program.name}” na stałe? Wygenerowane sesje szkicu też znikną.`,
                )
                .then((ok) => {
                  if (!ok) return;
                  void act("delete-draft", async () => {
                    await api(`/programs/${program.id}`, { method: "DELETE" });
                    return `Szkic programu „${program.name}” usunięty.`;
                  });
                })
            }
          >
            Usuń szkic
          </Button>
        ) : null}
        <Button
          tone="ghost"
          disabled={busy != null}
          onClick={() =>
            void act("visibility", async () => {
              const next = program.visibility === "block" ? "14_days" : "block";
              await api(`/programs/${program.id}`, {
                method: "PATCH",
                body: JSON.stringify({ visibility: next }),
              });
              return next === "block"
                ? "Widoczność: cały opublikowany blok."
                : "Widoczność: sesje do 14 dni w przód.";
            })
          }
        >
          Zmień widoczność
        </Button>
      </div>

      {/* Publikacja etapami + anulowanie bloku */}
      <div className="mt-3 grid gap-2 sm:grid-cols-2">
        {program.blocks.map((block) => (
          <div
            key={block.id}
            className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line p-3"
          >
            <p className="text-sm font-semibold">
              {block.name} (tyg. {block.start_week}–{block.end_week})
            </p>
            <div className="flex gap-2">
              {block.status === "draft" ? (
                <Button
                  tone="line"
                  disabled={busy != null}
                  onClick={() =>
                    void act(`publish-${block.id}`, async () => {
                      await api(`/programs/${program.id}/publish`, {
                        method: "POST",
                        body: JSON.stringify({ block_id: block.id }),
                      });
                      return `Opublikowano blok „${block.name}”.`;
                    })
                  }
                >
                  Publikuj blok
                </Button>
              ) : null}
              {block.status !== "cancelled" ? (
                <Button
                  tone="danger"
                  disabled={busy != null}
                  onClick={() =>
                    void feedback
                      .confirm(
                        `Anulować przyszłe sesje bloku „${block.name}”? Historia zostaje, przyszłe przypisania trafią do archiwum.`,
                      )
                      .then((ok) => {
                        if (!ok) return;
                        void act(`cancel-${block.id}`, async () => {
                          const result = await api<{ archived: number }>(
                            `/programs/${program.id}/cancel-block`,
                            {
                              method: "POST",
                              body: JSON.stringify({ block_id: block.id }),
                            },
                          );
                          return `Anulowano blok — zarchiwizowano ${result.archived} przyszłych sesji.`;
                        });
                      })
                  }
                >
                  Anuluj blok
                </Button>
              ) : null}
            </div>
          </div>
        ))}
      </div>

      {/* Operacje zbiorcze — formularze w modalach. */}
      <div className="mt-3 flex flex-wrap gap-2">
        <Button tone="line" disabled={busy != null} onClick={() => setBulkOpen("shift")}>
          Przesuń tydzień programu
        </Button>
        <Button tone="line" disabled={busy != null} onClick={() => setBulkOpen("location")}>
          Zmień miejsce typu sesji
        </Button>
      </div>
      <Modal
        open={bulkOpen === "shift"}
        onClose={() => { if (!busy) setBulkOpen(null); }}
        icon="refresh"
        title="Przesuń tydzień programu"
        hint={`Program „${program.name}” — sesje od wskazanego tygodnia przesuną się o podaną liczbę tygodni.`}
      >
          <div className="mt-2 grid grid-cols-2 items-end gap-2">
            <Field label="Od tygodnia">
              <input
                className={fieldClass}
                type="number"
                min={1}
                max={program.weeks}
                value={shiftFrom}
                onChange={(e) => setShiftFrom(Number(e.target.value) || 1)}
              />
            </Field>
            <Field label="O tygodni">
              <input
                className={fieldClass}
                type="number"
                min={-4}
                max={4}
                value={shiftWeeks}
                onChange={(e) => setShiftWeeks(Number(e.target.value) || 0)}
              />
            </Field>
            <Button
              tone="line"
              disabled={busy != null || shiftWeeks === 0}
              onClick={() =>
                void act("shift", async () => {
                  const result = await api<{ moved: number }>(
                    `/programs/${program.id}/shift-week`,
                    {
                      method: "POST",
                      body: JSON.stringify({ from_week: shiftFrom, shift_weeks: shiftWeeks }),
                    },
                  );
                  return `Przesunięto ${result.moved} sesji o ${shiftWeeks} tygodni.`;
                })
              }
            >
              Przesuń
            </Button>
          </div>

      </Modal>
      <Modal
        open={bulkOpen === "location"}
        onClose={() => { if (!busy) setBulkOpen(null); }}
        icon="plans"
        title="Zmień miejsce typu sesji"
        hint={`Program „${program.name}” — nowe miejsce i godzina dla wszystkich sesji wybranego typu.`}
      >
          <div className="mt-2 grid gap-2">
            <Field label="Typ sesji">
              <select
                className={fieldClass}
                value={locationSessionType}
                onChange={(e) => setLocationSessionType(e.target.value)}
              >
                {SESSION_TYPES.map((type) => (
                  <option key={type} value={type}>
                    {SESSION_TYPE_LABELS[type]}
                  </option>
                ))}
              </select>
            </Field>
            <SessionFieldsPicker value={locationFields} onChange={setLocationFields} compact />
            <Button
              tone="line"
              disabled={busy != null}
              onClick={() =>
                void act("location", async () => {
                  const result = await api<{ updated: number }>(
                    `/programs/${program.id}/change-location`,
                    {
                      method: "POST",
                      body: JSON.stringify({
                        session_type: locationSessionType,
                        location_type: locationFields.location_type,
                        location_name: locationFields.location_name,
                        starts_at_time: locationFields.starts_at_time || null,
                      }),
                    },
                  );
                  return `Zmieniono miejsce ${result.updated} sesji na ${LOCATION_LABELS[locationFields.location_type as keyof typeof LOCATION_LABELS]}.`;
                })
              }
            >
              Zmień miejsce sesji
            </Button>
          </div>

      </Modal>

      {realization ? (
        <div className="mt-4 rounded-2xl border border-line bg-raised p-4">
          <p className="font-semibold">
            Realizacja: {realization.done}/{realization.planned} wykonane (
            {realization.completion_percent}%) · pominięte {realization.missed} · dodatkowe
            własne {realization.extra_sessions}
          </p>
          <div className="mt-2 grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
            {realization.week_rows.map((week) => (
              <p key={week.week_no} className="text-sm text-mute">
                Tydzień {week.week_no}: wykonane {week.done}, pominięte {week.missed},
                nadchodzące {week.upcoming}
              </p>
            ))}
          </div>
        </div>
      ) : null}
    </Card>
  );
}
