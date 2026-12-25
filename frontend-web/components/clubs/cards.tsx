"use client";

import type { Dispatch, SetStateAction } from "react";
import { Badge, Banner, Button, Card, Field, fieldClass } from "@/components/ui";
import type { Club, ClubDetail } from "@/lib/types";
import { roleLabel } from "./shared";

export function ClubHeader({
  error,
  setError,
  tempPassword,
}: {
  error: string | null;
  setError: Dispatch<SetStateAction<string | null>>;
  tempPassword: { login: string; password: string } | null;
}) {
  return (
    <>
    <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
      <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
      <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
      <div className="relative">
        <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
          <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
          Klub
        </p>
        <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">Panel klubu</h1>
        <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
          Trenerzy, grupy i zawodnicy pod jednym klubem. Trener widzi tylko swoich
          zawodników i grupy; admin klubu widzi i zarządza całym klubem.
        </p>
      </div>
    </header>
    {error ? (
      <div className="flex flex-wrap items-center gap-3">
        <div className="min-w-0 flex-1">
          <Banner kind="error">{error}</Banner>
        </div>
        <Button tone="line" onClick={() => setError(null)}>
          Zamknij
        </Button>
      </div>
    ) : null}
    {tempPassword ? (
      <Banner kind="ok">
        Hasło tymczasowe dla konta <strong>{tempPassword.login}</strong>:{" "}
        <strong>{tempPassword.password}</strong> — przekaż je właścicielowi konta; przy
        pierwszym logowaniu ustawi własne hasło.
      </Banner>
    ) : null}
    </>
  );
}

export function ClubSwitcher({
  clubs,
  activeClubId,
  onSelectClub,
}: {
  clubs: Club[];
  activeClubId: string | null;
  onSelectClub: (clubId: string) => void;
}) {
  return clubs.length > 1 ? (
      <Card className="rounded-[24px] p-4 sm:p-5">
        <Field label="Kontekst klubu" hint="Przełącz, aby pracować w innym klubie">
          <select
            className={fieldClass}
            value={activeClubId ?? ""}
            onChange={(event) => onSelectClub(event.target.value)}
            aria-label="Kontekst klubu"
          >
            {clubs.map((club) => (
              <option key={club.id} value={club.id}>
                {club.name}
                {club.my_role ? ` — ${roleLabel[club.my_role]}` : ""}
              </option>
            ))}
          </select>
        </Field>
      </Card>
  ) : null;
}

export function ClubSummary({
  detail,
  isSuperadmin,
  canManage,
}: {
  detail: ClubDetail;
  isSuperadmin: boolean;
  canManage: boolean;
}) {
  return (
    <Card className="rounded-[24px] p-4 sm:p-6">
      <div className="flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-1">
          <h2 className="text-2xl font-black tracking-[-0.02em] break-words">{detail.club.name}</h2>
          <p className="mt-1 text-sm text-mute">
            {[detail.club.city, detail.club.address].filter(Boolean).join(" · ") ||
              "Brak adresu klubu"}
          </p>
          {detail.club.description ? (
            <p className="mt-2 text-sm">{detail.club.description}</p>
          ) : null}
        </div>
        {detail.club.my_role ? (
          <Badge tone={detail.club.my_role === "club_admin" ? "good" : "neutral"}>
            {roleLabel[detail.club.my_role]}
          </Badge>
        ) : isSuperadmin ? (
          <Badge tone="good">Superadmin</Badge>
        ) : null}
      </div>
      <dl className="mt-4 grid grid-cols-3 gap-2.5" aria-label="Statystyki klubu">
        {(
          [
            ["Trenerzy", detail.counts.coaches],
            ["Zawodnicy", detail.counts.athletes],
            ["Grupy", detail.counts.groups],
          ] as const
        ).map(([label, value], index) => (
          <div
            key={label}
            className={`rounded-2xl border px-3 py-3 text-center ${
              index === 1
                ? "border-accent/40 bg-accent/10 shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]"
                : "border-line bg-ink/50"
            }`}
          >
            <dd className={`text-2xl leading-none font-black tracking-tight tabular-nums ${index === 1 ? "text-accent-text" : ""}`}>
              {value}
            </dd>
            <dt className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">{label}</dt>
          </div>
        ))}
      </dl>
      {!canManage ? (
        <p className="mt-3 text-sm text-mute">
          Widzisz tylko swoich zawodników i swoje grupy. Pełnym klubem zarządza admin
          klubu.
        </p>
      ) : null}
    </Card>
  );
}
