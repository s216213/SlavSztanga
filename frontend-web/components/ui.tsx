"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { t } from "@/lib/i18n/pl";
import { apiOrigin } from "@/lib/api";
import { APP_VERSION } from "@/lib/version";

export function Card({ children, className = "" }: { children: ReactNode; className?: string }) {
  return (
    <section className={`app-card rounded-[var(--ss-radius-lg)] border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] p-4 sm:p-5 shadow-[var(--ss-shadow-card)] ${className}`}>
      {children}
    </section>
  );
}

export function CardHead({ kicker, title, hint }: { kicker?: string; title: string; hint?: string }) {
  return (
    <header className="mb-4">
      {kicker ? <p className="text-[11px] font-bold tracking-[0.14em] text-faint uppercase">{kicker}</p> : null}
      <h2 className={`font-extrabold tracking-[-0.02em] ${kicker ? "mt-1 text-lg" : "text-lg"}`}>{title}</h2>
      {hint ? <p className="mt-1 text-sm text-mute">{hint}</p> : null}
    </header>
  );
}

/** Lista grupowana One UI: jedna powierzchnia, wiersze rozdzielone linią.
 * Karty zostają dla hero/statystyk; zwykłe listy nie są stosem kart. */
export function GroupedList({ label, children, className = "" }: { label?: string; children: ReactNode; className?: string }) {
  return (
    <section className={className}>
      {label ? <h2 className="ss-section-label">{label}</h2> : null}
      <div className="ss-group">{children}</div>
    </section>
  );
}

export function GroupRow({
  icon, title, hint, value, href, onClick, children,
}: {
  icon?: string; title: string; hint?: string; value?: ReactNode;
  href?: string; onClick?: () => void; children?: ReactNode;
}) {
  const body = (
    <>
      {icon ? <span className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-raised text-accent-text"><Icon name={icon} /></span> : null}
      <span className="min-w-0 flex-1">
        <span className="block truncate text-[15px] font-semibold text-paper">{title}</span>
        {hint ? <span className="mt-0.5 block text-sm text-mute">{hint}</span> : null}
        {children}
      </span>
      {value ? <span className="shrink-0 text-sm font-semibold text-mute">{value}</span> : null}
      {href || onClick ? <span aria-hidden className="shrink-0 text-faint"><Icon name="arrowRight" /></span> : null}
    </>
  );
  if (href) return <Link href={href} className="ss-row">{body}</Link>;
  if (onClick) return <button type="button" onClick={onClick} className="ss-row">{body}</button>;
  return <div className="ss-row">{body}</div>;
}

/** Segmentowany przełącznik M3: motyw, zakładki, metryka rankingu. */
export function Segmented<T extends string>({
  label, value, options, onChange,
}: {
  label: string; value: T;
  options: { key: T; label: string; hint?: string }[];
  onChange: (key: T) => void;
}) {
  return (
    <div role="tablist" aria-label={label} className="flex gap-1 rounded-full border border-line bg-ink p-1">
      {options.map((option) => (
        <button
          key={option.key} type="button" role="tab" aria-selected={value === option.key}
          title={option.hint} onClick={() => onChange(option.key)}
          className={`min-h-11 flex-1 rounded-full px-3 text-sm font-bold whitespace-nowrap transition-colors duration-200 ${
            value === option.key ? "bg-accent text-on-accent" : "text-mute hover:bg-raised hover:text-paper"}`}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}

export function Switch({
  checked,
  onChange,
  label,
  hint,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
  hint?: string;
}) {
  return (
    <label className="flex min-h-14 cursor-pointer items-center justify-between gap-4 rounded-2xl border border-line bg-ink px-4 py-3 transition-colors hover:border-accent/40">
      <span className="min-w-0">
        <span className="block text-sm font-semibold text-paper">{label}</span>
        {hint ? <span className="mt-0.5 block text-xs text-mute">{hint}</span> : null}
      </span>
      <span className="relative h-7 w-12 shrink-0">
        <input
          type="checkbox"
          className="switch-input peer absolute inset-0 z-10 cursor-pointer opacity-0"
          checked={checked}
          onChange={(event) => onChange(event.target.checked)}
        />
        <span className="pointer-events-none absolute inset-0 rounded-full bg-line transition-colors peer-checked:bg-accent peer-focus-visible:ring-2 peer-focus-visible:ring-[rgba(212,245,66,0.45)]" />
        <span className="pointer-events-none absolute top-0.5 left-0.5 h-6 w-6 rounded-full bg-paper shadow-[0_4px_12px_-6px_rgba(0,0,0,0.8)] transition-transform peer-checked:translate-x-5 peer-checked:bg-on-accent" />
      </span>
    </label>
  );
}

export function PageTitle({ title, hint, action }: { title: string; hint?: string; action?: ReactNode }) {
  return (
    <header className="mb-5 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl leading-tight sm:text-[30px] font-extrabold tracking-[-0.02em]">{title}</h1>
        {hint ? <p className="mt-1 text-sm text-mute">{hint}</p> : null}
      </div>
      {action}
    </header>
  );
}

export function Stat({ label, value, href, action }: { label: string; value: ReactNode; href?: string; action?: string }) {
  return (
    <Card>
      <p className="text-xs font-semibold tracking-wide text-faint uppercase">{label}</p>
      <p className="mt-2 text-[30px] leading-none font-black">{value}</p>
      {href && action ? (
        <Link href={href} className="mt-3 inline-flex min-h-11 items-center text-sm font-semibold text-accent-text">
          {action}
        </Link>
      ) : null}
    </Card>
  );
}

export function Field({
  label,
  hint,
  error,
  children,
}: {
  label: string;
  hint?: string;
  error?: string | null;
  children: ReactNode;
}) {
  return (
    <label className="flex w-full min-w-0 flex-col gap-1.5">
      <span className="text-xs font-semibold tracking-wide text-mute uppercase">{label}</span>
      {hint ? <span className="text-xs text-faint">{hint}</span> : null}
      {children}
      {error ? (
        <span role="alert" className="text-sm text-danger">
          {error}
        </span>
      ) : null}
    </label>
  );
}

export const fieldClass =
  "min-h-11 w-full min-w-0 rounded-xl border border-line bg-ink px-3 text-sm text-paper outline-none transition-[border-color,box-shadow] focus-visible:ring-2 focus-visible:ring-[rgba(212,245,66,0.45)]";

export function Banner({ kind, children }: { kind: "error" | "ok" | "warn"; children: ReactNode }) {
  const tone = {
    error: "border-danger text-paper",
    ok: "border-good text-paper",
    warn: "border-warn text-paper",
  }[kind];
  return (
    <p role={kind === "error" ? "alert" : "status"} className={`rounded-xl border bg-card px-4 py-3 text-sm ${tone}`}>
      {children}
    </p>
  );
}

const badgeTone = {
  good: "border-good/30 bg-good/15 text-good",
  warn: "border-warn/30 bg-warn/15 text-warn",
  danger: "border-danger/30 bg-danger/15 text-danger",
  info: "border-info/30 bg-info/15 text-info",
  neutral: "border-line bg-raised text-mute",
};

export function Badge({
  tone = "neutral",
  children,
}: {
  tone?: keyof typeof badgeTone;
  children: ReactNode;
}) {
  return (
    <span className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${badgeTone[tone]}`}>
      {children}
    </span>
  );
}

export function Button({
  children,
  type = "button",
  tone = "accent",
  disabled,
  onClick,
  className = "",
  form,
}: {
  children: ReactNode;
  type?: "button" | "submit";
  tone?: "accent" | "ghost" | "line" | "danger";
  disabled?: boolean;
  onClick?: () => void;
  className?: string;
  form?: string;
}) {
  const styles = {
    accent: "bg-accent text-on-accent hover:bg-[var(--accent-hover)]",
    danger: "border border-danger/30 bg-danger/15 text-danger",
    ghost: "bg-transparent text-paper",
    line: "border border-line bg-transparent text-paper",
  }[tone];
  return (
    <button
      type={type}
      form={form}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-4 text-sm font-semibold outline-none transition-all duration-150 hover:-translate-y-px active:translate-y-0 focus-visible:ring-2 focus-visible:ring-[rgba(212,245,66,0.45)] disabled:opacity-50 ${styles} ${className}`}
    >
      {children}
    </button>
  );
}

export function Empty({
  title = t.noData, text, href, action, onAction, icon = "inbox", className = "",
}: {
  title?: string; text?: string; href?: string; action?: string;
  onAction?: () => void; icon?: string; className?: string;
}) {
  return (
    <div className={`ss-empty ${className}`} role="status">
      <span className="ss-empty-icon" aria-hidden><Icon name={icon} /></span>
      <p className="text-lg font-bold tracking-[-0.01em]">{title}</p>
      {text ? <p className="mx-auto mt-1 max-w-md text-sm leading-relaxed text-mute">{text}</p> : null}
      {href && action ? (
        <Link href={href} className="mt-5 inline-flex min-h-12 items-center gap-2 rounded-full bg-accent px-5 text-sm font-bold text-on-accent">
          {action}<Icon name="arrowRight" />
        </Link>
      ) : onAction && action ? (
        <button type="button" onClick={onAction} className="mt-5 inline-flex min-h-12 items-center gap-2 rounded-full bg-accent px-5 text-sm font-bold text-on-accent">
          {action}<Icon name="arrowRight" />
        </button>
      ) : null}
    </div>
  );
}

/** Szkielet w kształcie docelowego ekranu: tytuł + lista grupowana. */
export function Pending({ rows = 4 }: { rows?: number }) {
  return (
    <div aria-busy="true" aria-label={t.loading}>
      <div className="skeleton h-9 w-56" />
      <div className="skeleton mt-2 h-4 w-72 max-w-full" />
      <div className="ss-group mt-5" aria-hidden>
        {Array.from({ length: rows }, (_, index) => (
          <div key={index} className="ss-skeleton-row">
            <div className="skeleton h-11 w-11 shrink-0 rounded-full" />
            <div className="min-w-0 flex-1">
              <div className="skeleton h-4 w-2/5" />
              <div className="skeleton mt-2 h-3 w-3/5" />
            </div>
            <div className="skeleton h-6 w-14 shrink-0 rounded-full" />
          </div>
        ))}
      </div>
    </div>
  );
}

export function Initials({ name }: { name: string }) {
  const letters = name
    .split(" ")
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? "")
    .join("");
  return (
    <span aria-hidden className="inline-grid h-11 w-11 shrink-0 place-items-center rounded-full bg-raised text-sm font-semibold text-paper">
      {letters || "?"}
    </span>
  );
}

const paths: Record<string, string> = {
  today: "M4 5h16v14H4zM8 3v4M16 3v4M4 9h16",
  history: "M4 12a8 8 0 1 0 2.3-5.7M4 4v4h4M12 8v5l3 2",
  records: "M12 3l2.2 4.6L19 8.2l-3.5 3.4.8 4.9L12 14.8 7.7 16.5l.8-4.9L5 8.2l4.8-.6z",
  progress: "M4 16l4-5 4 3 6-8",
  ranking: "M7 20V10M12 20V4M17 20v-6",
  achievements: "M8 20h8M9 16h6l1-8H8zM8 8a4 4 0 1 1 8 0",
  dashboard: "M4 4h7v7H4zM13 4h7v4h-7zM13 10h7v10h-7zM4 13h7v7H4z",
  athletes: "M8 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM4 19c.5-2.5 2.2-4 4-4s3.5 1.5 4 4M16 11a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5zM16 15c1.4 0 2.7.8 3.4 2",
  plans: "M6 3h12v18H6zM9 8h6M9 12h6M9 16h4",
  dictionary: "M5 5h9a4 4 0 0 1 4 4v11H9a4 4 0 0 0-4 4zM5 5v15",
  attendance: "M5 5h14v14H5zM8 3v4M16 3v4M8 12l2.5 2.5L16 9",
  admin: "M12 3l7 3v6c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z",
  users: "M8 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3 19c.6-3 2.6-4.5 5-4.5S12.4 16 13 19",
  settings: "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4 12h2M18 12h2M12 4v2M12 18v2",
  dev: "M8 8l-4 4 4 4M16 8l4 4-4 4M14 5l-4 14",
  audit: "M6 4h12v16H6zM9 8h6M9 12h6M9 16h3",
  bell: "M6 16V10a6 6 0 1 1 12 0v6l1.5 2h-15zM10 19a2 2 0 0 0 4 0",
  trash: "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6",
  search: "M11 6a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM15 15l4 4",
  menu: "M4 7h16M4 12h16M4 17h16",
  close: "M6 6l12 12M18 6L6 18",
  eye: "M3 12s3.5-6 9-6 9 6 9 6-3.5 6-9 6-9-6-9-6zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z",
  inbox: "M4 5h16v14H4zM4 13h5l1.5 2h3L15 13h5",
  events: "M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0zM7 6H4a3 3 0 0 0 3 4M17 6h3a3 3 0 0 1-3 4",
  more: "M5 12h.01M12 12h.01M19 12h.01",
  notifications: "M6 16V10a6 6 0 1 1 12 0v6l1.5 2h-15zM10 19a2 2 0 0 0 4 0",
  message: "M4 4h16v12H8l-4 4zM8 9h8M8 12.5h5",
  megaphone: "M3 10v4h3l12 6V4L6 10H3zM7.5 14.5V19a2 2 0 0 0 4 0v-2.6",
  alert: "M12 4L2.8 20h18.4zM12 10v4M12 17.4h.01",
  check: "M5 12.5l4.5 4.5L19 7.5",
  checkCheck: "M3 13l4 4L15.5 8.5M11.5 17l1 1L21 9.5",
  reply: "M10 7L5 12l5 5M5 12h8a6 6 0 0 1 6 6",
  refresh: "M20 12a8 8 0 1 1-2.3-5.7M20 4v4h-4",
  send: "M4 12L20 4l-4.5 16-3.5-6.5zM12 13.5L20 4",
  arrowRight: "M4 12h15M14 6l6 6-6 6",
  flag: "M5 21V4h11l-2.5 4L16 12H5",
  question: "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM9.6 9.4A2.5 2.5 0 1 1 12 12v1M12 16.6h.01",
  edit: "M4 20h4L19.5 8.5a2.1 2.1 0 0 0-3-3L5 17zM13.5 6.5l3 3",
  archive: "M4 5h16v4H4zM6 9v10h12V9M10 13h4",
  plus: "M12 5v14M5 12h14",
  sun: "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M19 5l-1.5 1.5M6.5 17.5L5 19",
  moon: "M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z",
  system: "M4 5h16v11H4zM9 20h6M12 16v4",
  textSize: "M4 18L9 6l5 12M5.8 14h6.4M16 18l2.5-6L21 18M16.9 15.8h3.2",
  spark: "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z",
  trophy: "M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0zM7 6H4a3 3 0 0 0 3 4M17 6h3a3 3 0 0 1-3 4",
  calendar: "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4",
  target: "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM12 12h.01",
  eyeOff: "M4 4l16 16M9.9 6.2A9.4 9.4 0 0 1 12 6c5.5 0 9 6 9 6a17.6 17.6 0 0 1-2.7 3.2M6 8.5A16.9 16.9 0 0 0 3 12s3.5 6 9 6c1.2 0 2.3-.3 3.3-.7",
};

export function Icon({ name }: { name: keyof typeof paths | string }) {
  const d = paths[name] ?? paths.today;
  return (
    <svg viewBox="0 0 24 24" className="ss-icon" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden>
      <path d={d} strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

/** Pole hasła z przełącznikiem pokaż/ukryj. */
export function PasswordInput({
  value,
  onChange,
  autoComplete,
}: {
  value: string;
  onChange: (value: string) => void;
  autoComplete: string;
}) {
  const [shown, setShown] = useState(false);
  return (
    <span className="relative block w-full">
      <input
        className={`${fieldClass} pr-12`}
        type={shown ? "text" : "password"}
        autoComplete={autoComplete}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      <button
        type="button"
        aria-label={shown ? "Ukryj hasło" : "Pokaż hasło"}
        aria-pressed={shown}
        title={shown ? "Ukryj hasło" : "Pokaż hasło"}
        onClick={() => setShown((current) => !current)}
        className="absolute top-1/2 right-1 grid min-h-11 min-w-11 -translate-y-1/2 place-items-center rounded-full text-mute hover:text-paper"
      >
        <Icon name={shown ? "eyeOff" : "eye"} />
      </button>
    </span>
  );
}

/** Wersja platformy: z /health backendu, awaryjnie stała z builda weba. */
export function VersionTag({ className = "" }: { className?: string }) {
  const [version, setVersion] = useState(APP_VERSION);
  useEffect(() => {
    let live = true;
    fetch(`${apiOrigin()}/health`)
      .then((response) => (response.ok ? response.json() : null))
      .then((data: { version?: string } | null) => {
        if (live && data?.version) setVersion(data.version);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, []);
  return <span className={className}>SlavSztanga v{version}</span>;
}
