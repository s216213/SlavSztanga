"use client";

import { useEffect, useMemo, useRef, useState } from "react";

/** Animowany licznik (szanuje prefers-reduced-motion). */
export function AnimatedNumber({
  value,
  decimals = 1,
  suffix = "",
}: {
  value: number | null | undefined;
  decimals?: number;
  suffix?: string;
}) {
  const [shown, setShown] = useState(0);
  const frame = useRef<number | null>(null);
  useEffect(() => {
    if (value == null) return;
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reduced) {
      frame.current = requestAnimationFrame(() => setShown(value));
      return () => {
        if (frame.current) cancelAnimationFrame(frame.current);
      };
    }
    const start = performance.now();
    const from = 0;
    const tick = (now: number) => {
      const ratio = Math.min(1, (now - start) / 900);
      const eased = 1 - Math.pow(1 - ratio, 3);
      setShown(from + (value - from) * eased);
      if (ratio < 1) frame.current = requestAnimationFrame(tick);
    };
    frame.current = requestAnimationFrame(tick);
    return () => {
      if (frame.current) cancelAnimationFrame(frame.current);
    };
  }, [value]);
  if (value == null) return <>—</>;
  return (
    <>
      {shown.toFixed(decimals).replace(".", ",")}
      {suffix}
    </>
  );
}

export function Skeleton({ className = "h-24" }: { className?: string }) {
  return <div aria-hidden className={`skeleton ${className}`} />;
}

/** Szkielet listy grupowanej — ten sam kształt co docelowe wiersze. */
export function SkeletonList({ rows = 4, label = "Wczytywanie" }: { rows?: number; label?: string }) {
  return (
    <div className="ss-group" aria-busy="true" aria-label={label}>
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="ss-skeleton-row" aria-hidden>
          <div className="skeleton h-11 w-11 shrink-0 rounded-full" />
          <div className="min-w-0 flex-1">
            <div className="skeleton h-4 w-2/5" />
            <div className="skeleton mt-2 h-3 w-3/5" />
          </div>
          <div className="skeleton h-6 w-14 shrink-0 rounded-full" />
        </div>
      ))}
    </div>
  );
}

/** Szkielet kart statystyk (hero), nie zwykłych list. */
export function SkeletonCards({ count = 3 }: { count?: number }) {
  return (
    <div className="grid gap-3 sm:grid-cols-3" aria-busy="true" aria-label="Wczytywanie">
      {Array.from({ length: count }, (_, index) => (
        <div key={index} className="ss-group p-5" aria-hidden>
          <div className="skeleton h-3 w-20" />
          <div className="skeleton mt-3 h-9 w-24" />
          <div className="skeleton mt-3 h-3 w-32" />
        </div>
      ))}
    </div>
  );
}

/** Mini-słupki obciążenia (np. tygodnia). */
export function MiniBars({
  points,
  label,
}: {
  points: { date: string; volume_kg: number }[];
  label: string;
}) {
  const max = Math.max(1, ...points.map((point) => point.volume_kg));
  return (
    <div aria-label={label} role="img">
      <div className="flex h-12 items-end gap-1">
        {points.map((point) => (
          <div
            key={point.date}
            title={`${point.date}: ${Math.round(point.volume_kg)} kg`}
            className="min-w-2 flex-1 rounded-t bg-accent/80 transition-[height] duration-500"
            style={{ height: `${Math.max(4, (point.volume_kg / max) * 100)}%` }}
          />
        ))}
      </div>
      <div className="mt-1 flex gap-1 text-[10px] text-faint">
        {points.map((point) => (
          <span key={point.date} className="min-w-2 flex-1 text-center">
            {["pon", "wt", "śr", "czw", "pt", "sob", "nd"][
              (new Date(`${point.date}T12:00:00`).getDay() + 6) % 7
            ]}
          </span>
        ))}
      </div>
    </div>
  );
}

/** Heatmapa frekwencji: kolumny = tygodnie, wiersze = dni. */
export function AttendanceHeatmap({
  marks,
}: {
  marks: { date: string; present: boolean; late: boolean; excused: boolean }[];
}) {
  const byDate = useMemo(() => new Map(marks.map((mark) => [mark.date, mark])), [marks]);
  const weeks = useMemo(() => {
    const today = new Date();
    today.setHours(12, 0, 0, 0);
    const monday = new Date(today);
    monday.setDate(today.getDate() - ((today.getDay() + 6) % 7));
    const out: Date[][] = [];
    for (let week = 25; week >= 0; week -= 1) {
      const column: Date[] = [];
      for (let day = 0; day < 7; day += 1) {
        const date = new Date(monday);
        date.setDate(monday.getDate() - week * 7 + day);
        column.push(date);
      }
      out.push(column);
    }
    return out;
  }, []);
  const iso = (date: Date) => date.toISOString().slice(0, 10);
  return (
    <div className="overflow-x-auto pb-1" role="img" aria-label="Heatmapa frekwencji, ostatnie 26 tygodni">
      <div className="flex gap-[3px]">
        {weeks.map((column, index) => (
          <div key={index} className="flex flex-col gap-[3px]">
            {column.map((date) => {
              const mark = byDate.get(iso(date));
              const future = date.getTime() > Date.now();
              const tone = future
                ? "bg-transparent"
                : !mark
                  ? "bg-line/50"
                  : mark.present
                    ? mark.late
                      ? "bg-warn"
                      : "bg-good"
                    : mark.excused
                      ? "bg-info/70"
                      : "bg-danger/80";
              return (
                <span
                  key={iso(date)}
                  title={`${iso(date)}${mark ? (mark.present ? " · obecny" : mark.excused ? " · usprawiedliwiony" : " · nieobecny") : ""}`}
                  className={`h-3 w-3 rounded-[3px] ${tone}`}
                />
              );
            })}
          </div>
        ))}
      </div>
      <p className="mt-2 flex flex-wrap gap-3 text-xs text-mute">
        <span><span className="mr-1 inline-block h-2.5 w-2.5 rounded-sm bg-good" />obecny</span>
        <span><span className="mr-1 inline-block h-2.5 w-2.5 rounded-sm bg-warn" />spóźniony</span>
        <span><span className="mr-1 inline-block h-2.5 w-2.5 rounded-sm bg-info/70" />usprawiedliwiony</span>
        <span><span className="mr-1 inline-block h-2.5 w-2.5 rounded-sm bg-danger/80" />nieobecny</span>
      </p>
    </div>
  );
}

const PLATES: { kg: number; color: string; height: number }[] = [
  { kg: 25, color: "#e11d48", height: 64 },
  { kg: 20, color: "#2563eb", height: 60 },
  { kg: 15, color: "#eab308", height: 54 },
  { kg: 10, color: "#16a34a", height: 46 },
  { kg: 5, color: "#f8fafc", height: 38 },
  { kg: 2.5, color: "#dc2626", height: 30 },
  { kg: 1.25, color: "#c0c0c0", height: 24 },
  { kg: 0.5, color: "#9ca3af", height: 18 },
];

export function platesFor(totalKg: number, barKg: number): { kg: number; color: string; height: number }[] {
  let side = Math.max(0, (totalKg - barKg) / 2);
  const out: typeof PLATES = [];
  for (const plate of PLATES) {
    while (side >= plate.kg - 0.001) {
      out.push(plate);
      side = Math.round((side - plate.kg) * 100) / 100;
    }
  }
  return out;
}

/** Wizualizacja sztangi z talerzami olimpijskimi po obu stronach. */
export function Barbell({ totalKg, barKg = 20 }: { totalKg: number; barKg?: number }) {
  const plates = platesFor(totalKg, barKg);
  const side = (mirror: boolean) => (
    <div className={`flex items-center gap-[2px] ${mirror ? "flex-row-reverse" : ""}`}>
      {plates.map((plate, index) => (
        <span
          key={index}
          title={`${plate.kg} kg`}
          className="w-2.5 rounded-sm border border-black/30"
          style={{ background: plate.color, height: plate.height }}
        />
      ))}
    </div>
  );
  return (
    <figure aria-label={`Sztanga ${totalKg} kg, gryf ${barKg} kg`} className="py-1">
      <div className="flex items-center justify-center">
        {side(true)}
        <span className="h-2 w-24 bg-zinc-400 sm:w-36" />
        {side(false)}
      </div>
      <figcaption className="mt-1 text-center text-xs text-mute">
        {totalKg.toFixed(1).replace(".", ",")} kg · gryf {barKg} kg
        {plates.length
          ? ` · na stronę: ${plates.map((plate) => plate.kg).join(" + ")}`
          : " · sam gryf"}
      </figcaption>
    </figure>
  );
}

export function Medal({ place }: { place: number }) {
  const colors = ["#f5c451", "#c0c0c0", "#cd7f32"];
  const color = colors[place - 1] ?? "#71717a";
  return (
    <span
      aria-label={`miejsce ${place}`}
      className="medal-pop inline-flex h-7 w-7 items-center justify-center rounded-full text-xs font-black text-black"
      style={{ background: `radial-gradient(circle at 35% 30%, #ffffff88, transparent 45%), ${color}` }}
    >
      {place}
    </span>
  );
}

/** Krótkie konfetti przy nowym PR; nic przy prefers-reduced-motion. */
export function ConfettiBurst({ active }: { active: boolean }) {
  const pieces = useMemo(
    () =>
      Array.from({ length: 36 }, (_, index) => ({
        left: (index * 37) % 100,
        delay: (index % 9) * 60,
        color: ["#d4f542", "#f5c451", "#7aa2ff", "#ff6b63", "#4ade80"][index % 5],
        rotate: (index * 53) % 360,
      })),
    [],
  );
  if (!active) return null;
  if (typeof window !== "undefined" && window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    return null;
  }
  return (
    <div aria-hidden className="pointer-events-none fixed inset-0 z-50 overflow-hidden">
      {pieces.map((piece, index) => (
        <span
          key={index}
          className="confetti-piece"
          style={{
            left: `${piece.left}%`,
            background: piece.color,
            animationDelay: `${piece.delay}ms`,
            transform: `rotate(${piece.rotate}deg)`,
          }}
        />
      ))}
    </div>
  );
}

export const athleteStatusMeta: Record<string, { label: string; tone: "good" | "warn" | "danger" | "neutral" | "info" }> = {
  not_started: { label: "Nie zaczął", tone: "warn" },
  in_progress: { label: "W trakcie", tone: "info" },
  finished: { label: "Skończył", tone: "good" },
  absent: { label: "Nieobecny", tone: "danger" },
  no_plan: { label: "Brak planu", tone: "neutral" },
};
