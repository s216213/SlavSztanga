"use client";

/**
 * Kalkulator Sinclair (tylko web): przycisk na stronie rankingu otwiera modal
 * z płcią, masą ciała i dwubojem (albo rwaniem + podrzutem), wynikiem w pkt
 * i scenariuszami „co jeśli” (+kg dwuboju, zmiana masy ciała).
 * Stałe i formuła: lib/sinclair.ts — identyczne jak backend/ranking.
 */

import { useState } from "react";
import { Modal } from "@/components/modal";
import { Button, Field, fieldClass } from "@/components/ui";
import { lifts, t } from "@/lib/i18n/pl";
import {
  sinclairCoefficient,
  sinclairScenarios,
  type SinclairScenario,
  type SinclairSex,
} from "@/lib/sinclair";

export type SinclairCalculatorInitial = {
  sex?: string | null;
  bodyWeightKg?: number | null;
  snatchKg?: number | null;
  cleanAndJerkKg?: number | null;
  totalKg?: number | null;
};

type InputMode = "total" | "lifts";

const parseKg = (raw: string): number | null => {
  const value = Number(raw.trim().replace(",", "."));
  return raw.trim() && Number.isFinite(value) ? value : null;
};

const toField = (value: number | null | undefined): string =>
  value == null ? "" : String(value).replace(".", ",");

const formatPoints = (value: number): string =>
  value.toLocaleString("pl-PL", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const formatSigned = (value: number): string =>
  `${value > 0 ? "+" : value < 0 ? "−" : ""}${formatPoints(Math.abs(value))}`;

const formatDeltaKg = (deltaKg: number): string =>
  `${deltaKg > 0 ? "+" : "−"}${Math.abs(deltaKg)} kg`;

function Segmented<T extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: T;
  options: { key: T; label: string }[];
  onChange: (value: T) => void;
}) {
  return (
    <div>
      <p className="mb-1.5 text-xs font-semibold tracking-wide text-mute uppercase">{label}</p>
      <div className="flex gap-2" role="group" aria-label={label}>
        {options.map((option) => {
          const active = option.key === value;
          return (
            <button
              key={option.key}
              type="button"
              aria-pressed={active}
              onClick={() => onChange(option.key)}
              className={`inline-flex min-h-11 flex-1 items-center justify-center rounded-full border px-4 text-sm font-bold transition-all duration-200 ${
                active
                  ? "border-accent/60 bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(217,35,35,0.9)]"
                  : "border-line text-mute hover:border-accent/40 hover:text-paper"
              }`}
            >
              {option.label}
            </button>
          );
        })}
      </div>
    </div>
  );
}

function ScenarioGroup({
  title,
  scenarios,
}: {
  title: string;
  scenarios: SinclairScenario[];
}) {
  return (
    <div>
      <p className="mb-2 text-xs font-semibold tracking-wide text-mute uppercase">{title}</p>
      <ul className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        {scenarios.map((scenario) => (
          <li
            key={scenario.deltaKg}
            className="rounded-2xl border border-line bg-ink/40 px-3 py-2.5 text-center"
          >
            <p className="text-xs font-bold text-mute">{formatDeltaKg(scenario.deltaKg)}</p>
            <p className="mt-0.5 font-black tabular-nums">{formatPoints(scenario.points)} pkt</p>
            <p
              className={`text-xs font-semibold tabular-nums ${
                scenario.pointsDelta > 0
                  ? "text-good"
                  : scenario.pointsDelta < 0
                    ? "text-danger"
                    : "text-faint"
              }`}
            >
              {formatSigned(scenario.pointsDelta)} pkt
            </p>
          </li>
        ))}
      </ul>
    </div>
  );
}

export function SinclairCalculator({ initial }: { initial?: SinclairCalculatorInitial }) {
  const [open, setOpen] = useState(false);
  const [sex, setSex] = useState<SinclairSex>(initial?.sex === "female" ? "female" : "male");
  const [bodyWeight, setBodyWeight] = useState(toField(initial?.bodyWeightKg));
  const [mode, setMode] = useState<InputMode>(
    initial?.snatchKg != null && initial?.cleanAndJerkKg != null ? "lifts" : "total",
  );
  const [total, setTotal] = useState(toField(initial?.totalKg));
  const [snatch, setSnatch] = useState(toField(initial?.snatchKg));
  const [cleanAndJerk, setCleanAndJerk] = useState(toField(initial?.cleanAndJerkKg));

  const bodyWeightKg = parseKg(bodyWeight);
  const snatchKg = parseKg(snatch);
  const cleanAndJerkKg = parseKg(cleanAndJerk);
  const liftsTotalKg =
    snatchKg != null && cleanAndJerkKg != null && snatchKg >= 0 && cleanAndJerkKg >= 0
      ? snatchKg + cleanAndJerkKg
      : null;
  const totalKg = mode === "total" ? parseKg(total) : liftsTotalKg;
  const scenarios =
    bodyWeightKg != null && totalKg != null
      ? sinclairScenarios({ sex, bodyWeightKg, totalKg })
      : null;

  function switchMode(next: InputMode) {
    // Przy przejściu na sam dwubój podpowiadamy sumę bojów, jeśli jest policzalna.
    if (next === "total" && liftsTotalKg != null) setTotal(toField(liftsTotalKg));
    setMode(next);
  }

  return (
    <>
      <Button tone="line" onClick={() => setOpen(true)} className="mt-4">
        Kalkulator Sinclair
      </Button>
      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title="Kalkulator Sinclair"
        hint="Dwubój przeliczony na masę ciała — ten sam wzór i stałe 2025–2028 co w rankingu."
        icon="ranking"
        wide
      >
        <div className="flex flex-col gap-5">
          <div className="grid gap-4 sm:grid-cols-2">
            <Segmented
              label="Płeć"
              value={sex}
              options={[
                { key: "male", label: "Mężczyzna" },
                { key: "female", label: "Kobieta" },
              ]}
              onChange={setSex}
            />
            <Field label="Masa ciała (kg)">
              <input
                className={fieldClass}
                inputMode="decimal"
                placeholder="np. 65"
                value={bodyWeight}
                onChange={(event) => setBodyWeight(event.target.value)}
              />
            </Field>
          </div>

          <Segmented
            label="Wynik"
            value={mode}
            options={[
              { key: "total", label: t.total },
              { key: "lifts", label: `${lifts.snatch} + ${lifts.clean_and_jerk}` },
            ]}
            onChange={switchMode}
          />
          {mode === "total" ? (
            <Field label="Dwubój (kg)">
              <input
                className={fieldClass}
                inputMode="decimal"
                placeholder="np. 182"
                value={total}
                onChange={(event) => setTotal(event.target.value)}
              />
            </Field>
          ) : (
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label={`${lifts.snatch} (kg)`}>
                <input
                  className={fieldClass}
                  inputMode="decimal"
                  placeholder="np. 84"
                  value={snatch}
                  onChange={(event) => setSnatch(event.target.value)}
                />
              </Field>
              <Field label={`${lifts.clean_and_jerk} (kg)`}>
                <input
                  className={fieldClass}
                  inputMode="decimal"
                  placeholder="np. 98"
                  value={cleanAndJerk}
                  onChange={(event) => setCleanAndJerk(event.target.value)}
                />
              </Field>
            </div>
          )}

          <div
            aria-live="polite"
            className="rounded-[24px] border border-accent/40 bg-accent/10 px-5 py-4 text-center"
          >
            {scenarios && bodyWeightKg != null && totalKg != null ? (
              <>
                <p className="text-4xl font-black tracking-tight text-accent-text tabular-nums">
                  {formatPoints(scenarios.basePoints)}
                  <span className="ml-1.5 text-base font-bold text-mute">pkt</span>
                </p>
                <p className="mt-1 text-sm text-mute tabular-nums">
                  dwubój {toField(totalKg)} kg × współczynnik{" "}
                  {sinclairCoefficient(bodyWeightKg, sex).toLocaleString("pl-PL", {
                    minimumFractionDigits: 4,
                    maximumFractionDigits: 4,
                  })}{" "}
                  (masa {toField(bodyWeightKg)} kg)
                </p>
              </>
            ) : (
              <p className="text-sm text-mute">
                Uzupełnij masę ciała i {mode === "total" ? "dwubój" : "oba boje"}, a wynik
                pokaże się tutaj.
              </p>
            )}
          </div>

          {scenarios ? (
            <div className="flex flex-col gap-4">
              <ScenarioGroup title="Co jeśli dwubój rośnie" scenarios={scenarios.total} />
              <ScenarioGroup
                title="Co jeśli masa ciała się zmienia"
                scenarios={scenarios.bodyWeight}
              />
            </div>
          ) : null}
        </div>
      </Modal>
    </>
  );
}
