"use client";

/**
 * Harmonogram treningów klubu/grupy (premium 2.0) — podstawa automatycznych
 * nieobecności: po zakończeniu treningu z harmonogramu zawodnicy bez
 * oznaczenia dostają nieobecność „auto”, którą trener może potem edytować
 * na liście obecności. API: GET/POST /training-schedule,
 * PATCH/DELETE /training-schedule/{id}.
 */

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Empty, Field, Icon, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Club, Group, TrainingScheduleEntry } from "@/lib/types";

const WEEKDAYS = [
  [1, "Poniedziałek"],
  [2, "Wtorek"],
  [3, "Środa"],
  [4, "Czwartek"],
  [5, "Piątek"],
  [6, "Sobota"],
  [7, "Niedziela"],
] as const;

type ScheduleForm = {
  club_id: string;
  group_id: string;
  weekday: number;
  start_time: string;
  end_time: string;
  active: boolean;
};

function normalizeSchedule(data: unknown): TrainingScheduleEntry[] {
  if (Array.isArray(data)) return data as TrainingScheduleEntry[];
  if (data && typeof data === "object") {
    const record = data as Record<string, unknown>;
    for (const key of ["schedule", "entries", "items", "training_schedule"]) {
      if (Array.isArray(record[key])) return record[key] as TrainingScheduleEntry[];
    }
  }
  return [];
}

function timeLabel(value: string): string {
  return value.slice(0, 5);
}

export function TrainingScheduleCard() {
  const feedback = useFeedback();
  const session = useSession();
  const [entries, setEntries] = useState<TrainingScheduleEntry[] | null>(null);
  const [clubs, setClubs] = useState<Club[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [editing, setEditing] = useState<TrainingScheduleEntry | null>(null);
  const [busy, setBusy] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState<ScheduleForm>({
    club_id: "",
    group_id: "",
    weekday: 1,
    start_time: "15:00",
    end_time: "18:00",
    active: true,
  });

  function reload() {
    return api<unknown>("/training-schedule").then((data) =>
      setEntries(normalizeSchedule(data)),
    );
  }

  useEffect(() => {
    let live = true;
    Promise.all([
      api<unknown>("/training-schedule"),
      api<{ clubs: Club[] }>("/clubs").catch(() => ({ clubs: [] as Club[] })),
      api<Group[]>("/groups").catch(() => [] as Group[]),
    ])
      .then(([schedule, clubData, groupData]) => {
        if (!live) return;
        setEntries(normalizeSchedule(schedule));
        setClubs(clubData.clubs);
        setGroups(groupData);
        const preferred =
          session.activeClubId && clubData.clubs.some((club) => club.id === session.activeClubId)
            ? session.activeClubId
            : (clubData.clubs[0]?.id ?? "");
        setForm((current) => ({ ...current, club_id: current.club_id || preferred }));
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : "Nie udało się wczytać harmonogramu.");
      });
    return () => {
      live = false;
    };
    // session.activeClubId tylko jako wartość startowa formularza.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const visibleGroups = groups.filter(
    (group) => !form.club_id || !group.club_id || group.club_id === form.club_id,
  );
  const groupName = (id: string | null) =>
    id ? (groups.find((group) => group.id === id)?.name ?? "Grupa") : "Cały klub";
  const clubName = (id: string) => clubs.find((club) => club.id === id)?.name;

  function resetForm() {
    setModalOpen(false);
    setEditing(null);
    setFormError(null);
    setForm((current) => ({ ...current, group_id: "", weekday: 1, active: true }));
  }

  function startEdit(entry: TrainingScheduleEntry) {
    setEditing(entry);
    setFormError(null);
    setForm({
      club_id: entry.club_id,
      group_id: entry.group_id ?? "",
      weekday: entry.weekday,
      start_time: timeLabel(entry.start_time),
      end_time: timeLabel(entry.end_time),
      active: entry.active,
    });
    setModalOpen(true);
  }

  function startAdd() {
    resetForm();
    setModalOpen(true);
  }

  function validate(): string | null {
    if (!form.club_id) return "Wybierz klub harmonogramu.";
    if (form.weekday < 1 || form.weekday > 7) return "Wybierz dzień tygodnia.";
    if (!form.start_time || !form.end_time) return "Podaj godzinę rozpoczęcia i zakończenia.";
    if (form.end_time <= form.start_time)
      return "Godzina zakończenia musi być późniejsza niż rozpoczęcia.";
    return null;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const validation = validate();
    setFormError(validation);
    if (validation) return;
    setBusy(true);
    setError(null);
    const payload = {
      club_id: form.club_id,
      group_id: form.group_id || null,
      weekday: form.weekday,
      start_time: form.start_time,
      end_time: form.end_time,
      active: form.active,
    };
    try {
      if (editing) {
        await api(`/training-schedule/${editing.id}`, {
          method: "PATCH",
          body: JSON.stringify(payload),
        });
        feedback.toast("Zapisano zmiany w harmonogramie treningów.");
      } else {
        await api("/training-schedule", { method: "POST", body: JSON.stringify(payload) });
        feedback.toast("Dodano trening do harmonogramu.");
      }
      resetForm();
      await reload();
    } catch (err) {
      const message = err instanceof Error ? err.message : "Nie udało się zapisać harmonogramu.";
      setError(message);
      feedback.toast(message);
    } finally {
      setBusy(false);
    }
  }

  async function toggleActive(entry: TrainingScheduleEntry) {
    setBusy(true);
    try {
      await api(`/training-schedule/${entry.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          club_id: entry.club_id,
          group_id: entry.group_id,
          weekday: entry.weekday,
          start_time: timeLabel(entry.start_time),
          end_time: timeLabel(entry.end_time),
          active: !entry.active,
        }),
      });
      feedback.toast(
        entry.active
          ? "Wyłączono wpis harmonogramu — automatyczne nieobecności z niego nie powstaną."
          : "Włączono wpis harmonogramu.",
      );
      await reload();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się zmienić wpisu.");
    } finally {
      setBusy(false);
    }
  }

  async function remove(entry: TrainingScheduleEntry) {
    const day = WEEKDAYS.find(([key]) => key === entry.weekday)?.[1] ?? "";
    const ok = await feedback.confirm(
      `Usunąć z harmonogramu: ${day} ${timeLabel(entry.start_time)}–${timeLabel(entry.end_time)} (${groupName(entry.group_id)})? ` +
        "Automatyczne nieobecności z tego wpisu nie będą już powstawać.",
    );
    if (!ok) return;
    setBusy(true);
    try {
      await api(`/training-schedule/${entry.id}`, { method: "DELETE" });
      if (editing?.id === entry.id) resetForm();
      feedback.toast("Usunięto wpis z harmonogramu.");
      await reload();
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć wpisu.");
    } finally {
      setBusy(false);
    }
  }

  const sorted = [...(entries ?? [])].sort(
    (a, b) => a.weekday - b.weekday || a.start_time.localeCompare(b.start_time),
  );

  return (
    <section aria-label="Harmonogram treningów">
      <div className="mb-4 flex items-end gap-4 px-1">
        <div className="min-w-0">
          <p className="text-[11px] font-black tracking-[0.2em] text-accent-text uppercase">
            Automatyczne nieobecności
          </p>
          <h2 className="mt-1 text-xl font-extrabold tracking-[-0.02em] sm:text-2xl">
            Harmonogram treningów
          </h2>
          <p className="mt-1 max-w-2xl text-sm leading-relaxed text-mute">
            Stałe dni i godziny treningów klubu albo grupy. Po zakończeniu treningu
            zawodnicy bez oznaczenia dostają nieobecność z badge „auto” — możesz ją
            potem zmienić na obecność albo usprawiedliwienie na liście powyżej.
          </p>
        </div>
        <span aria-hidden className="mb-2 hidden h-px flex-1 bg-[linear-gradient(90deg,var(--line),transparent)] sm:block" />
        <Button onClick={startAdd}>
          <Icon name="plus" />
          Dodaj trening
        </Button>
      </div>

      {error ? (
        <div className="mb-4 flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}

      <div>
        <Card className="rounded-[24px] p-4 sm:p-5">
          {!entries ? (
            <Pending />
          ) : sorted.length === 0 ? (
            <Empty
              title="Brak wpisów w harmonogramie"
              text="Dodaj stałe treningi klubu lub grupy — automatyczne nieobecności zaczną działać od najbliższego treningu."
              action="Dodaj trening"
              onAction={startAdd}
            />
          ) : (
            <ul className="grid gap-2.5">
              {sorted.map((entry) => {
                const day = WEEKDAYS.find(([key]) => key === entry.weekday)?.[1] ?? `Dzień ${entry.weekday}`;
                const isEditing = editing?.id === entry.id;
                return (
                  <li
                    key={entry.id}
                    className={`flex flex-wrap items-center gap-3 rounded-2xl border px-4 py-3 transition ${
                      isEditing
                        ? "border-accent/60 bg-accent/5"
                        : entry.active
                          ? "border-line bg-ink/40"
                          : "border-dashed border-line opacity-70"
                    }`}
                  >
                    <span
                      aria-hidden
                      className={`grid h-11 w-11 shrink-0 place-items-center rounded-2xl border ${
                        entry.active
                          ? "border-accent/40 bg-accent/15 text-accent-text"
                          : "border-line bg-raised text-faint"
                      }`}
                    >
                      <Icon name="attendance" />
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block font-extrabold tracking-[-0.01em]">
                        {day}{" "}
                        <span className="tabular-nums text-accent-text">
                          {timeLabel(entry.start_time)}–{timeLabel(entry.end_time)}
                        </span>
                      </span>
                      <span className="mt-0.5 block truncate text-sm text-mute">
                        {groupName(entry.group_id)}
                        {clubs.length > 1 && clubName(entry.club_id)
                          ? ` · ${clubName(entry.club_id)}`
                          : ""}
                      </span>
                    </span>
                    <Badge tone={entry.active ? "good" : "neutral"}>
                      {entry.active ? "Aktywny" : "Wyłączony"}
                    </Badge>
                    <span className="flex flex-wrap gap-1.5">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void toggleActive(entry)}
                        className="inline-flex min-h-11 items-center rounded-xl border border-line px-3 text-[13px] font-bold text-mute transition hover:border-accent/50 hover:text-accent-text disabled:opacity-50"
                      >
                        {entry.active ? "Wyłącz" : "Włącz"}
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => startEdit(entry)}
                        aria-label={`Edytuj harmonogram: ${day} ${timeLabel(entry.start_time)}`}
                        className="inline-flex min-h-11 items-center gap-1.5 rounded-xl border border-line bg-raised/50 px-3 text-[13px] font-bold transition hover:border-accent/50 hover:text-accent-text disabled:opacity-50"
                      >
                        <Icon name="edit" />
                        Edytuj
                      </button>
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void remove(entry)}
                        aria-label={`Usuń harmonogram: ${day} ${timeLabel(entry.start_time)}`}
                        className="inline-flex min-h-11 items-center gap-1.5 rounded-xl px-3 text-[13px] font-bold text-mute transition hover:bg-danger/10 hover:text-danger disabled:opacity-50"
                      >
                        <Icon name="trash" />
                        Usuń
                      </button>
                    </span>
                  </li>
                );
              })}
            </ul>
          )}
        </Card>

      </div>

      <Modal
        open={modalOpen}
        onClose={() => { if (!busy) resetForm(); }}
        icon={editing ? "edit" : "plus"}
        title={editing ? "Edytuj wpis harmonogramu" : "Nowy trening w harmonogramie"}
        hint="Cały klub albo jedna grupa, stały dzień i godziny."
      >
        <form onSubmit={submit} className="grid gap-4" noValidate>
          {clubs.length > 1 ? (
            <Field label="Klub *">
              <select
                className={`${fieldClass} rounded-2xl px-3.5`}
                value={form.club_id}
                onChange={(e) => setForm({ ...form, club_id: e.target.value, group_id: "" })}
              >
                <option value="">— wybierz klub —</option>
                {clubs.map((club) => (
                  <option key={club.id} value={club.id}>
                    {club.name}
                  </option>
                ))}
              </select>
            </Field>
          ) : null}
          <Field label="Zakres">
            <select
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={form.group_id}
              onChange={(e) => setForm({ ...form, group_id: e.target.value })}
            >
              <option value="">Cały klub</option>
              {visibleGroups.map((group) => (
                <option key={group.id} value={group.id}>
                  Grupa: {group.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Dzień tygodnia *">
            <div className="grid grid-cols-7 gap-1 rounded-2xl border border-line bg-ink p-1" role="group" aria-label="Dzień tygodnia">
              {WEEKDAYS.map(([key, label]) => (
                <button
                  key={key}
                  type="button"
                  aria-pressed={form.weekday === key}
                  aria-label={label}
                  title={label}
                  onClick={() => setForm({ ...form, weekday: key })}
                  className={`min-h-11 rounded-xl text-sm font-bold transition ${
                    form.weekday === key
                      ? "bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]"
                      : "text-mute hover:bg-raised hover:text-paper"
                  }`}
                >
                  {label.slice(0, 2)}
                </button>
              ))}
            </div>
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Od *">
              <input
                className={`${fieldClass} rounded-2xl px-3.5`}
                type="time"
                value={form.start_time}
                onChange={(e) => setForm({ ...form, start_time: e.target.value })}
              />
            </Field>
            <Field label="Do *">
              <input
                className={`${fieldClass} rounded-2xl px-3.5`}
                type="time"
                value={form.end_time}
                onChange={(e) => setForm({ ...form, end_time: e.target.value })}
              />
            </Field>
          </div>
          <label className="flex min-h-11 cursor-pointer items-center justify-between gap-3 rounded-2xl border border-line bg-ink/40 px-3.5">
            <span className="text-sm font-semibold">
              Aktywny
              <span className="block text-xs font-normal text-mute">
                Tylko aktywne wpisy tworzą automatyczne nieobecności.
              </span>
            </span>
            <input
              type="checkbox"
              checked={form.active}
              onChange={(e) => setForm({ ...form, active: e.target.checked })}
              className="h-5 w-5 shrink-0 accent-[#d4f542]"
            />
          </label>
          {formError ? (
            <p role="alert" className="text-sm font-semibold text-danger">
              {formError}
            </p>
          ) : null}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy}>
              <Icon name={editing ? "check" : "plus"} />
              {busy ? "Zapisywanie…" : editing ? "Zapisz zmiany" : "Dodaj do harmonogramu"}
            </Button>
            <Button tone="line" onClick={resetForm} disabled={busy}>
              Anuluj
            </Button>
          </div>
        </form>
      </Modal>
    </section>
  );
}
