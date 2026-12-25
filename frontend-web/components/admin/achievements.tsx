"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Empty, Field, Icon, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { ruleLabel } from "./shared";
import type { AchievementDef } from "./shared";

export function AchievementAdmin() {
  const feedback = useFeedback();
  const [rows, setRows] = useState<AchievementDef[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ruleError, setRuleError] = useState<string | null>(null);
  const [editing, setEditing] = useState<string | null>(null);
  const [tab, setTab] = useState<"active" | "archived">("active");
  const [formOpen, setFormOpen] = useState(false);
  const [form, setForm] = useState({
    name: "",
    description: "",
    category: "rekordy",
    kind: "snatch_kg",
    threshold: "80",
  });
  useEffect(() => {
    api<{ achievements: AchievementDef[] }>("/admin/achievements?include_archived=true")
      .then((data) => setRows(data.achievements))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setRuleError(null);
    const bare = form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week";
    const amount = Number(form.threshold.replace(",", "."));
    if (!bare && (!Number.isFinite(amount) || amount <= 0)) {
      setRuleError("Podaj próg większy od zera.");
      return;
    }
    const rule =
      form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week"
        ? { type: form.kind }
        : form.kind === "streak" || form.kind === "sessions"
          ? { type: form.kind, count: amount }
          : form.kind === "sinclair"
            ? { type: form.kind, points: amount }
            : { type: form.kind, threshold: amount };
    try {
      await api(editing ? `/admin/achievements/${editing}` : "/admin/achievements", {
        method: editing ? "PATCH" : "POST",
        body: JSON.stringify({
          name: form.name,
          description: form.description,
          category: form.category,
          rule,
          active: true,
        }),
      });
      feedback.toast(editing ? "Zapisano osiągnięcie" : "Dodano osiągnięcie");
      setEditing(null);
      setFormOpen(false);
      const data = await api<{ achievements: AchievementDef[] }>("/admin/achievements?include_archived=true");
      setRows(data.achievements);
      setForm({ name: "", description: "", category: form.category, kind: form.kind, threshold: form.threshold });
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  async function remove(row: AchievementDef) {
    const ok = await feedback.confirm(`Zarchiwizować osiągnięcie „${row.name}”?`);
    if (!ok) return;
    try {
      await api(`/admin/achievements/${row.id}`, { method: "DELETE" });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, archived: true, active: false } : item)) ?? null);
      feedback.toast("Zarchiwizowano", () =>
        void api(`/admin/achievements/${row.id}/restore`, { method: "POST" }).then(async () => {
          const data = await api<{ achievements: AchievementDef[] }>("/admin/achievements?include_archived=true");
          setRows(data.achievements);
        }),
      );
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }


  async function restore(row: AchievementDef) {
    try {
      await api(`/admin/achievements/${row.id}/restore`, { method: "POST" });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, archived: false, active: true } : item)) ?? null);
      feedback.toast("Przywrócono osiągnięcie");
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  async function removePermanent(row: AchievementDef) {
    const ok = await feedback.confirm(
      `Usunąć na stałe „${row.name}”? Zdobyte odznaki zawodników też znikną. Tej operacji nie da się cofnąć.`,
    );
    if (!ok) return;
    try {
      await api(`/admin/achievements/${row.id}/permanent`, { method: "DELETE" });
      setRows((current) => current?.filter((item) => item.id !== row.id) ?? null);
      feedback.toast("Usunięto na stałe");
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  async function toggle(row: AchievementDef) {
    try {
      await api(`/admin/achievements/${row.id}`, {
        method: "PATCH",
        body: JSON.stringify({ active: !row.active }),
      });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, active: !item.active } : item)) ?? null);
      feedback.toast(row.active ? "Wyłączono osiągnięcie" : "Włączono osiągnięcie");
    } catch (err) {
      setRuleError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error && !rows) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Odznaki
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
              {t.achievements}
            </h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              Definicje odznak zawodników: warunek, próg i kategoria. Wyłączone nie
              przyznają się nikomu.
            </p>
          </div>
          <div className="flex items-center gap-3">
            <div className="min-w-[76px] rounded-2xl border border-accent/40 bg-accent/10 px-3.5 py-3 text-center shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]">
              <p className="text-2xl leading-none font-black tracking-tight text-accent-text tabular-nums">
                {rows.filter((row) => row.active).length}/{rows.length}
              </p>
              <p className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">Aktywne</p>
            </div>
            <Button
              onClick={() => {
                setEditing(null);
                setRuleError(null);
                setForm({ name: "", description: "", category: "rekordy", kind: "snatch_kg", threshold: "80" });
                setFormOpen(true);
              }}
            >
              <Icon name="plus" />
              Nowe osiągnięcie
            </Button>
          </div>
        </div>
      </header>
      <Modal
        open={formOpen}
        onClose={() => { setFormOpen(false); setEditing(null); }}
        icon="achievements"
        title={editing ? "Edytuj osiągnięcie" : "Nowe osiągnięcie"}
        hint="Warunek i próg decydują, kiedy odznaka przyzna się zawodnikowi."
      >
      <form onSubmit={create} className="grid gap-3">
        <Field label={t.name}>
          <input className={fieldClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
        </Field>
        <Field label={t.description}>
          <input className={fieldClass} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        </Field>
        <Field label="Kategoria">
          <select className={fieldClass} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
            <option value="rekordy">Rekordy</option>
            <option value="regularnosc">Regularność</option>
            <option value="sinclair">Sinclair</option>
            <option value="poczatek">Pierwsze kroki</option>
          </select>
        </Field>
        <Field label="Warunek" error={ruleError}>
          <select className={fieldClass} value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value })}>
            <option value="snatch_kg">Rwanie, kg</option>
            <option value="clean_and_jerk_kg">Podrzut, kg</option>
            <option value="total_kg">Dwubój, kg</option>
            <option value="sinclair">Sinclair, punkty</option>
            <option value="streak">Seria obecności</option>
            <option value="sessions">Liczba treningów</option>
            <option value="first_session">Pierwszy trening</option>
            <option value="first_record">Pierwszy rekord</option>
            <option value="full_week">Pełny tydzień obecności</option>
          </select>
        </Field>
        {form.kind === "first_session" || form.kind === "first_record" || form.kind === "full_week" ? null : (
          <Field label="Próg">
            <input className={fieldClass} inputMode="decimal" value={form.threshold} onChange={(e) => setForm({ ...form, threshold: e.target.value })} />
          </Field>
        )}
        <div className="flex flex-wrap gap-2">
          <Button type="submit">{editing ? t.save : t.add}</Button>
          <Button tone="line" onClick={() => { setFormOpen(false); setEditing(null); }}>
            Anuluj
          </Button>
        </div>
      </form>
      </Modal>

      {rows.length === 0 ? (
        <Empty
          title="Brak osiągnięć"
          text="Zdefiniuj pierwszą odznakę — zawodnicy zobaczą ją na stronie osiągnięć."
          action="Nowe osiągnięcie"
          onAction={() => setFormOpen(true)}
        />
      ) : null}
      <div className="flex gap-2" role="tablist" aria-label="Osiągnięcia">
        <Button tone={tab === "active" ? "accent" : "line"} onClick={() => setTab("active")}>
          Aktywne ({rows.filter((row) => !row.archived).length})
        </Button>
        <Button tone={tab === "archived" ? "accent" : "line"} onClick={() => setTab("archived")}>
          Archiwum ({rows.filter((row) => row.archived).length})
        </Button>
      </div>
      {rows.filter((row) => (tab === "archived" ? row.archived : !row.archived)).length === 0 ? (
        <Empty icon="achievements" title={tab === "archived" ? "Archiwum jest puste" : "Brak aktywnych osiągnięć"} text={tab === "archived" ? "Zarchiwizowane odznaki pojawią się tutaj." : "Dodaj nowe osiągnięcie albo przywróć z archiwum."} action="Nowe osiągnięcie" onAction={() => setFormOpen(true)} />
      ) : null}
      <div className="grid gap-3 sm:grid-cols-2">
      {rows.filter((row) => (tab === "archived" ? row.archived : !row.archived)).map((row) => (
        <Card key={row.id} className={`rounded-[24px] p-4 sm:p-5 ${row.active ? "" : "opacity-60"}`}>
          <div className="flex items-start gap-3">
            <span
              aria-hidden
              className={`grid h-11 w-11 shrink-0 place-items-center rounded-2xl border ${
                row.active
                  ? "border-accent/50 bg-accent/15 text-accent-text"
                  : "border-line bg-raised text-faint"
              }`}
            >
              <Icon name="achievements" />
            </span>
            <div className="min-w-0 flex-1">
              <p className="text-lg leading-snug font-extrabold tracking-[-0.01em] break-words">{row.name}</p>
              <p className="mt-0.5 text-sm leading-relaxed break-words text-mute">{row.description}</p>
            </div>
            <Badge tone={row.archived ? "neutral" : row.active ? "good" : "neutral"}>{row.archived ? "Archiwum" : row.active ? "Aktywne" : "Wyłączone"}</Badge>
          </div>
          <p className="mt-3 text-xs font-semibold tracking-wide text-faint uppercase">
            {row.category} · {ruleLabel(row.rule)}
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            {row.archived ? (
              <>
                <Button tone="line" onClick={() => void restore(row)}>Przywróć</Button>
                <Button tone="danger" onClick={() => void removePermanent(row)}>Usuń na stałe</Button>
              </>
            ) : (
            <Button tone="line" onClick={() => void toggle(row)}>
              {row.active ? "Wyłącz" : "Włącz"}
            </Button>
            )}
            {!row.archived ? (<>
            <Button
              tone="line"
              onClick={() => {
                setForm({
                  name: row.name,
                  description: row.description,
                  category: row.category,
                  kind: String((row.rule as { type?: string }).type ?? "snatch_kg"),
                  threshold: String(
                    (row.rule as { threshold?: number; count?: number; points?: number }).threshold ??
                      (row.rule as { count?: number }).count ??
                      (row.rule as { points?: number }).points ??
                      "",
                  ),
                });
                setEditing(row.id);
                setRuleError(null);
                setFormOpen(true);
              }}
            >
              Edytuj
            </Button>
            <Button tone="danger" onClick={() => void remove(row)}>
              {t.archive}
            </Button>
            </>) : null}
          </div>
        </Card>
      ))}
      </div>
    </div>
  );
}
