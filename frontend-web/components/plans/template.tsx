"use client";

import { FormEvent, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Button, Card, Field, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { mondayOf as mondayOfWeek, weekLabel } from "@/lib/calendar";
import { plCount } from "@/lib/numbers";
import { t } from "@/lib/i18n/pl";
import { SessionBadge, SessionFieldsPicker, sessionFieldsBody, type SessionFieldsValue } from "@/components/sessions";
import type { Athlete, Group, PlanListItem, WeekTemplate } from "@/lib/types";
import { weekdays } from "./shared";

/** Szablon tygodnia: układ dni, edycja, duplikowanie, usuwanie i przypisywanie. */
export function TemplateCard({
  template,
  athletes,
  groups,
  dayPlans,
  onAssign,
  onChanged,
}: {
  template: WeekTemplate;
  athletes: Athlete[];
  groups: Group[];
  dayPlans: PlanListItem[];
  onAssign: (
    id: string,
    weekStart: string,
    athleteId: string,
    groupId: string,
    weeks: number,
  ) => Promise<{ assigned: number; skipped_weeks: number; weeks: number }>;
  onChanged: () => Promise<void>;
}) {
  const feedback = useFeedback();
  const [weekStart, setWeekStart] = useState(() => mondayOfWeek(todayIso()));
  const [weeks, setWeeks] = useState(4);
  const [preview, setPreview] = useState<
    { date: string; plan_name: string; location_label: string; starts_at_time: string | null }[] | null
  >(null);
  const [athleteId, setAthleteId] = useState("");
  const [groupId, setGroupId] = useState("");
  const [info, setInfo] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [editName, setEditName] = useState(template.name);
  const [editRows, setEditRows] = useState(() =>
    template.days.map((day) => ({
      weekday: String(day.weekday),
      plan_id: day.plan_id,
      fields: {
        location_type: day.location_type ?? "club",
        location_name: day.location_name ?? "",
        session_type: day.session_type ?? "club",
        starts_at_time: day.starts_at_time ?? "",
      } as SessionFieldsValue,
    })),
  );
  const [busy, setBusy] = useState<string | null>(null);

  async function saveEdit(event: FormEvent) {
    event.preventDefault();
    const days = editRows
      .filter((row) => row.plan_id)
      .map((row) => ({
        weekday: Number(row.weekday),
        plan_id: row.plan_id,
        ...sessionFieldsBody(row.fields),
      }));
    if (days.length === 0) {
      feedback.toast("Szablon musi mieć co najmniej jedną sesję z planem.");
      return;
    }
    setBusy("edit");
    try {
      await api(`/week-templates/${template.id}`, {
        method: "PATCH",
        body: JSON.stringify({ name: editName, days }),
      });
      feedback.toast(`Zapisano szablon „${editName}”.`);
      setEditing(false);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zapisać szablonu.");
    } finally {
      setBusy(null);
    }
  }

  async function duplicate() {
    setBusy("copy");
    try {
      await api(`/week-templates/${template.id}/copy`, {
        method: "POST",
        body: JSON.stringify({}),
      });
      feedback.toast(`Zduplikowano szablon „${template.name} (kopia)”.`);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zduplikować szablonu.");
    } finally {
      setBusy(null);
    }
  }

  async function remove() {
    const ok = await feedback.confirm(
      `Usunąć szablon „${template.name}”? Przypisania już utworzone z tego szablonu zostają bez zmian.`,
    );
    if (!ok) return;
    setBusy("delete");
    try {
      await api(`/week-templates/${template.id}`, { method: "DELETE" });
      feedback.toast(`Usunięto szablon „${template.name}”.`);
      await onChanged();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć szablonu.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h3 className="text-lg font-semibold">{template.name}</h3>
          <p className="text-sm text-mute">
            {plCount(template.days.length, "dzień treningowy", "dni treningowe", "dni treningowych")}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button tone="line" disabled={busy != null} onClick={() => setEditing((value) => !value)}>
            {editing ? "Ukryj edycję" : "Edytuj"}
          </Button>
          <Button tone="line" disabled={busy != null} onClick={() => void duplicate()}>
            {busy === "copy" ? "Duplikowanie…" : "Duplikuj"}
          </Button>
          <Button tone="danger" disabled={busy != null} onClick={() => void remove()}>
            {busy === "delete" ? "Usuwanie…" : "Usuń"}
          </Button>
        </div>
      </div>
      <div className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {weekdays.map(([weekday, label]) => {
          const daySessions = template.days.filter((row) => row.weekday === Number(weekday));
          return (
            <div
              key={weekday}
              className={`rounded-xl border px-3 py-2 ${daySessions.length ? "border-accent/40 bg-raised" : "border-line opacity-60"}`}
            >
              <p className="text-xs font-semibold tracking-wide text-faint uppercase">{label}</p>
              {daySessions.length === 0 ? (
                <p className="truncate text-sm font-medium">Odpoczynek</p>
              ) : (
                daySessions.map((day, index) => (
                  <div key={index} className="mt-1">
                    <p className="truncate text-sm font-medium">{day.plan_name}</p>
                    <SessionBadge meta={day} />
                  </div>
                ))
              )}
            </div>
          );
        })}
      </div>
      {editing ? (
        <form onSubmit={saveEdit} className="mt-4 grid gap-3 rounded-2xl border border-line bg-raised p-4">
          <Field label="Nazwa szablonu">
            <input
              className={fieldClass}
              value={editName}
              onChange={(e) => setEditName(e.target.value)}
              required
              minLength={2}
              maxLength={80}
            />
          </Field>
          {editRows.map((row, index) => (
            <div key={index} className="grid gap-3 rounded-2xl border border-line bg-card p-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <Field label="Dzień tygodnia">
                  <select
                    className={fieldClass}
                    value={row.weekday}
                    onChange={(e) =>
                      setEditRows((current) =>
                        current.map((item, i) => (i === index ? { ...item, weekday: e.target.value } : item)),
                      )
                    }
                  >
                    {weekdays.map(([weekday, label]) => (
                      <option key={weekday} value={weekday}>
                        {label}
                      </option>
                    ))}
                  </select>
                </Field>
                <Field label="Plan sesji">
                  <select
                    className={fieldClass}
                    value={row.plan_id}
                    onChange={(e) =>
                      setEditRows((current) =>
                        current.map((item, i) => (i === index ? { ...item, plan_id: e.target.value } : item)),
                      )
                    }
                  >
                    <option value="">— bez sesji —</option>
                    {dayPlans.map((plan) => (
                      <option key={plan.id} value={plan.id}>
                        {plan.name}
                      </option>
                    ))}
                  </select>
                </Field>
              </div>
              <SessionFieldsPicker
                value={row.fields}
                onChange={(fields) =>
                  setEditRows((current) =>
                    current.map((item, i) => (i === index ? { ...item, fields } : item)),
                  )
                }
              />
              <div>
                <Button
                  tone="ghost"
                  onClick={() => setEditRows((current) => current.filter((_, i) => i !== index))}
                >
                  Usuń sesję
                </Button>
              </div>
            </div>
          ))}
          <div>
            <Button
              tone="line"
              onClick={() =>
                setEditRows((current) => [
                  ...current,
                  {
                    weekday: "1",
                    plan_id: "",
                    fields: {
                      location_type: "public_gym",
                      location_name: "",
                      session_type: "additional",
                      starts_at_time: "19:30",
                    },
                  },
                ])
              }
            >
              Dodaj sesję
            </Button>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy != null}>
              {busy === "edit" ? "Zapisywanie…" : "Zapisz szablon"}
            </Button>
            <Button tone="ghost" onClick={() => setEditing(false)}>
              Anuluj
            </Button>
          </div>
        </form>
      ) : null}
      <div className="mt-4 grid items-end gap-3 sm:grid-cols-4">
        <Field label={`Poniedziałek tygodnia (${weekLabel(weekStart)})`}>
          <input
            className={fieldClass}
            type="date"
            value={weekStart}
            onChange={(e) => setWeekStart(mondayOfWeek(e.target.value))}
          />
        </Field>
        <Field label={t.athlete}>
          <select className={fieldClass} value={athleteId} onChange={(e) => setAthleteId(e.target.value)}>
            <option value="">—</option>
            {athletes.map((athlete) => (
              <option key={athlete.user_id} value={athlete.user_id}>
                {athlete.display_name}
              </option>
            ))}
          </select>
        </Field>
        <Field label={t.group}>
          <select className={fieldClass} value={groupId} onChange={(e) => setGroupId(e.target.value)}>
            <option value="">—</option>
            {groups.map((group) => (
              <option key={group.id} value={group.id}>
                {group.name}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Liczba tygodni (1–16)">
          <input
            className={fieldClass}
            type="number"
            min={1}
            max={16}
            value={weeks}
            onChange={(e) => setWeeks(Math.min(16, Math.max(1, Number(e.target.value) || 1)))}
          />
        </Field>
        <Button
          tone="line"
          onClick={() => {
            setInfo(null);
            void api<{
              sessions: {
                date: string;
                plan_name: string;
                location_label: string;
                starts_at_time: string | null;
              }[];
            }>(`/week-templates/${template.id}/preview`, {
              method: "POST",
              body: JSON.stringify({ week_start: weekStart, weeks }),
            })
              .then((data) => setPreview(data.sessions))
              .catch((err: unknown) => setInfo(err instanceof Error ? err.message : t.error));
          }}
        >
          Podgląd dat
        </Button>
        <Button
          onClick={() => {
            setInfo(null);
            void onAssign(template.id, weekStart, athleteId, groupId, weeks)
              .then((result) => {
                const skipped = result.skipped_weeks
                  ? ` Pominięto ${result.skipped_weeks} tygodni już przypisanych (anty-duplikat).`
                  : "";
                setInfo(
                  `Przypisano ${result.assigned} sesji na ${result.weeks} tygodni. Zawodnik dostał jedno powiadomienie zbiorcze.${skipped}`,
                );
                feedback.toast(`Przypisano szablon „${template.name}”: ${result.assigned} sesji.`);
              })
              .catch((err: unknown) => setInfo(err instanceof Error ? err.message : t.error));
          }}
        >
          {t.assign} na {weeks} tyg.
        </Button>
      </div>
      {preview ? (
        <div className="mt-3 max-h-64 overflow-y-auto rounded-2xl border border-line bg-raised p-3">
          <p className="mb-2 text-sm font-semibold">
            Podgląd: {preview.length} sesji od {weekStart} ({weeks} tygodni)
          </p>
          <ul className="grid gap-1 text-sm text-mute sm:grid-cols-2">
            {preview.map((row, index) => (
              <li key={index}>
                {row.date} · {row.plan_name} · {row.location_label}
                {row.starts_at_time ? ` · ${row.starts_at_time}` : ""}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      {info ? <p className="mt-2 text-good">{info}</p> : null}
    </Card>
  );
}
