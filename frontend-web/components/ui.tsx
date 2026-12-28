"use client";

import { Children, isValidElement, useEffect, useState, type ReactElement, type ReactNode } from "react";
import Link from "next/link";
import { useCollapsible } from "@/components/collapsible";
import { t } from "@/lib/i18n/pl";
import { apiOrigin } from "@/lib/api";
import { APP_VERSION } from "@/lib/version";

function nodeText(node: ReactNode): string {
  if (typeof node === "string" || typeof node === "number") return String(node);
  if (Array.isArray(node)) return node.map(nodeText).join(" ");
  if (isValidElement(node)) {
    const props = node.props as { title?: unknown; children?: ReactNode };
    if (typeof props.title === "string") return props.title;
    return nodeText(props.children);
  }
  return "";
}

function headingTitle(node: ReactNode): string | null {
  if (!isValidElement(node)) return null;
  const element = node as ReactElement<{ title?: unknown; children?: ReactNode; className?: unknown }>;
  const typeName = typeof element.type === "string" ? element.type : (element.type as { name?: string })?.name;
  if (typeName === "Card") return null;
  if (element.type === "h2" || element.type === "h3" || typeName === "CardHead" || typeName === "CardHeading") {
    return nodeText(element).replace(/\s+/g, " ").trim() || null;
  }
  const className = typeof element.props.className === "string" ? element.props.className : "";
  if (
    (element.type === "p" || element.type === "div" || element.type === "span") &&
    /font-(semibold|bold|extrabold|black)/.test(className) &&
    !/uppercase/.test(className)
  ) {
    const title = nodeText(element).replace(/\s+/g, " ").trim();
    if (title && title.length <= 90 && /[A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż]{3,}/.test(title)) return title;
  }
  for (const child of Children.toArray(element.props.children)) {
    const title = headingTitle(child);
    if (title) return title;
  }
  return null;
}

/**
 * Karta platformy. Zwijanie tylko przy jawnym collapseId (per ekran/konto):
 * zgadywanie sekcji po tytule dzieliło stan między ekranami i kontami
 * oraz potrafiło zwinąć plan na Dziś. Treść zostaje zamontowana
 * (hidden), więc formularze nie tracą stanu.
 */
export function Card({
  children,
  className = "",
  collapsible = true,
  collapseId,
  defaultOpen = true,
}: {
  children: ReactNode;
  className?: string;
  collapsible?: boolean;
  collapseId?: string;
  defaultOpen?: boolean;
}) {
  const items = Children.toArray(children);
  const headingIndex = collapsible && collapseId && !/\b(flex|grid)\b/.test(className)
    ? items.findIndex((item) => headingTitle(item) != null)
    : -1;
  const title = headingIndex >= 0 ? headingTitle(items[headingIndex]) : null;
  const canCollapse = Boolean(title) && headingIndex < items.length - 1;
  const { open, toggle } = useCollapsible(collapseId ?? "card-bez-zwijania", defaultOpen);
  if (!canCollapse) {
    return (
      <section className={`app-card border border-line bg-card p-5 sm:p-7 ${className}`}>
        {children}
      </section>
    );
  }
  return (
    <section aria-label={title ?? undefined} className={`app-card border border-line bg-card p-5 sm:p-7 ${className}`}>
      <div className="relative pr-12">
        {items.slice(0, headingIndex + 1)}
        <button
          type="button"
          aria-expanded={open}
          aria-label={`${open ? "Zwiń" : "Rozwiń"} sekcję ${title}`}
          title={open ? "Zwiń" : "Rozwiń"}
          onClick={toggle}
          className="absolute top-0 right-0 grid min-h-12 min-w-12 place-items-center rounded-full text-lg leading-none text-mute transition-colors duration-200 hover:bg-ink hover:text-paper active:bg-raised"
        >
          <span aria-hidden className={`transition-transform duration-200 ${open ? "rotate-90" : ""}`}>›</span>
        </button>
      </div>
      <div hidden={!open}>{items.slice(headingIndex + 1)}</div>
    </section>
  );
}

export function CardHead({ kicker, title, hint }: { kicker?: string; title: string; hint?: string }) {
  return (
    <header className="mb-5">
      {kicker ? <p className="text-[11px] font-bold tracking-[0.14em] text-accent-text uppercase">{kicker}</p> : null}
      <h2 className={`text-xl leading-tight font-extrabold tracking-[-0.02em] ${kicker ? "mt-1.5" : ""}`}>{title}</h2>
      {hint ? <p className="mt-1.5 max-w-prose text-sm leading-relaxed text-mute">{hint}</p> : null}
    </header>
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
    <label className="flex min-h-16 cursor-pointer items-center justify-between gap-4 rounded-[24px] border border-line bg-ink px-5 py-3.5 transition-colors duration-200 hover:border-[var(--line-strong)] has-[:focus-visible]:border-accent-text has-[:focus-visible]:shadow-[0_0_0_3px_var(--ring)]">
      <span className="min-w-0">
        <span className="block text-[15px] font-semibold text-paper">{label}</span>
        {hint ? <span className="mt-0.5 block text-[13px] leading-snug text-mute">{hint}</span> : null}
      </span>
      <span className="relative h-8 w-[52px] shrink-0">
        <input
          type="checkbox"
          className="switch-input peer absolute inset-0 z-10 cursor-pointer opacity-0"
          checked={checked}
          onChange={(event) => onChange(event.target.checked)}
        />
        <span className="pointer-events-none absolute inset-0 rounded-full border-2 border-[var(--line-strong)] bg-raised transition-colors duration-200 peer-checked:border-accent peer-checked:bg-accent" />
        <span className="pointer-events-none absolute top-1/2 left-[6px] h-4 w-4 -translate-y-1/2 rounded-full bg-mute transition-all duration-200 peer-checked:left-[26px] peer-checked:h-6 peer-checked:w-6 peer-checked:bg-on-accent peer-active:scale-110" />
      </span>
    </label>
  );
}

export function PageTitle({ title, hint, action }: { title: string; hint?: string; action?: ReactNode }) {
  return (
    <header className="mb-7 flex flex-wrap items-end justify-between gap-x-6 gap-y-4 sm:mb-8">
      <div>
        <h1 className="text-[32px] leading-[1.05] font-black tracking-[-0.03em] sm:text-[40px]">{title}</h1>
        {hint ? <p className="mt-2.5 max-w-2xl text-base leading-relaxed text-mute">{hint}</p> : null}
      </div>
      {action}
    </header>
  );
}

export function Stat({ label, value, href, action }: { label: string; value: ReactNode; href?: string; action?: string }) {
  return (
    <Card>
      <p className="text-xs font-bold tracking-[0.08em] text-mute uppercase">{label}</p>
      <p className="mt-2.5 text-[34px] leading-none font-black tracking-[-0.02em] tabular-nums">{value}</p>
      {href && action ? (
        <Link href={href} className="mt-2 inline-flex min-h-12 items-center gap-1 text-sm font-bold text-accent-text hover:underline">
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
    <label className="flex w-full min-w-0 flex-col gap-2">
      <span className="text-[13px] font-bold tracking-[0.04em] text-mute">{label}</span>
      {hint ? <span className="-mt-1 text-[13px] leading-snug text-faint">{hint}</span> : null}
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
  "min-h-14 w-full min-w-0 rounded-[20px] border border-line bg-[var(--field)] px-4.5 py-2.5 text-base text-paper outline-none transition-[border-color,box-shadow] duration-150 placeholder:text-faint";

export function Banner({ kind, children }: { kind: "error" | "ok" | "warn"; children: ReactNode }) {
  const tone = {
    error: "border-danger/35 bg-[color-mix(in_srgb,var(--danger)_10%,var(--card))] text-paper",
    ok: "border-good/35 bg-[color-mix(in_srgb,var(--good)_10%,var(--card))] text-paper",
    warn: "border-warn/35 bg-[color-mix(in_srgb,var(--warn)_12%,var(--card))] text-paper",
  }[kind];
  return (
    <p role={kind === "error" ? "alert" : "status"} className={`rounded-[24px] border px-5 py-4 text-[15px] leading-relaxed font-medium ${tone}`}>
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
    <span className={`inline-flex min-h-8 items-center gap-1.5 rounded-full border px-3.5 py-1 text-[13px] font-bold whitespace-nowrap ${badgeTone[tone]}`}>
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
  role,
  selected,
  tabIndex,
}: {
  children: ReactNode;
  type?: "button" | "submit";
  tone?: "accent" | "ghost" | "line" | "danger";
  disabled?: boolean;
  onClick?: () => void;
  className?: string;
  form?: string;
  role?: string;
  selected?: boolean;
  tabIndex?: number;
}) {
  const styles = {
    accent:
      "bg-accent text-on-accent shadow-[var(--shadow-accent)] hover:bg-[var(--accent-hover)] active:bg-[var(--accent-pressed)] disabled:shadow-none",
    danger:
      "border border-danger/35 bg-[color-mix(in_srgb,var(--danger)_10%,var(--card))] text-danger hover:bg-[color-mix(in_srgb,var(--danger)_18%,var(--card))]",
    ghost: "bg-transparent text-accent-text hover:bg-[var(--accent-container)]",
    line: "border border-line bg-card text-paper hover:border-[var(--line-strong)] hover:bg-ink",
  }[tone];
  return (
    <button
      type={type}
      form={form}
      role={role}
      aria-selected={selected}
      tabIndex={tabIndex}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-12 items-center justify-center gap-2 rounded-full px-6 py-2.5 text-center text-[15px] leading-snug font-bold outline-none transition-[background-color,border-color,box-shadow,transform,opacity] duration-150 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-45 disabled:active:scale-100 ${styles} ${className}`}
    >
      {children}
    </button>
  );
}

export function Empty({
  title = t.noData,
  text,
  href,
  action,
  onAction,
  className = "",
}: {
  title?: string;
  text?: string;
  href?: string;
  action?: string;
  onAction?: () => void;
  className?: string;
}) {
  return (
    <div className={`rounded-[32px] border border-line bg-card px-6 py-12 text-center shadow-[var(--shadow-card)] sm:py-14 ${className}`}>
      <p className="text-xl font-extrabold tracking-[-0.01em]">{title}</p>
      {text ? <p className="mx-auto mt-2 max-w-md text-[15px] leading-relaxed text-mute">{text}</p> : null}
      {href && action ? (
        <Link href={href} className="mt-6 inline-flex min-h-12 items-center rounded-full bg-accent px-6 text-[15px] font-bold text-on-accent shadow-[var(--shadow-accent)] transition-colors hover:bg-[var(--accent-hover)] active:scale-[0.98]">
          {action}
        </Link>
      ) : null}
      {onAction && action ? (
        <button type="button" onClick={onAction} className="mt-6 inline-flex min-h-12 items-center rounded-full bg-accent px-6 text-[15px] font-bold text-on-accent shadow-[var(--shadow-accent)] transition-colors hover:bg-[var(--accent-hover)] active:scale-[0.98]">
          {action}
        </button>
      ) : null}
    </div>
  );
}

export function Pending() {
  return (
    <div className="grid gap-4" aria-busy="true" aria-label={t.loading}>
      <div className="skeleton h-10 w-64 max-w-full rounded-full" />
      <div className="skeleton h-5 w-96 max-w-full rounded-full" />
      <div className="skeleton mt-2 h-36 rounded-[28px]" />
      <div className="skeleton h-36 rounded-[28px]" />
      <div className="skeleton h-36 rounded-[28px]" />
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
    <span aria-hidden className="inline-grid h-11 w-11 shrink-0 place-items-center rounded-full bg-[var(--accent-container)] text-sm font-black text-[var(--on-accent-container)] ring-1 ring-[color-mix(in_srgb,var(--accent)_22%,transparent)]">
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
  eyeOff: "M4 4l16 16M9.9 6.2A9.4 9.4 0 0 1 12 6c5.5 0 9 6 9 6a17.6 17.6 0 0 1-2.7 3.2M6 8.5A16.9 16.9 0 0 0 3 12s3.5 6 9 6c1.2 0 2.3-.3 3.3-.7",
};

export function Icon({ name }: { name: keyof typeof paths | string }) {
  const d = paths[name] ?? paths.today;
  return (
    <svg viewBox="0 0 24 24" className="h-5 w-5 shrink-0" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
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
        className={`${fieldClass} pr-14`}
        type={shown ? "text" : "password"}
        name={autoComplete === "new-password" ? "new-password" : "password"} autoComplete={autoComplete} required
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      <button
        type="button"
        aria-label={shown ? "Ukryj hasło" : "Pokaż hasło"}
        aria-pressed={shown}
        title={shown ? "Ukryj hasło" : "Pokaż hasło"}
        onClick={() => setShown((current) => !current)}
        className="absolute top-1/2 right-1.5 grid min-h-12 min-w-12 -translate-y-1/2 place-items-center rounded-full text-mute transition-colors hover:bg-raised hover:text-paper active:scale-95"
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
