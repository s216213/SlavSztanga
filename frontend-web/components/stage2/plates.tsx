"use client";

import { useState } from "react";
import { Card, Field, fieldClass } from "@/components/ui";
import { formatKg } from "@/lib/format";
import { plateColor, platesPerSide } from "@/lib/stage2";

export function kgText(value: number | null | undefined): string {
  if (value == null) return "—";
  return formatKg(value).replace(".", ",");
}

export function parseKg(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return Number.isFinite(value) && value > 0 ? value : null;
}

/** Wizualizacja sztangi: gryf + talerze IWF na obie strony + zaciski. */
export function BarbellPlates({
  kg,
  barKg = 20,
  collarKg = 2.5,
  compact = false,
}: {
  kg: number;
  barKg?: number;
  collarKg?: number;
  compact?: boolean;
}) {
  const load = platesPerSide(kg, barKg, collarKg);
  const height = (plate: number) => (compact ? 18 : 26) + Math.min(plate, 25) * (compact ? 1.1 : 1.6);
  const side = (reverse: boolean) => (
    <span className={`flex items-center gap-[2px] ${reverse ? "flex-row-reverse" : ""}`} aria-hidden>
      {load.platesPerSide.map((plate, index) => (
        <span
          key={index}
          title={`${kgText(plate)} kg`}
          className="rounded-[3px] border border-black/40"
          style={{
            width: plate >= 10 ? 10 : 7,
            height: height(plate),
            backgroundColor: plateColor(plate),
          }}
        />
      ))}
      {collarKg > 0 ? (
        <span className="rounded-[2px] bg-zinc-400" style={{ width: 6, height: compact ? 20 : 28 }} />
      ) : null}
    </span>
  );
  return (
    <span className="inline-flex flex-col gap-1">
      <span
        className="inline-flex items-center"
        role="img"
        aria-label={`Sztanga ${kgText(kg)} kg: gryf ${barKg} kg, na stronę ${
          load.platesPerSide.map((plate) => kgText(plate)).join(" + ") || "brak talerzy"
        }${collarKg > 0 ? `, zaciski ${kgText(collarKg)} kg` : ""}`}
      >
        {side(true)}
        <span className="h-[6px] w-14 rounded bg-zinc-300 sm:w-20" aria-hidden />
        {side(false)}
      </span>
      <span className="text-xs text-mute">
        {load.platesPerSide.length
          ? `na stronę: ${load.platesPerSide.map((plate) => kgText(plate)).join(" + ")} kg`
          : "sam gryf"}
        {collarKg > 0 ? ` · zaciski ${kgText(collarKg)} kg` : ""}
        {!load.exact ? (
          <span className="text-warn"> · brakuje {kgText(load.remainderKg)} kg do celu (załadowano {kgText(load.loadedKg)} kg)</span>
        ) : null}
      </span>
    </span>
  );
}

/** Kalkulator talerzy na pomoście: kg → talerze na stronę z wizualizacją. */
export function PlateCalculator() {
  const [kg, setKg] = useState("100");
  const [bar, setBar] = useState(20);
  const [collars, setCollars] = useState(true);
  const value = parseKg(kg);
  return (
    <Card>
      <h2 className="text-lg font-semibold">Kalkulator talerzy na pomoście</h2>
      <p className="mt-1 text-sm text-mute">
        Wpisz ciężar próby — pokażemy talerze na jedną stronę w kolejności zakładania.
      </p>
      <div className="mt-3 grid gap-3 sm:grid-cols-3">
        <Field label="Ciężar (kg)">
          <input
            className={fieldClass}
            inputMode="decimal"
            value={kg}
            onChange={(event) => setKg(event.target.value)}
          />
        </Field>
        <Field label="Gryf">
          <select className={fieldClass} value={bar} onChange={(event) => setBar(Number(event.target.value))}>
            <option value={20}>Męski 20 kg</option>
            <option value={15}>Żeński 15 kg</option>
          </select>
        </Field>
        <Field label="Zaciski zawodnicze">
          <select
            className={fieldClass}
            value={collars ? "yes" : "no"}
            onChange={(event) => setCollars(event.target.value === "yes")}
          >
            <option value="yes">Tak — 2,5 kg na stronę</option>
            <option value="no">Bez zacisków</option>
          </select>
        </Field>
      </div>
      <div className="mt-4 overflow-x-auto pb-1">
        {value ? (
          <BarbellPlates kg={value} barKg={bar} collarKg={collars ? 2.5 : 0} />
        ) : (
          <p className="text-sm text-mute">Podaj ciężar większy od zera.</p>
        )}
      </div>
    </Card>
  );
}
