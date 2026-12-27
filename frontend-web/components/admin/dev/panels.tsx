"use client";

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { PremiumDatePicker } from "@/components/date-picker";
import { Badge, Banner, Button, Card, Empty, Field, Pending, fieldClass } from "@/components/ui";
import { api, apiDownload, saveBlob } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import type { User } from "@/lib/types";

type Obj = Record<string, unknown>;
const asObj = (v: unknown): Obj => (v && typeof v === "object" && !Array.isArray(v) ? (v as Obj) : {});
const asList = (v: unknown, keys: string[]): Obj[] => {
  if (Array.isArray(v)) return v.map(asObj);
  const o = asObj(v);
  for (const k of keys) if (Array.isArray(o[k])) return (o[k] as unknown[]).map(asObj);
  return [];
};
const text = (v: unknown) => (v == null ? "" : String(v));

/** Maskuje wartości sekretów — inspekcja pokazuje tylko istnienie/liczbę tokenów. */
export function sanitize(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(sanitize);
  if (value && typeof value === "object") {
    return Object.fromEntries(Object.entries(value as Obj).map(([key, v]) => [
      key,
      /token|secret|password|hash|private|credential/i.test(key) && typeof v === "string" ? "••• (ukryte)" : sanitize(v),
    ]));
  }
  return value;
}

function ResultModal({ title, result, onClose }: { title: string; result: unknown; onClose: () => void }) {
  return (
    <Modal open={result !== undefined} onClose={onClose} title={title} icon="dev" wide>
      <pre className="max-h-[60dvh] overflow-auto rounded-2xl bg-ink p-4 text-xs whitespace-pre-wrap break-words">
        {typeof result === "string" ? result : JSON.stringify(sanitize(result), null, 2)}
      </pre>
      <Button className="mt-4" onClick={onClose}>Zamknij</Button>
    </Modal>
  );
}

const TASKS = [
  { id: "auto-absence", label: "Automatyczne nieobecności", hint: "Przelicz nieobecności z harmonogramu." },
  { id: "archive-purge", label: "Archiwum", hint: "Porządki archiwum / czyszczenie po 30 dniach." },
  { id: "weekly-summary", label: "Podsumowanie tygodnia", hint: "Wygeneruj podsumowanie dla trenerów." },
  { id: "weigh-in-reminders", label: "Przypomnienia o ważeniu", hint: "Tick checkpointów 14/7/1 dzień." },
  { id: "backup", label: "Backup", hint: "Uruchom / zgłoś backup bazy." },
] as const;

export function TasksPanel() {
  const [busy, setBusy] = useState<string | null>(null);
  const [result, setResult] = useState<unknown>(undefined);
  const [title, setTitle] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [simDate, setSimDate] = useState("");
  const [simInfo, setSimInfo] = useState<string | null>(null);

  async function run(task: (typeof TASKS)[number]) {
    setBusy(task.id); setError(null);
    try {
      const data = await api(`/admin/dev/jobs/${task.id}`, { method: "POST", body: "{}" });
      setTitle(task.label); setResult(data ?? "Zadanie uruchomione.");
    } catch (err) { setError(err instanceof Error ? err.message : t.error); }
    finally { setBusy(null); }
  }
  async function simulate(clear = false) {
    setError(null);
    try {
      const data = clear
        ? await api("/admin/dev/clock", { method: "DELETE" })
        : await api("/admin/dev/clock", { method: "PUT", body: JSON.stringify({ simulated_now: `${simDate}T08:00:00.000Z` }) });
      setSimInfo(clear ? "Symulacja daty wyłączona." : `Symulowana data: ${simDate}`);
      setTitle("Symulacja daty"); setResult(data ?? simInfo ?? "OK");
    } catch (err) { setError(err instanceof Error ? err.message : t.error); }
  }
  return (
    <div className="flex flex-col gap-4">
      {error ? <Banner kind="error">{error}</Banner> : null}
      <Card>
        <h2 className="text-lg font-extrabold">Zadania ręczne</h2>
        <p className="mt-1 text-sm text-mute">Każde zadanie pokazuje wynik z backendu.</p>
        <div className="mt-4 grid gap-2 sm:grid-cols-2">
          {TASKS.map((task) => (
            <button key={task.id} type="button" disabled={busy != null} onClick={() => void run(task)} className="min-h-14 rounded-2xl border border-line px-4 py-3 text-left transition hover:border-[var(--line-strong)] disabled:opacity-50">
              <span className="block font-semibold">{busy === task.id ? "Uruchamianie…" : task.label}</span>
              <span className="block text-xs text-mute">{task.hint}</span>
            </button>
          ))}
        </div>
      </Card>
      <Card>
        <h2 className="text-lg font-extrabold">Symulacja daty</h2>
        <p className="mt-1 text-sm text-mute">Backend liczy „dziś” jak wskazaną datę (testy planów, nieobecności, checkpointów).</p>
        {simInfo ? <p className="mt-2 text-sm font-semibold text-accent-text">{simInfo}</p> : null}
        <div className="mt-4 flex flex-wrap items-end gap-3">
          <div className="w-52"><Field label="Data symulacji"><PremiumDatePicker value={simDate} onChange={setSimDate} /></Field></div>
          <Button disabled={!simDate} onClick={() => void simulate()}>Ustaw symulację</Button>
          <Button tone="line" onClick={() => void simulate(true)}>Wyłącz</Button>
        </div>
      </Card>
      <ResultModal title={title} result={result} onClose={() => setResult(undefined)} />
    </div>
  );
}

export function NotificationsPanel() {
  const [users, setUsers] = useState<User[]>([]);
  const [userId, setUserId] = useState("");
  const [rows, setRows] = useState<Obj[] | null>(null);
  const [muted, setMuted] = useState<string[]>([]);
  const [hiddenNames, setHiddenNames] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ users: User[] }>("/admin/users?limit=100").then((d) => { setUsers(d.users); setUserId(d.users[0]?.id ?? ""); }).catch(() => setUsers([]));
    api<{ mutes: { athlete_id: string }[]; hidden_accounts: { id: string; display_name: string }[] }>("/admin/dev/mutes")
      .then((d) => { setMuted(d.mutes.map((m) => m.athlete_id)); setHiddenNames(d.hidden_accounts.map((h) => h.display_name)); })
      .catch(() => { setMuted([]); setHiddenNames([]); });
  }, []);
  async function preview() {
    setError(null); setRows(null);
    try {
      const data = await api(`/admin/dev/notifications?user_id=${userId}&limit=100`);
      setRows(asList(data, ["notifications", "items"]));
    } catch (err) { setError(err instanceof Error ? err.message : t.error); setRows([]); }
  }
  const hidden = users.filter((u) => u.hidden);
  return (
    <Card>
      <h2 className="text-lg font-extrabold">Powiadomienia, wyciszenia, ukryte konta</h2>
      {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
      <div className="mt-4 flex flex-wrap items-end gap-3">
        <div className="min-w-64 flex-1">
          <Field label="Konto">
            <select className={fieldClass} value={userId} onChange={(e) => setUserId(e.target.value)}>
              {users.map((u) => <option key={u.id} value={u.id}>{u.display_name} ({u.login}) · {u.role}{u.hidden ? " · ukryte" : ""}</option>)}
            </select>
          </Field>
        </div>
        <Button disabled={!userId} onClick={() => void preview()}>Podgląd powiadomień</Button>
      </div>
      <div className="mt-4 flex flex-wrap gap-2 text-sm">
        <Badge tone="warn">Wyciszeni zawodnicy: {muted.length}</Badge>
        <Badge tone="neutral">Ukryte konta: {hiddenNames.length || hidden.length}</Badge>
        {(hiddenNames.length ? hiddenNames : hidden.map((u) => u.display_name)).map((name) => <Badge key={name}>{name}</Badge>)}
      </div>
      {rows ? (rows.length === 0 ? <Empty className="mt-4" title="Brak powiadomień" text="To konto nie ma powiadomień w podglądzie." /> : (
        <ul className="mt-4 grid max-h-96 gap-2 overflow-auto">
          {rows.map((row, i) => (
            <li key={text(row.id) || i} className="rounded-2xl border border-line px-4 py-3 text-sm">
              <span className="font-semibold">{text(row.title) || text(row.kind) || "Powiadomienie"}</span>
              <span className="ml-2 text-faint">{text(row.audience)} {text(row.created_at).slice(0, 16).replace("T", " ")}{row.read_at ? " · przeczytane" : " · nowe"}</span>
              {row.body ? <span className="block text-mute">{text(row.body)}</span> : null}
            </li>
          ))}
        </ul>
      )) : null}
    </Card>
  );
}

export function AccountPanel() {
  const [users, setUsers] = useState<User[] | null>(null);
  const [userId, setUserId] = useState("");
  const [result, setResult] = useState<unknown>(undefined);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    api<{ users: User[] }>("/admin/users?limit=100")
      .then((d) => { setUsers(d.users); setUserId(d.users[0]?.id ?? ""); })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  async function inspect() {
    setError(null);
    try {
      const data = await api(`/admin/dev/accounts/${userId}`);
      setResult(data);
    } catch (err) { setError(err instanceof Error ? err.message : t.error); }
  }
  if (!users && !error) return <Pending />;
  return (
    <Card>
      <h2 className="text-lg font-extrabold">Inspekcja konta</h2>
      <p className="mt-1 text-sm text-mute">Sesje, urządzenia i tokeny — bez wartości sekretów (maskowane w podglądzie).</p>
      {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
      <div className="mt-4 flex flex-wrap items-end gap-3">
        <div className="min-w-64 flex-1">
          <Field label="Konto">
            <select className={fieldClass} value={userId} onChange={(e) => setUserId(e.target.value)}>
              {(users ?? []).map((u) => <option key={u.id} value={u.id}>{u.display_name} ({u.login}) · {u.role}</option>)}
            </select>
          </Field>
        </div>
        <Button disabled={!userId} onClick={() => void inspect()}>Inspect</Button>
      </div>
      <ResultModal title="Inspekcja konta" result={result} onClose={() => setResult(undefined)} />
    </Card>
  );
}

export function DataPanel() {
  const feedback = useFeedback();
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<unknown>(undefined);
  const [title, setTitle] = useState("");
  const [csv, setCsv] = useState("");
  const [environment, setEnvironment] = useState<string | null>(null);
  useEffect(() => {
    api<{ environment?: string }>("/admin/system").then((d) => setEnvironment(d.environment ?? null)).catch(() => setEnvironment(null));
  }, []);
  async function download() {
    try { const { blob } = await apiDownload("/admin/export"); saveBlob("slavsztanga-export.json", blob); }
    catch (err) { setError(err instanceof Error ? err.message : t.error); }
  }
  async function importCsv() {
    try {
      const data = await api("/admin/import", { method: "POST", body: JSON.stringify({ csv, description: "Import z Dev tools" }) });
      setTitle("Import"); setResult(data); setCsv("");
    } catch (err) { setError(err instanceof Error ? err.message : t.error); }
  }
  async function resetTest() {
    const staging = (environment ?? "").toLowerCase().includes("stag");
    const ok = await feedback.confirm(staging
      ? "Zresetować dane TEST na stagingu?"
      : `Środowisko to „${environment ?? "nieznane"}”, nie staging. Archiwizować tylko nazwane wpisy TEST z audytu?`);
    if (!ok) return;
    try {
      const data = await api(staging ? "/admin/dev/reset-test" : "/admin/cleanup-test", { method: "POST", body: "{}" });
      setTitle("Reset TEST"); setResult(data);
    } catch (err) { setError(err instanceof Error ? err.message : t.error); }
  }
  return (
    <Card>
      <h2 className="text-lg font-extrabold">Eksport, import, dane TEST</h2>
      <p className="mt-1 text-sm text-mute">Środowisko: <strong>{environment ?? "nieznane"}</strong>. Eksport nie zawiera haseł.</p>
      {error ? <div className="mt-3"><Banner kind="error">{error}</Banner></div> : null}
      <div className="mt-4 flex flex-wrap gap-2">
        <Button onClick={() => void download()}>Eksport JSON</Button>
        <Button tone="danger" onClick={() => void resetTest()}>Reset TEST{environment?.toLowerCase().includes("stag") ? " (staging)" : ""}</Button>
      </div>
      <div className="mt-5">
        <Field label="Import słownika (CSV: nazwa,kategoria,boj)">
          <textarea className={`${fieldClass} min-h-28 py-3`} value={csv} onChange={(e) => setCsv(e.target.value)} placeholder={"nazwa,kategoria,boj\nCiągi rwaniowe,rwanie,snatch"} />
        </Field>
        <Button className="mt-3" tone="line" disabled={!csv.trim()} onClick={() => void importCsv()}>Importuj CSV</Button>
      </div>
      <ResultModal title={title} result={result} onClose={() => setResult(undefined)} />
    </Card>
  );
}
