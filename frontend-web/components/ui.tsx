"use client";

import type { ReactNode } from "react";
import { t } from "@/lib/i18n/pl";

export function Card({ children, className = "" }: { children: ReactNode; className?: string }) {
  return (
    <section className={`rounded-3xl border border-line bg-card p-5 ${className}`}>{children}</section>
  );
}

export function PageTitle({ title, hint }: { title: string; hint?: string }) {
  return (
    <header className="mb-6">
      <h1 className="text-3xl font-semibold tracking-tight">{title}</h1>
      {hint ? <p className="mt-1 text-mute">{hint}</p> : null}
    </header>
  );
}

export function Field({
  label,
  children,
}: {
  label: string;
  children: ReactNode;
}) {
  return (
    <label className="flex flex-col gap-1.5 text-sm text-mute">
      {label}
      {children}
    </label>
  );
}

export const fieldClass =
  "min-h-12 rounded-2xl border border-line px-3 text-base text-paper";

export function Banner({ kind, children }: { kind: "error" | "ok"; children: ReactNode }) {
  const tone = kind === "error" ? "border-accent text-paper" : "border-good text-paper";
  return (
    <p role="status" className={`rounded-2xl border px-4 py-3 ${tone}`}>
      {children}
    </p>
  );
}

export function Button({
  children,
  type = "button",
  tone = "accent",
  disabled,
  onClick,
}: {
  children: ReactNode;
  type?: "button" | "submit";
  tone?: "accent" | "ghost" | "line";
  disabled?: boolean;
  onClick?: () => void;
}) {
  const styles = {
    accent: "bg-accent text-white",
    ghost: "bg-transparent text-paper",
    line: "border border-line bg-ink text-paper",
  }[tone];
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-12 items-center justify-center rounded-2xl px-4 text-base font-medium disabled:opacity-50 ${styles}`}
    >
      {children}
    </button>
  );
}

export function Empty({ text = t.noData }: { text?: string }) {
  return <p className="text-mute">{text}</p>;
}

export function Pending() {
  return <p className="text-mute">{t.loading}</p>;
}
