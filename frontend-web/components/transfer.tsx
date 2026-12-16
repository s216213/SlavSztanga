"use client";

/**
 * Import planów z Excela/CSV i eksport dziennika (propozycja 12, web).
 * Plik jest walidowany na serwerze: najpierw podgląd z błędami per
 * wiersz po polsku, dopiero potem zapis (transakcyjnie, wszystko albo nic).
 */

import { ChangeEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, Field, PageTitle, fieldClass } from "@/components/ui";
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
    <div className="grid gap-4">
      <PageTitle
        title="Import i eksport"
        hint="Plany z Excela albo CSV z podglądem przed zapisem oraz eksport dziennika zawodnika do CSV."
      />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {done ? (
        <Banner kind="ok">
          Zaimportowano {done.imported_plans}{" "}
          {done.imported_plans === 1 ? "plan" : "planów"} ({done.imported_rows} wierszy):{" "}
          {done.created.map((plan) => `${plan.name} (${plan.item_count} ćw.)`).join(", ")}. Plany
          znajdziesz w Kreatorze planów.
        </Banner>
      ) : null}

      <Card>
        <h2 className="text-lg font-extrabold tracking-[-0.01em]">Import planów (CSV / XLSX)</h2>
        <p className="mt-1 text-sm text-mute">
          Pierwszy wiersz to nagłówki:{" "}
          <code className="rounded bg-raised px-1.5 py-0.5 text-[13px]">
            plan;ćwiczenie;serie;powtórzenia;obciążenie;typ;procent_z;przerwa_s;uwagi
          </code>
          . Typ to <strong>kg</strong> albo <strong>procent</strong>; dla procentu kolumna{" "}
          <strong>procent_z</strong> wskazuje rekord (rwanie, podrzut, przysiad tylny, przysiad
          przedni, martwy ciąg) — pusta oznacza rekord przypisany do ćwiczenia. Ćwiczenia muszą
          istnieć w Słowniku ćwiczeń. Nic nie zapisuje się przed podglądem.
        </p>
        <div className="mt-4 flex flex-wrap items-center gap-2">
          <label className="inline-flex min-h-11 cursor-pointer items-center justify-center rounded-xl bg-accent px-4 text-sm font-semibold text-on-accent transition-all duration-150 hover:-translate-y-px">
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
                <ul className="mt-2 grid gap-1 text-sm">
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
                <div key={plan.name} className="rounded-xl border border-line bg-ink/40 p-3">
                  <p className="font-bold">
                    {plan.name}{" "}
                    <span className="text-sm font-medium text-mute">
                      ({plan.items.length} {plan.items.length === 1 ? "ćwiczenie" : "ćwiczeń"})
                    </span>
                  </p>
                  <ul className="mt-2 grid gap-1 text-sm">
                    {plan.items.map((item, index) => (
                      <li key={index} className="flex flex-wrap items-baseline gap-x-2">
                        <span className="font-semibold">{item.exercise_name}</span>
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
              <Button disabled={busy || !canImport(preview)} onClick={() => void runImport()}>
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

      <Card>
        <h2 className="text-lg font-extrabold tracking-[-0.01em]">Eksport dziennika (CSV)</h2>
        <p className="mt-1 text-sm text-mute">
          Wszystkie serie zawodnika z wybranego zakresu dat: data, ćwiczenie, seria, powtórzenia,
          ciężar, RPE, pominięta/udana, samopoczucie i uwagi. Plik otwiera się w Excelu (separator
          średnik).
        </p>
        <div className="mt-4 grid gap-3 sm:grid-cols-3">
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
        <div className="mt-4">
          <Button disabled={exporting || !athleteId} onClick={() => void runExport()}>
            {exporting ? "Przygotowuję plik…" : "Eksportuj dziennik CSV"}
          </Button>
        </div>
      </Card>
    </div>
  );
}
