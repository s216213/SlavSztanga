"use client";

import { useCallback, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { PremiumDatePicker } from "@/components/date-picker";
import { Badge, Banner, Button, Empty, Field, Pending, fieldClass } from "@/components/ui";
import { api, readView } from "@/lib/api";
import { formatKg } from "@/lib/format";
import { normalizeStarts, type StartRow } from "@/lib/performance";

type Form = {
  date: string; competition: string; category: string; body: string; place: string; note: string;
  snatch: string[]; clean: string[]; snatchOk: boolean[]; cleanOk: boolean[];
};
const emptyForm = (): Form => ({ date: new Date().toISOString().slice(0, 10), competition: "", category: "", body: "", place: "", note: "", snatch: ["", "", ""], clean: ["", "", ""], snatchOk: [true, true, true], cleanOk: [true, true, true] });
const toForm = (row: StartRow): Form => ({
  date: row.date, competition: row.competition, category: row.category ?? "",
  body: row.bodyWeightKg?.toString().replace(".", ",") ?? "", place: row.place?.toString() ?? "", note: row.note,
  snatch: row.snatchAttempts.map((v) => v?.toString().replace(".", ",") ?? ""),
  clean: row.cleanAttempts.map((v) => v?.toString().replace(".", ",") ?? ""),
  snatchOk: [true, true, true], cleanOk: [true, true, true],
});
const parse = (v: string) => { const n = Number(v.trim().replace(",", ".")); return v.trim() && Number.isFinite(n) ? n : null; };

export function StartsSection({ athleteId, canEdit }: { athleteId: string; canEdit: boolean }) {
  const feedback = useFeedback();
  const [rows, setRows] = useState<StartRow[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [detail, setDetail] = useState<StartRow | null>(null);
  const [editing, setEditing] = useState<StartRow | "new" | null>(null);
  const [form, setForm] = useState<Form>(emptyForm);
  const [busy, setBusy] = useState(false);
  const readOnly = readView() != null;
  const editable = canEdit && !readOnly;

  const load = useCallback(() => {
    api<unknown>(`/athletes/${athleteId}/starts`)
      .then((data) => { setRows(normalizeStarts(data)); setError(null); })
      .catch((err: unknown) => { setRows([]); setError(err instanceof Error ? err.message : "Nie udało się wczytać startów."); });
  }, [athleteId]);
  useEffect(load, [load]);

  function open(row: StartRow | "new") {
    setEditing(row);
    setForm(row === "new" ? emptyForm() : toForm(row));
  }

  async function save() {
    if (!form.date || !form.competition.trim()) { setError("Podaj datę i nazwę zawodów."); return; }
    const attempts = (values: string[], ok: boolean[]) =>
      values.map((v, i) => ({ kg: parse(v), success: ok[i] })).filter((a): a is { kg: number; success: boolean } => a.kg != null && a.kg > 0);
    const payload = {
      date: form.date, competition_name: form.competition.trim(),
      category: form.category.trim() || null,
      snatch_attempts: attempts(form.snatch, form.snatchOk),
      cj_attempts: attempts(form.clean, form.cleanOk),
      bodyweight_kg: parse(form.body), place: parse(form.place), note: form.note.trim(),
      historical: true,
    };
    if (!payload.snatch_attempts.length && !payload.cj_attempts.length) { setError("Podaj próby przynajmniej jednego boju."); return; }
    setBusy(true); setError(null);
    try {
      if (editing === "new") await api(`/athletes/${athleteId}/starts`, { method: "POST", body: JSON.stringify(payload) });
      else if (editing) await api(`/athletes/${athleteId}/starts/${editing.id}`, { method: "PATCH", body: JSON.stringify(payload) });
      feedback.toast("Start zapisany");
      setEditing(null); load();
    } catch (err) { setError(err instanceof Error ? err.message : "Nie udało się zapisać startu."); }
    finally { setBusy(false); }
  }

  async function remove(row: StartRow) {
    if (!(await feedback.confirm(`Usunąć start „${row.competition}” z ${row.date}?`))) return;
    try {
      await api(`/athletes/${athleteId}/starts/${row.id}`, { method: "DELETE" });
      feedback.toast("Start usunięty"); setDetail(null); load();
    } catch (err) { feedback.toast(err instanceof Error ? err.message : "Nie udało się usunąć startu."); }
  }

  if (!rows) return <Pending />;
  const bestTotal = rows.reduce<number | null>((acc, r) => (r.totalKg != null && (acc == null || r.totalKg > acc) ? r.totalKg : acc), null);
  return (
    <div className="flex flex-col gap-3">
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-mute">
          {rows.length ? `${rows.length} startów${bestTotal != null ? ` · najlepszy dwubój ${formatKg(bestTotal)} kg` : ""}` : "Historia występów na zawodach."}
        </p>
        {editable ? <Button onClick={() => open("new")}>+ Dodaj start historyczny</Button> : null}
      </div>
      {rows.length === 0 ? (
        <Empty title="Brak startów" text={editable ? "Dodaj pierwszy historyczny start zawodnika." : "Trener nie wpisał jeszcze startów. Pojawią się tu po zawodach."}
          action={editable ? "Dodaj start" : undefined} onAction={editable ? () => open("new") : undefined} />
      ) : rows.map((row) => (
        <button key={row.id} type="button" onClick={() => setDetail(row)} className="app-card w-full rounded-2xl border border-line bg-card px-4 py-3 text-left transition hover:border-[var(--line-strong)]">
          <span className="flex flex-wrap items-center gap-2">
            <span className="font-bold">{row.competition}</span>
            {row.place ? <Badge tone={row.place <= 3 ? "good" : "neutral"}>#{row.place}</Badge> : null}
            {row.category ? <Badge tone="info">kat. {row.category}</Badge> : null}
            <span className="ml-auto text-sm font-semibold text-accent-text">{row.totalKg != null ? `${formatKg(row.totalKg)} kg` : "—"}</span>
          </span>
          <span className="mt-1 block text-sm text-mute">
            {row.date} · rwanie {formatKg(row.snatchKg)} · podrzut {formatKg(row.cleanKg)}
            {row.sinclair != null ? ` · Sinclair ${row.sinclair.toFixed(1)}` : ""}
            {row.bodyWeightKg != null ? ` · masa ${formatKg(row.bodyWeightKg)} kg` : ""}
          </span>
        </button>
      ))}

      <Modal open={detail != null} onClose={() => setDetail(null)} title={detail?.competition ?? "Start"} hint={detail ? `${detail.date}${detail.category ? ` · kategoria ${detail.category}` : ""}` : undefined} icon="events">
        {detail ? (
          <div className="flex flex-col gap-4">
            <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
              {[
                ["Rwanie", detail.snatchKg != null ? `${formatKg(detail.snatchKg)} kg` : "—"],
                ["Podrzut", detail.cleanKg != null ? `${formatKg(detail.cleanKg)} kg` : "—"],
                ["Dwubój", detail.totalKg != null ? `${formatKg(detail.totalKg)} kg` : "—"],
                ["Masa", detail.bodyWeightKg != null ? `${formatKg(detail.bodyWeightKg)} kg` : "—"],
                ["Miejsce", detail.place ? `#${detail.place}` : "—"],
                ["Sinclair", detail.sinclair != null ? detail.sinclair.toFixed(2) : "—"],
              ].map(([label, value]) => (
                <div key={label} className="rounded-2xl border border-line px-3 py-2"><dt className="text-xs text-faint uppercase">{label}</dt><dd className="mt-1 text-lg font-semibold">{value}</dd></div>
              ))}
            </dl>
            <p className="text-sm text-mute">
              Próby rwanie: {detail.snatchAttempts.map((v) => (v == null ? "—" : formatKg(v))).join(" / ")} kg<br />
              Próby podrzut: {detail.cleanAttempts.map((v) => (v == null ? "—" : formatKg(v))).join(" / ")} kg
            </p>
            {detail.note ? <p className="text-sm">{detail.note}</p> : null}
            {editable ? (
              <div className="flex flex-wrap gap-2">
                <Button onClick={() => { setDetail(null); open(detail); }}>Edytuj</Button>
                <Button tone="danger" onClick={() => void remove(detail)}>Usuń start</Button>
              </div>
            ) : null}
          </div>
        ) : null}
      </Modal>

      <Modal open={editing != null} onClose={() => setEditing(null)} title={editing === "new" ? "Dodaj start historyczny" : "Edytuj start"} hint="Data, zawody, kategoria, próby, masa i miejsce." icon="events" wide>
        <div className="grid gap-4 sm:grid-cols-2">
          {error ? <div className="sm:col-span-2"><Banner kind="error">{error}</Banner></div> : null}
          <Field label="Data"><PremiumDatePicker value={form.date} onChange={(value) => setForm({ ...form, date: value })} /></Field>
          <Field label="Zawody"><input className={fieldClass} value={form.competition} onChange={(e) => setForm({ ...form, competition: e.target.value })} placeholder="Np. Mistrzostwa Śląska" /></Field>
          <Field label="Kategoria"><input className={fieldClass} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} placeholder="Np. 65" /></Field>
          <Field label="Masa ciała (kg)"><input className={fieldClass} inputMode="decimal" value={form.body} onChange={(e) => setForm({ ...form, body: e.target.value })} /></Field>
          <Field label="Miejsce"><input className={fieldClass} inputMode="numeric" value={form.place} onChange={(e) => setForm({ ...form, place: e.target.value })} /></Field>
          <Field label="Notatka"><input className={fieldClass} value={form.note} onChange={(e) => setForm({ ...form, note: e.target.value })} /></Field>
          {(["snatch", "clean"] as const).map((lift) => (
            <fieldset key={lift} className="sm:col-span-2">
              <legend className="mb-2 text-xs font-semibold tracking-wide text-mute uppercase">{lift === "snatch" ? "Próby — rwanie (kg)" : "Próby — podrzut (kg)"}</legend>
              <div className="grid grid-cols-3 gap-2">
                {form[lift].map((value, i) => {
                  const okKey = lift === "snatch" ? "snatchOk" : "cleanOk";
                  return (
                    <span key={i} className="flex flex-col gap-1">
                      <input aria-label={`${lift === "snatch" ? "Rwanie" : "Podrzut"} próba ${i + 1}`} className={fieldClass} inputMode="decimal" placeholder={`${i + 1}. próba`} value={value}
                        onChange={(e) => setForm({ ...form, [lift]: form[lift].map((v, j) => (j === i ? e.target.value : v)) })} />
                      <button type="button" aria-pressed={form[okKey][i]}
                        onClick={() => setForm({ ...form, [okKey]: form[okKey].map((v, j) => (j === i ? !v : v)) })}
                        className={`min-h-12 rounded-xl text-xs font-bold ${form[okKey][i] ? "bg-good/15 text-good" : "bg-danger/15 text-danger"}`}>
                        {form[okKey][i] ? "zaliczona" : "spalona"}
                      </button>
                    </span>
                  );
                })}
              </div>
            </fieldset>
          ))}
          <div className="flex gap-2 sm:col-span-2">
            <Button disabled={busy} onClick={() => void save()}>{busy ? "Zapisywanie…" : "Zapisz start"}</Button>
            <Button tone="ghost" onClick={() => setEditing(null)}>Anuluj</Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
