"use client";

/**
 * Import planów z Excela/CSV i eksport dziennika (propozycja 12, web).
 * Plik jest walidowany na serwerze: najpierw podgląd z błędami per
 * wiersz po polsku, dopiero potem zapis (transakcyjnie, wszystko albo nic).
 */

import { ChangeEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, Field, Icon, fieldClass } from "@/components/ui";
import { Modal } from "@/components/modal";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import {
  IMPORT_TEMPLATE_CSV,
  canImport,
  downloadText,
  fileToBase64,
  importLoadLabel,
  isImportFileName,
  type ImportPreview,
} from "@/lib/transfer";
import type { Athlete } from "@/lib/types";

type ImportResult = {
  ok: boolean;
  created: { id: string; name: string; item_count: number }[];
  imported_plans: number;
  imported_rows: number;
};

type JournalExport = { filename: string; rows: number; csv: string };

export function TransferScreen() {
  const feedback = useFeedback();
  const [fileName, setFileName] = useState<string | null>(null);
  const [payload, setPayload] = useState<{ filename: string; content_base64: string } | null>(null);
  const [preview, setPreview] = useState<ImportPreview | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<ImportResult | null>(null);

  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [athleteId, setAthleteId] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState(todayIso());
  const [exporting, setExporting] = useState(false);
  const [importConfirm, setImportConfirm] = useState(false);
  const [exportOpen, setExportOpen] = useState(false);

  useEffect(() => {
    api<Athlete[]>("/athletes")
      .then((rows) => {
        setAthletes(rows);
        setAthleteId((current) => current || rows[0]?.user_id || "");
      })
      .catch(() => setAthletes([]));
  }, []);

  async function onFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setError(null);
    setDone(null);
    setPreview(null);
    if (!isImportFileName(file.name)) {
      setError("Obsługiwane formaty to CSV i XLSX — wybierz plik .csv albo .xlsx.");
      return;
    }
    if (file.size > 700_000) {
      setError("Plik jest za duży (maksymalnie 700 KB) — podziel import na mniejsze części.");
      return;
    }
    setBusy(true);
    try {
      const nextPayload = { filename: file.name, content_base64: await fileToBase64(file) };
      const nextPreview = await api<ImportPreview>("/plans/import/preview", {
        method: "POST",
        body: JSON.stringify(nextPayload),
      });
      setFileName(file.name);
      setPayload(nextPayload);
      setPreview(nextPreview);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  async function runImport() {
    if (!payload || !canImport(preview) || busy) return;
    setBusy(true);
    setError(null);
    try {
      const result = await api<ImportResult>("/plans/import", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      setDone(result);
      setPreview(null);
      setPayload(null);
      setFileName(null);
      setImportConfirm(false);
      feedback.toast(`Zaimportowano plany: ${result.imported_plans}.`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  async function runExport() {
    if (!athleteId || exporting) return;
    setExporting(true);
    setError(null);
    try {
      const params = new URLSearchParams({ athlete_id: athleteId });
      if (from) params.set("from", from);
      if (to) params.set("to", to);
      const result = await api<JournalExport>(`/journal/export?${params.toString()}`);
      downloadText(result.filename, result.csv);
      setExportOpen(false);
      feedback.toast(
        result.rows > 0
          ? `Wyeksportowano dziennik: ${result.rows} serii.`
          : "Dziennik jest pusty w wybranym zakresie — pobrano sam nagłówek CSV.",
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setExporting(false);
    }
  }

  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative">
          <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
            <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
            Pliki
          </p>
          <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
            Import i eksport
          </h1>
          <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
            Plany z Excela albo CSV z podglądem przed zapisem oraz eksport dziennika
            zawodnika do CSV.
          </p>
        </div>
      </header>
      {error ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}
      {done ? (
        <Banner kind="ok">
          Zaimportowano {done.imported_plans}{" "}
          {done.imported_plans === 1 ? "plan" : "planów"} ({done.imported_rows} wierszy):{" "}
          {done.created.map((plan) => `${plan.name} (${plan.item_count} ćw.)`).join(", ")}. Plany
          znajdziesz w Kreatorze planów.
        </Banner>
      ) : null}

      <Card className="rounded-[24px] p-4 sm:p-6">
        <div className="flex items-start gap-3">
          <span aria-hidden className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]">
            <Icon name="archive" />
          </span>
          <h2 className="pt-2 text-lg font-extrabold tracking-[-0.01em]">Import planów (CSV / XLSX)</h2>
        </div>
        <p className="mt-1 text-sm text-mute">
          Pierwszy wiersz to nagłówki:{" "}
          <code className="rounded bg-raised px-1.5 py-0.5 text-[13px] break-all">
            plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi
          </code>
          . Typ to <strong>kg</strong> albo <strong>procent</strong>; dla procentu kolumna{" "}
          <strong>procent_z</strong> wskazuje rekord (rwanie, podrzut, przysiad tylny, przysiad
          przedni, martwy ciąg) — pusta oznacza rekord przypisany do ćwiczenia. Ćwiczenia muszą
          istnieć w Słowniku ćwiczeń. Nic nie zapisuje się przed podglądem.
        </p>
        <div className="mt-4 flex flex-wrap items-center gap-2">
          <label className="inline-flex min-h-11 w-full cursor-pointer items-center justify-center gap-2 rounded-xl bg-accent px-4 text-sm font-bold text-on-accent shadow-[0_12px_28px_-12px_rgba(212,245,66,0.9)] transition-all duration-150 hover:-translate-y-px sm:w-auto">
            {busy ? "Sprawdzam plik…" : "Wybierz plik CSV / XLSX"}
            <input
              type="file"
              accept=".csv,.xlsx,.txt"
              className="sr-only"
              onChange={(event) => void onFile(event)}
              disabled={busy}
            />
          </label>
          <Button
            tone="line"
            onClick={() => downloadText("szablon-importu-planow.csv", `\ufeff${IMPORT_TEMPLATE_CSV}`)}
          >
            Pobierz szablon CSV
          </Button>
          {fileName ? <Badge>{fileName}</Badge> : null}
        </div>

        {preview ? (
          <div className="mt-5 border-t border-line pt-4">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="font-bold">Podgląd importu</h3>
              <Badge tone={preview.errors.length === 0 ? "good" : "danger"}>
                {preview.valid_rows} z {preview.total_rows} wierszy poprawnych
              </Badge>
              <Badge>
                {preview.plans.length} {preview.plans.length === 1 ? "plan" : "planów"}
              </Badge>
            </div>
            {preview.errors.length > 0 ? (
              <div className="mt-3 rounded-xl border border-danger/40 bg-danger/10 px-4 py-3">
                <p className="font-semibold">
                  Popraw błędy w pliku i wybierz go jeszcze raz — import jest wstrzymany:
                </p>
                <ul className="mt-2 grid gap-1.5 text-sm">
                  {preview.errors.map((rowError, index) => (
                    <li key={`${rowError.row}-${index}`}>
                      <strong>Wiersz {rowError.row}:</strong> {rowError.message}
                    </li>
                  ))}
                </ul>
              </div>
            ) : null}
            <div className="mt-4 grid gap-4">
              {preview.plans.map((plan) => (
                <div key={plan.name} className="min-w-0 rounded-2xl border border-line bg-ink/40 p-3.5">
                  <p className="font-bold">
                    {plan.name}{" "}
                    <span className="text-sm font-medium text-mute">
                      ({plan.items.length} {plan.items.length === 1 ? "ćwiczenie" : "ćwiczeń"})
                    </span>
                  </p>
                  <ul className="mt-2 grid gap-1.5 text-sm">
                    {plan.items.map((item, index) => (
                      <li key={index} className="flex flex-wrap items-baseline gap-x-2 rounded-xl border border-line/60 bg-card/60 px-3 py-2">
                        <span className="font-semibold break-words">{item.exercise_name}</span>
                        <span className="text-mute">
                          {item.sets}×{item.reps} · {importLoadLabel(item)}
                          {item.rest_seconds > 0 ? ` · przerwa ${item.rest_seconds} s` : ""}
                          {item.notes ? ` · ${item.notes}` : ""}
                        </span>
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
            <div className="mt-4 flex flex-wrap gap-2">
              <Button disabled={busy || !canImport(preview)} onClick={() => setImportConfirm(true)}>
                Importuj plany
              </Button>
              <Button
                tone="line"
                onClick={() => {
                  setPreview(null);
                  setPayload(null);
                  setFileName(null);
                }}
              >
                Anuluj
              </Button>
            </div>
          </div>
        ) : null}
      </Card>

      <Card className="rounded-[24px] p-4 sm:p-6">
        <div className="flex flex-wrap items-center gap-4">
          <div className="flex min-w-0 flex-1 items-start gap-3">
            <span aria-hidden className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-accent/40 bg-accent/15 text-accent-text shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]">
              <Icon name="send" />
            </span>
            <div className="min-w-0">
              <h2 className="text-lg font-extrabold tracking-[-0.01em]">Eksport dziennika (CSV)</h2>
              <p className="mt-1 text-sm leading-relaxed text-mute">
                Wszystkie serie zawodnika z wybranego zakresu dat. Plik otwiera się w Excelu
                (separator średnik).
              </p>
            </div>
          </div>
          <Button onClick={() => setExportOpen(true)}>
            <Icon name="send" />
            Eksportuj dziennik
          </Button>
        </div>
      </Card>

      <Modal
        open={importConfirm && preview != null}
        onClose={() => { if (!busy) setImportConfirm(false); }}
        icon="archive"
        title="Zaimportować plany?"
        hint={fileName ? `Plik: ${fileName}` : undefined}
      >
        {preview ? (
          <div className="grid gap-4">
            <p className="text-sm leading-relaxed text-mute">
              Zapiszesz <strong className="text-paper">{preview.plans.length}</strong> {" "}
              {preview.plans.length === 1 ? "plan" : "planów"} ({preview.valid_rows} wierszy): {" "}
              {preview.plans.map((plan) => plan.name).join(", ")}. Import zapisuje się
              transakcyjnie — wszystko albo nic. Plany znajdziesz potem w Kreatorze planów.
            </p>
            {error ? <Banner kind="error">{error}</Banner> : null}
            <div className="flex flex-wrap gap-2">
              <Button disabled={busy || !canImport(preview)} onClick={() => void runImport()}>
                {busy ? "Importuję…" : "Tak, importuj plany"}
              </Button>
              <Button tone="line" disabled={busy} onClick={() => setImportConfirm(false)}>
                Anuluj
              </Button>
            </div>
          </div>
        ) : null}
      </Modal>

      <Modal
        open={exportOpen}
        onClose={() => { if (!exporting) setExportOpen(false); }}
        icon="send"
        title="Eksport dziennika (CSV)"
        hint="Data, ćwiczenie, seria, powtórzenia, ciężar, RPE, pominięta/udana, samopoczucie i uwagi."
      >
        <form
          className="grid gap-4"
          onSubmit={(event) => {
            event.preventDefault();
            void runExport();
          }}
        >
        <div className="grid gap-3">
          <Field label="Zawodnik">
            <select
              className={fieldClass}
              value={athleteId}
              onChange={(event) => setAthleteId(event.target.value)}
            >
              {athletes.length === 0 ? <option value="">Brak zawodników</option> : null}
              {athletes.map((athlete) => (
                <option key={athlete.user_id} value={athlete.user_id}>
                  {athlete.display_name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Od (opcjonalnie)">
            <input
              type="date"
              className={fieldClass}
              value={from}
              onChange={(event) => setFrom(event.target.value)}
            />
          </Field>
          <Field label="Do">
            <input
              type="date"
              className={fieldClass}
              value={to}
              onChange={(event) => setTo(event.target.value)}
            />
          </Field>
        </div>
          {error ? <Banner kind="error">{error}</Banner> : null}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={exporting || !athleteId}>
              {exporting ? "Przygotowuję plik…" : "Eksportuj dziennik CSV"}
            </Button>
            <Button tone="line" disabled={exporting} onClick={() => setExportOpen(false)}>
              Anuluj
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
