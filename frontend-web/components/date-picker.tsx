"use client";

import { useMemo, useState } from "react";
import { fieldClass } from "@/components/ui";

const MONTHS = ["styczeń","luty","marzec","kwiecień","maj","czerwiec","lipiec","sierpień","wrzesień","październik","listopad","grudzień"];
const DAYS = ["Pn","Wt","Śr","Cz","Pt","So","Nd"];

function iso(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

/** Własny premium mini-kalendarz wyboru daty (web + mobile web). */
export function PremiumDatePicker({
  value,
  onChange,
  min,
}: {
  value: string;
  onChange: (value: string) => void;
  min?: string;
}) {
  const [open, setOpen] = useState(false);
  const selected = value ? new Date(`${value.slice(0, 10)}T12:00:00`) : new Date();
  const [view, setView] = useState(() => new Date(selected.getFullYear(), selected.getMonth(), 1));
  const cells = useMemo(() => {
    const first = new Date(view.getFullYear(), view.getMonth(), 1);
    const offset = (first.getDay() + 6) % 7;
    return Array.from({ length: 42 }, (_, i) => new Date(view.getFullYear(), view.getMonth(), i - offset + 1));
  }, [view]);
  const today = iso(new Date());
  return (
    <div className="relative">
      <button type="button" aria-expanded={open} onClick={() => setOpen((v) => !v)}
        className={`${fieldClass} flex items-center justify-between text-left`}>
        <span>{value ? value.slice(0, 10) : "Wybierz datę"}</span>
        <span aria-hidden className="text-accent-text">▦</span>
      </button>
      {open ? (
        <div className="absolute z-40 mt-2 w-[19rem] max-w-[calc(100vw-2rem)] rounded-[24px] border border-line bg-card p-4 shadow-[0_24px_56px_-24px_rgba(0,0,0,0.9)]">
          <div className="mb-3 flex items-center justify-between">
            <button type="button" aria-label="Poprzedni miesiąc" className="grid min-h-11 min-w-11 place-items-center rounded-xl border border-line"
              onClick={() => setView(new Date(view.getFullYear(), view.getMonth() - 1, 1))}>‹</button>
            <p className="font-extrabold capitalize">{MONTHS[view.getMonth()]} {view.getFullYear()}</p>
            <button type="button" aria-label="Następny miesiąc" className="grid min-h-11 min-w-11 place-items-center rounded-xl border border-line"
              onClick={() => setView(new Date(view.getFullYear(), view.getMonth() + 1, 1))}>›</button>
          </div>
          <div className="grid grid-cols-7 gap-1 text-center text-[11px] font-black text-mute uppercase">
            {DAYS.map((day) => <span key={day} className="py-1">{day}</span>)}
          </div>
          <div className="grid grid-cols-7 gap-1">
            {cells.map((date) => {
              const valueIso = iso(date);
              const inMonth = date.getMonth() === view.getMonth();
              const disabled = Boolean(min && valueIso < min.slice(0, 10));
              return (
                <button key={valueIso} type="button" disabled={disabled}
                  aria-label={valueIso} aria-pressed={valueIso === value.slice(0, 10)}
                  onClick={() => { onChange(valueIso); setOpen(false); }}
                  className={`grid min-h-10 place-items-center rounded-xl text-sm font-bold transition disabled:opacity-30 ${
                    valueIso === value.slice(0, 10)
                      ? "bg-accent text-on-accent"
                      : valueIso === today
                        ? "border border-accent/60 text-accent-text"
                        : inMonth ? "hover:bg-raised" : "text-faint hover:bg-raised"
                  }`}>
                  {date.getDate()}
                </button>
              );
            })}
          </div>
          <button type="button" className="mt-3 min-h-11 w-full rounded-xl border border-line text-sm font-bold"
            onClick={() => { onChange(today); setOpen(false); }}>Dziś</button>
        </div>
      ) : null}
    </div>
  );
}
