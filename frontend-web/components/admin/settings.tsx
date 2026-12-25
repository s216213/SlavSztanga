"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Card, Field, Icon, PageTitle, Pending, Switch, VersionTag, fieldClass } from "@/components/ui";
import { api, apiDownload, saveBlob } from "@/lib/api";
import { t, visibilities } from "@/lib/i18n/pl";

const visibilityHints: Record<string, string> = {
  today_only: "Zawodnik widzi wyłącznie plan na dziś.",
  today_and_tomorrow_after_18: "Jutrzejszy plan pojawia się od 18:00.",
  full_week: "Cały tydzień jest widoczny od razu.",
};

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

  const start = String(values.training_start ?? "15:00");
  const end = String(values.training_end ?? "18:00");
  const visibility = String(values.default_plan_visibility ?? "today_and_tomorrow_after_18");
  const reminderOn = Boolean(values.reminder_enabled);
  const reminderTime = `${String(values.reminder_hour ?? 20).padStart(2, "0")}:${String(values.reminder_minute ?? 0).padStart(2, "0")}`;

  return (
    <div className="flex flex-col">
      <PageTitle
        title={t.settings}
        hint="Nazwy klubu, okno treningu i to, kiedy zawodnik widzi plan."
        action={
          <div className="flex flex-wrap gap-2">
            <Button tone="line" onClick={() => void download()}>
              {t.export}
            </Button>
            <Button type="submit" form="platform-settings">
              {t.save}
            </Button>
          </div>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <span className="inline-flex min-h-8 items-center rounded-full border border-line bg-card px-3 text-xs font-semibold text-mute">
          <VersionTag />
        </span>
        <span className="inline-flex min-h-8 items-center rounded-full border border-line bg-card px-3 text-xs font-semibold text-mute">
          Trening {start}–{end}
        </span>
        <span className="inline-flex min-h-8 items-center rounded-full border border-accent/30 bg-accent/10 px-3 text-xs font-semibold text-accent-text">
          {visibilities[visibility] ?? visibility}
        </span>
      </div>

      {info ? <Banner kind="ok">{info}</Banner> : null}

      <form id="platform-settings" onSubmit={save} className="mb-4 grid items-start gap-4 lg:grid-cols-[minmax(0,1.35fr)_minmax(280px,0.85fr)]">
        <div className="grid gap-4">
          <Card className="relative overflow-hidden">
            <span aria-hidden className="absolute inset-y-0 left-0 w-1 bg-accent" />
            <div className="mb-5 flex items-start gap-3 pl-2">
              <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl bg-accent text-on-accent">
                <Icon name="admin" />
              </span>
              <div>
                <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Platforma</p>
                <h2 className="text-lg font-extrabold tracking-[-0.02em]">Tożsamość klubu</h2>
                <p className="mt-1 text-sm text-mute">Te nazwy widać w panelu i na stronie logowania.</p>
              </div>
            </div>
            <div className="grid gap-4 pl-2 sm:grid-cols-2">
              <Field label="Nazwa platformy">
                <input className={fieldClass} value={String(values.platform_name ?? "")} onChange={(e) => setValues({ ...values, platform_name: e.target.value })} />
              </Field>
              <Field label="Nazwa klubu">
                <input className={fieldClass} value={String(values.club_name ?? "")} onChange={(e) => setValues({ ...values, club_name: e.target.value })} />
              </Field>
              <div className="sm:col-span-2">
                <Field label="Adres strony klubu">
                  <input className={fieldClass} value={String(values.club_url ?? "")} onChange={(e) => setValues({ ...values, club_url: e.target.value })} />
                </Field>
              </div>
            </div>
          </Card>

          <Card>
            <div className="mb-5 flex items-start gap-3">
              <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-line bg-raised text-paper">
                <Icon name="today" />
              </span>
              <div>
                <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Trening</p>
                <h2 className="text-lg font-extrabold tracking-[-0.02em]">Okno zajęć</h2>
                <p className="mt-1 text-sm text-mute">Godziny startu i końca, według których liczy się dzień treningowy.</p>
              </div>
            </div>
            <div className="mb-5 rounded-2xl border border-line bg-ink px-4 py-4">
              <div className="flex items-end justify-between gap-3">
                <div>
                  <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Start</p>
                  <p className="text-[28px] leading-none font-black tracking-[-0.03em]">{start}</p>
                </div>
                <div className="mb-2 h-1.5 flex-1 rounded-full bg-line">
                  <div className="h-full w-full rounded-full bg-accent" />
                </div>
                <div className="text-right">
                  <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Koniec</p>
                  <p className="text-[28px] leading-none font-black tracking-[-0.03em]">{end}</p>
                </div>
              </div>
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Początek treningu">
                <input className={fieldClass} type="time" value={start} onChange={(e) => setValues({ ...values, training_start: e.target.value })} />
              </Field>
              <Field label="Koniec treningu">
                <input className={fieldClass} type="time" value={end} onChange={(e) => setValues({ ...values, training_end: e.target.value })} />
              </Field>
            </div>
          </Card>
        </div>

        <div className="grid gap-4">
          <Card>
            <div className="mb-4 flex items-start gap-3">
              <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-line bg-raised text-paper">
                <Icon name="eye" />
              </span>
              <div>
                <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Zawodnik</p>
                <h2 className="text-lg font-extrabold tracking-[-0.02em]">{t.visibility}</h2>
                <p className="mt-1 text-sm text-mute">Domyślny zakres planu dla nowych kont.</p>
              </div>
            </div>
            <div className="grid gap-2" role="radiogroup" aria-label={t.visibility}>
              {Object.entries(visibilities).map(([key, label]) => {
                const active = visibility === key;
                return (
                  <button
                    key={key}
                    type="button"
                    role="radio"
                    aria-checked={active}
                    onClick={() => setValues({ ...values, default_plan_visibility: key })}
                    className={`rounded-2xl border px-4 py-3 text-left transition-colors ${
                      active
                        ? "border-accent bg-accent/10 shadow-[0_10px_28px_-18px_rgba(212,245,66,0.9)]"
                        : "border-line bg-ink hover:border-accent/40"
                    }`}
                  >
                    <span className="flex items-center justify-between gap-3">
                      <span className="text-sm font-bold text-paper">{label}</span>
                      <span className={`h-2.5 w-2.5 rounded-full ${active ? "bg-accent" : "bg-line"}`} />
                    </span>
                    <span className="mt-1 block text-xs text-mute">{visibilityHints[key]}</span>
                  </button>
                );
              })}
            </div>
          </Card>

          <Card>
            <div className="mb-4 flex items-start gap-3">
              <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-line bg-raised text-paper">
                <Icon name="bell" />
              </span>
              <div>
                <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Powiadomienia</p>
                <h2 className="text-lg font-extrabold tracking-[-0.02em]">Przypomnienia</h2>
                <p className="mt-1 text-sm text-mute">Wieczorny sygnał, gdy trening nie został zapisany.</p>
              </div>
            </div>
            <div className="grid gap-4">
              <Switch
                checked={reminderOn}
                onChange={(checked) => setValues({ ...values, reminder_enabled: checked })}
                label={t.reminder}
                hint={reminderOn ? `Wysyłka o ${reminderTime}.` : "Przypomnienia są wyłączone."}
              />
              <Field label="Godzina przypomnienia">
                <input
                  className={fieldClass}
                  type="time"
                  value={reminderTime}
                  onChange={(e) => {
                    const [hour, minute] = e.target.value.split(":");
                    setValues({ ...values, reminder_hour: Number(hour), reminder_minute: Number(minute) });
                  }}
                />
              </Field>
            </div>
          </Card>
        </div>
      </form>

      <ImportCatalog />
    </div>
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
    <Card>
      <form onSubmit={send} className="grid gap-5 lg:grid-cols-[minmax(0,0.9fr)_minmax(0,1.1fr)] lg:items-start">
        <div>
          <div className="mb-4 flex items-start gap-3">
            <span className="grid h-11 w-11 shrink-0 place-items-center rounded-2xl border border-line bg-raised text-paper">
              <Icon name="dictionary" />
            </span>
            <div>
              <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">Słownik</p>
              <h2 className="text-lg font-extrabold tracking-[-0.02em]">Import CSV</h2>
              <p className="mt-1 text-sm text-mute">
                Każdy wiersz: nazwa, kategoria, bój. Istniejące nazwy zostają bez zmian.
              </p>
            </div>
          </div>
          {error ? <Banner kind="error">{error}</Banner> : null}
          {info ? <div className="mb-3"><Banner kind="ok">{info}</Banner></div> : null}
          <Field label="Opis importu">
            <input className={fieldClass} value={description} onChange={(e) => setDescription(e.target.value)} />
          </Field>
          <div className="mt-4">
            <Button type="submit">Importuj</Button>
          </div>
        </div>
        <Field label="CSV" hint="Przykład: Ciągi rwaniowe,rwanie,snatch">
          <textarea
            className={`${fieldClass} min-h-40 py-3 font-mono text-[13px]`}
            value={csv}
            onChange={(e) => setCsv(e.target.value)}
            placeholder={"nazwa,kategoria,boj\nCiągi rwaniowe,rwanie,snatch"}
          />
        </Field>
      </form>
    </Card>
  );
}
