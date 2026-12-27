"use client";

import { useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Field, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { FLAG_META, normalizeFlags, type FlagValue } from "@/lib/flags";
import { useFlags } from "@/lib/flags-context";

export function FlagsEditor() {
  const { flags, setFlags, refreshFlags } = useFlags();
  const feedback = useFeedback();
  const [editing, setEditing] = useState<string | null>(null);
  const [draft, setDraft] = useState<FlagValue>("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const meta = FLAG_META.find((row) => row.key === editing) ?? (editing ? { key: editing, label: editing, hint: "Flaga z backendu", kind: (typeof flags[editing] === "boolean" ? "bool" : typeof flags[editing] === "number" ? "number" : "text") as "bool" | "number" | "text" } : undefined);
  const extraKeys = Object.keys(flags).filter((key) => !FLAG_META.some((row) => row.key === key)).sort();

  function open(key: string) {
    setEditing(key);
    setDraft(flags[key] ?? "");
    setError(null);
  }

  async function save() {
    if (!meta) return;
    if (meta.kind === "number") {
      const n = Number(draft);
      if (!Number.isFinite(n) || (meta.min != null && n < meta.min) || (meta.max != null && n > meta.max)) {
        setError(`Podaj liczbę ${meta.min ?? ""}–${meta.max ?? ""}.`);
        return;
      }
    }
    if (meta.key === "maintenance_mode" && draft === true && !(await feedback.confirm("Włączyć tryb konserwacji? Platforma zablokuje się dla wszystkich poza superadminem."))) return;
    setBusy(true);
    setError(null);
    try {
      const value = meta.kind === "number" ? Number(draft) : draft;
      const result = await api<unknown>("/admin/flags", { method: "PATCH", body: JSON.stringify({ flags: { [meta.key]: value } }) });
      const next = result && typeof result === "object" && Object.keys(result as object).length ? normalizeFlags(result) : normalizeFlags({ ...flags, [meta.key]: value });
      setFlags(next);
      window.dispatchEvent(new Event("slavsztanga-flags-changed"));
      void refreshFlags();
      feedback.toast(`Flaga ${meta.key} zapisana`);
      setEditing(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Nie udało się zapisać flagi.");
    } finally {
      setBusy(false);
    }
  }

  const row = (key: string, label: string, hint: string) => {
    const value = flags[key];
    return (
      <button key={key} type="button" onClick={() => open(key)} className="flex min-h-14 w-full items-center gap-3 rounded-2xl border border-line px-4 py-3 text-left transition hover:border-[var(--line-strong)]">
        <span className="min-w-0 flex-1">
          <span className="block font-semibold">{label}</span>
          <span className="block truncate text-xs text-mute">{key} · {hint}</span>
        </span>
        {typeof value === "boolean" ? (
          <Badge tone={value ? "good" : "neutral"}>{value ? "włączona" : "wyłączona"}</Badge>
        ) : (
          <span className="max-w-40 truncate text-sm font-semibold text-accent-text">{String(value ?? "—") || "—"}</span>
        )}
      </button>
    );
  };

  return (
    <Card>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-extrabold">Flagi platformy</h2>
          <p className="text-sm text-mute">Kliknij flagę, aby zmienić ją w oknie. Zmiana działa od razu.</p>
        </div>
        <Button tone="line" onClick={() => void refreshFlags()}>Odśwież</Button>
      </div>
      <div className="mt-4 grid gap-2 sm:grid-cols-2">
        {FLAG_META.map((item) => row(item.key, item.label, item.hint))}
        {extraKeys.map((key) => row(key, key, "Flaga z backendu"))}
      </div>
      <Modal open={meta != null} onClose={() => setEditing(null)} title={meta?.label ?? "Flaga"} hint={meta ? `${meta.key} · ${meta.hint}` : undefined} icon="flag">
        {meta ? (
          <div className="flex flex-col gap-4">
            {error ? <Banner kind="error">{error}</Banner> : null}
            {meta.kind === "bool" ? (
              <button
                type="button" role="switch" aria-checked={draft === true}
                aria-label={meta.label}
                onClick={() => setDraft(draft !== true)}
                className="flex min-h-14 items-center justify-between rounded-2xl border border-line px-4"
              >
                <span className="font-semibold">{draft === true ? "Włączona" : "Wyłączona"}</span>
                <span className={`relative h-8 w-14 rounded-full border ${draft === true ? "border-accent bg-accent" : "border-line bg-ink"}`}>
                  <span className={`absolute top-1/2 h-6 w-6 -translate-y-1/2 rounded-full ${draft === true ? "left-[1.625rem] bg-on-accent" : "left-1 bg-mute"}`} />
                </span>
              </button>
            ) : meta.kind === "number" ? (
              <Field label="Wartość">
                <input className={fieldClass} type="number" min={meta.min} max={meta.max} value={String(draft)} onChange={(e) => setDraft(e.target.value)} />
              </Field>
            ) : (
              <Field label="Wartość">
                <textarea className={`${fieldClass} min-h-24 py-3`} value={String(draft)} onChange={(e) => setDraft(e.target.value)} />
              </Field>
            )}
            <div className="flex gap-2">
              <Button disabled={busy} onClick={() => void save()}>{busy ? "Zapisywanie…" : "Zapisz flagę"}</Button>
              <Button tone="ghost" onClick={() => setEditing(null)}>Anuluj</Button>
            </div>
          </div>
        ) : null}
      </Modal>
    </Card>
  );
}
