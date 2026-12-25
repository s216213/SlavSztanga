"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Field, PageTitle, Pending, VersionTag, fieldClass } from "@/components/ui";
import { api, apiDownload, saveBlob } from "@/lib/api";
import { t, visibilities } from "@/lib/i18n/pl";

export function SettingsScreen() {
  const feedback = useFeedback();
  const [values, setValues] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  useEffect(() => {
    api<Record<string, unknown>>("/admin/settings")
      .then(setValues)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function save(event: FormEvent) {
    event.preventDefault();
    if (!values) return;
    try {
      const next = await api<Record<string, unknown>>("/admin/settings", {
        method: "PATCH",
        body: JSON.stringify({ values }),
      });
      setValues(next);
      setInfo(t.saved);
      feedback.toast(t.saved);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function download() {
    try {
      // Wspólny klient pobierania: refresh przy 401 i błąd zamiast
      // zapisywania blobu błędu HTTP jako pliku eksportu.
      const { blob } = await apiDownload("/admin/export");
      saveBlob("slavsztanga-export.json", blob);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Nie udało się pobrać eksportu.");
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!values) return <Pending />;
  return (
    <>
    <form onSubmit={save} className="flex max-w-xl flex-col gap-4">
      <PageTitle title={t.settings} hint="Eksport zawiera konta, słownik i liczbę wpisów. Hasła nie są w pliku." />
      <p className="text-sm text-mute">Wersja platformy: <VersionTag /></p>
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label="Nazwa platformy">
        <input className={fieldClass} value={String(values.platform_name ?? "")} onChange={(e) => setValues({ ...values, platform_name: e.target.value })} />
      </Field>
      <Field label="Nazwa klubu">
        <input className={fieldClass} value={String(values.club_name ?? "")} onChange={(e) => setValues({ ...values, club_name: e.target.value })} />
      </Field>
      <Field label="Adres strony klubu">
        <input className={fieldClass} value={String(values.club_url ?? "")} onChange={(e) => setValues({ ...values, club_url: e.target.value })} />
      </Field>
      <Field label="Początek treningu">
        <input className={fieldClass} type="time" value={String(values.training_start ?? "15:00")} onChange={(e) => setValues({ ...values, training_start: e.target.value })} />
      </Field>
      <Field label="Koniec treningu">
        <input className={fieldClass} type="time" value={String(values.training_end ?? "18:00")} onChange={(e) => setValues({ ...values, training_end: e.target.value })} />
      </Field>
      <Field label={t.visibility}>
        <select className={fieldClass} value={String(values.default_plan_visibility ?? "today_and_tomorrow_after_18")} onChange={(e) => setValues({ ...values, default_plan_visibility: e.target.value })}>
          {Object.entries(visibilities).map(([key, label]) => (
            <option key={key} value={key}>{label}</option>
          ))}
        </select>
      </Field>
      <label className="flex min-h-11 items-center gap-2">
        <input
          type="checkbox"
          checked={Boolean(values.reminder_enabled)}
          onChange={(e) => setValues({ ...values, reminder_enabled: e.target.checked })}
        />
        {t.reminder}
      </label>
      <Field label="Godzina przypomnienia">
        <input className={fieldClass} type="time" value={`${String(values.reminder_hour ?? 20).padStart(2, "0")}:${String(values.reminder_minute ?? 0).padStart(2, "0")}`} onChange={(e) => {
          const [hour, minute] = e.target.value.split(":");
          setValues({ ...values, reminder_hour: Number(hour), reminder_minute: Number(minute) });
        }} />
      </Field>
      <div className="flex gap-3">
        <Button type="submit">{t.save}</Button>
        <Button tone="line" onClick={() => void download()}>
          {t.export}
        </Button>
      </div>
    </form>
    <ImportCatalog />
    </>
  );
}

function ImportCatalog() {
  const [csv, setCsv] = useState("");
  const [description, setDescription] = useState("Import słownika ćwiczeń");
  const [info, setInfo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setInfo(null);
    try {
      const result = await api<{ imported: number; description: string }>("/admin/import", {
        method: "POST",
        body: JSON.stringify({ csv, description }),
      });
      setInfo(`Dodano ${result.imported}. ${result.description}`);
      setCsv("");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <form onSubmit={send} className="mt-6 flex max-w-xl flex-col gap-3">
      <h2 className="text-lg font-extrabold">Import CSV</h2>
      <p className="text-sm text-mute">
        Każdy wiersz: nazwa,kategoria,boj. Kategorie to klucze słownika, na przykład rwanie albo akcesoria. Boj może być pusty. Istniejące nazwy zostają.
      </p>
      {error ? <Banner kind="error">{error}</Banner> : null}
      {info ? <Banner kind="ok">{info}</Banner> : null}
      <Field label="Opis importu">
        <input className={fieldClass} value={description} onChange={(e) => setDescription(e.target.value)} />
      </Field>
      <Field label="CSV">
        <textarea className={`${fieldClass} min-h-28 py-3`} value={csv} onChange={(e) => setCsv(e.target.value)} placeholder={"nazwa,kategoria,boj\nCiągi rwaniowe,rwanie,snatch"} />
      </Field>
      <Button type="submit">Importuj</Button>
    </form>
  );
}
