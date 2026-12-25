"use client";

import { useEffect, useState } from "react";
import { Banner, Button, Card, Field, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";

type SystemStatus = {
  version: string;
  environment: string;
  uptime_seconds: number;
  fcm_configured: boolean;
  backup_report_configured: boolean;
  monitor_configured: boolean;
  open_crashes: number;
  backups: {
    status: string;
    destination: string;
    object_key: string;
    size_bytes: number;
    detail: string;
    created_at: string;
  }[];
};

type CrashRow = {
  id: string;
  app: string;
  app_version: string;
  version_code: number;
  platform: string;
  message: string;
  stack: string;
  occurrences: number;
  resolved: boolean;
  last_seen_at: string;
};

type LogRow = {
  id: string;
  level: string;
  target: string;
  message: string;
  created_at: string;
};

function formatUptime(seconds: number) {
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days} d ${hours} h`;
  if (hours > 0) return `${hours} h ${minutes} min`;
  return `${minutes} min`;
}

function formatWhen(iso: string) {
  return new Date(iso).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" });
}

/** Status platformy: uptime, backupy, crashe i logi backendu. */
export function PlatformPanel() {
  const [system, setSystem] = useState<SystemStatus | null>(null);
  const [crashes, setCrashes] = useState<CrashRow[] | null>(null);
  const [logs, setLogs] = useState<LogRow[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [logLevel, setLogLevel] = useState("");
  const [logQuery, setLogQuery] = useState("");
  const [crashState, setCrashState] = useState("open");
  const [crashQuery, setCrashQuery] = useState("");

  async function load() {
    try {
      const [sys, crashData, logData] = await Promise.all([
        api<SystemStatus>("/admin/system"),
        api<{ crashes: CrashRow[] }>("/admin/crashes?limit=50"),
        api<{ logs: LogRow[] }>("/admin/logs?limit=100"),
      ]);
      setSystem(sys);
      setCrashes(crashData.crashes);
      setLogs(logData.logs);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  useEffect(() => {
    let live = true;
    Promise.all([
      api<SystemStatus>("/admin/system"),
      api<{ crashes: CrashRow[] }>("/admin/crashes?limit=50"),
      api<{ logs: LogRow[] }>("/admin/logs?limit=100"),
    ])
      .then(([sys, crashData, logData]) => {
        if (!live) return;
        setSystem(sys);
        setCrashes(crashData.crashes);
        setLogs(logData.logs);
      })
      .catch((err: unknown) => {
        if (live) setError(err instanceof Error ? err.message : t.error);
      });
    return () => {
      live = false;
    };
  }, []);

  async function toggleCrash(crash: CrashRow) {
    await api(`/admin/crashes/${crash.id}`, {
      method: "PATCH",
      body: JSON.stringify({ resolved: !crash.resolved }),
    }).catch(() => undefined);
    await load();
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!system) return <Pending />;
  const lastBackup = system.backups[0];
  const visibleCrashes = (crashes ?? []).filter((crash) =>
    (crashState === "all" || (crashState === "open" ? !crash.resolved : crash.resolved)) &&
    (!crashQuery || `${crash.app} ${crash.app_version} ${crash.message} ${crash.platform}`.toLowerCase().includes(crashQuery.toLowerCase())));
  const visibleLogs = (logs ?? []).filter((log) =>
    (!logLevel || log.level === logLevel) &&
    (!logQuery || `${log.target} ${log.message}`.toLowerCase().includes(logQuery.toLowerCase())));
  return (
    <>
      <Card>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <h2 className="text-lg font-extrabold">Platforma</h2>
          <Button tone="ghost" onClick={() => void load()}>
            Odśwież
          </Button>
        </div>
        <dl className="mt-3 grid gap-2 text-sm sm:grid-cols-2">
          <div>Wersja backendu: <strong>{system.version}</strong> ({system.environment})</div>
          <div>Uptime: <strong>{formatUptime(system.uptime_seconds)}</strong></div>
          <div>Push Android (FCM): <strong>{system.fcm_configured ? "włączony" : "wyłączony"}</strong></div>
          <div>
            Backup:{" "}
            <strong>
              {!system.backup_report_configured
                ? "raportowanie wyłączone (BACKUP_REPORT_TOKEN)"
                : lastBackup
                  ? `${lastBackup.status === "ok" ? "ostatni udany" : "ostatni NIEUDANY"} ${formatWhen(lastBackup.created_at)}`
                  : "brak raportów ze skryptu backupu"}
            </strong>
          </div>
          <div>Monitoring zewnętrzny: <strong>{system.monitor_configured ? "skonfigurowany" : "nieskonfigurowany (MONITOR_TOKEN)"}</strong></div>
          <div>Otwarte crashe: <strong>{system.open_crashes}</strong></div>
        </dl>
        {system.backups.length > 0 ? (
          <ul className="mt-3 grid gap-1 text-xs text-mute">
            {system.backups.slice(0, 5).map((backup, index) => (
              <li key={`${backup.created_at}-${index}`}>
                {formatWhen(backup.created_at)} · {backup.status === "ok" ? "OK" : "BŁĄD"} ·{" "}
                {backup.object_key || backup.detail || backup.destination}
                {backup.size_bytes > 0 ? ` · ${(backup.size_bytes / 1024 / 1024).toFixed(1)} MB` : ""}
              </li>
            ))}
          </ul>
        ) : null}
      </Card>

      <Card>
        <h2 className="text-lg font-extrabold">Błędy aplikacji (crash reporting)</h2>
        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <Field label="Stan"><select className={fieldClass} value={crashState} onChange={(e) => setCrashState(e.target.value)}><option value="open">Otwarte</option><option value="resolved">Rozwiązane</option><option value="all">Wszystkie</option></select></Field>
          <Field label="Szukaj"><input className={fieldClass} value={crashQuery} onChange={(e) => setCrashQuery(e.target.value)} placeholder="apka, wersja, komunikat…" /></Field>
        </div>
        {visibleCrashes.length === 0 ? (
          <p className="mt-2 text-sm text-mute">Brak zgłoszonych błędów. Aplikacje wysyłają raport automatycznie po awarii.</p>
        ) : null}
        <div className="mt-3 grid gap-3">
          {visibleCrashes.map((crash) => (
            <article key={crash.id} className="rounded-xl border border-line p-3">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <p className="min-w-0 text-sm font-bold break-words">
                  {crash.app === "trainer" ? "Trener" : crash.app === "web" ? "Web" : "Zawodnik"}{" "}
                  {crash.app_version} (kod {crash.version_code}) · {crash.message}
                </p>
                <Button tone="line" onClick={() => void toggleCrash(crash)}>
                  {crash.resolved ? "Otwórz ponownie" : "Oznacz jako rozwiązany"}
                </Button>
              </div>
              <p className="mt-1 text-xs text-mute">
                {crash.occurrences}× · ostatnio {formatWhen(crash.last_seen_at)}
                {crash.platform ? ` · ${crash.platform}` : ""}
                {crash.resolved ? " · rozwiązany" : ""}
              </p>
              {crash.stack ? (
                <details className="mt-2">
                  <summary className="cursor-pointer text-xs font-semibold text-accent-text">Stack trace</summary>
                  <pre className="mt-2 max-h-64 overflow-auto rounded-lg bg-black/30 p-3 text-[11px] whitespace-pre-wrap break-words">
                    {crash.stack}
                  </pre>
                </details>
              ) : null}
            </article>
          ))}
        </div>
      </Card>

      <Card>
        <h2 className="text-lg font-extrabold">Logi backendu</h2>
        <p className="mt-1 text-sm text-mute">Starty, błędy API, backupy, crashe i alerty uptime (30 dni).</p>
        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <Field label="Poziom"><select className={fieldClass} value={logLevel} onChange={(e) => setLogLevel(e.target.value)}><option value="">Wszystkie</option><option value="error">Błędy</option><option value="warn">Ostrzeżenia</option><option value="info">Info</option></select></Field>
          <Field label="Szukaj"><input className={fieldClass} value={logQuery} onChange={(e) => setLogQuery(e.target.value)} placeholder="target, treść…" /></Field>
        </div>
        <ul className="mt-3 grid max-h-96 gap-1 overflow-auto text-xs">
          {visibleLogs.map((log) => (
            <li key={log.id} className="flex flex-wrap gap-x-2">
              <span className="text-faint">{formatWhen(log.created_at)}</span>
              <span className={log.level === "error" ? "font-bold text-danger" : log.level === "warn" ? "font-bold" : "text-mute"}>
                {log.level.toUpperCase()}
              </span>
              <span className="text-mute">[{log.target}]</span>
              <span className="min-w-0 break-words">{log.message}</span>
            </li>
          ))}
        </ul>
        {visibleLogs.length === 0 ? <p className="mt-2 text-sm text-mute">Brak wpisów dla filtrów.</p> : null}
      </Card>
    </>
  );
}
