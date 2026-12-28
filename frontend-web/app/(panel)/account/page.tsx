"use client";

import { FormEvent, useEffect, useState } from "react";
import { Banner, Button, Card, Field, PageTitle, PasswordInput } from "@/components/ui";
import { api, writeAccess } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { RecordsView, Session } from "@/lib/types";
import { formatKg } from "@/lib/format";
import { ACCENTS, applyAccent, applyTheme, readAccentPref, readThemePref, type AccentPref, type ThemePref } from "@/lib/theme";

export default function AccountPage() {
  const session = useSession();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<{ field: "next" | "repeat"; message: string } | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [records, setRecords] = useState<RecordsView | null>(null);
  const [themePref, setThemePref] = useState<ThemePref>(() => (typeof window === "undefined" ? "light" : readThemePref()));
  const [accentPref, setAccentPref] = useState<AccentPref>(() => (typeof window === "undefined" ? "red" : readAccentPref()));
  useEffect(() => {
    api<RecordsView>("/records").then(setRecords).catch(() => setRecords(null));
  }, []);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setOk(null);
    if (next.length < 10 || next.length > 128 || !/[A-Za-z]/.test(next) || !/[0-9]/.test(next)) {
      setFieldError({ field: "next", message: t.passwordHint });
      return;
    }
    if (next !== repeat) {
      setFieldError({ field: "repeat", message: t.passwordsDiffer });
      return;
    }
    setFieldError(null);
    setPending(true);
    try {
      const result = await api<Session>("/auth/change-password", {
        method: "POST",
        body: JSON.stringify({
          current_password: current,
          new_password: next,
          new_password_confirm: repeat,
        }),
      });
      writeAccess(result.access_token);
      setCurrent("");
      setNext("");
      setRepeat("");
      setOk("Hasło zostało zmienione.");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setPending(false);
    }
  }

  const club = session.clubs.find((item) => item.club_id === session.activeClubId) ?? session.clubs[0];

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title="Profil" hint="Wynik, wygląd, konto i sesja na tym urządzeniu." />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {ok ? <Banner kind="ok">{ok}</Banner> : null}
      <Card>
        <p className="text-sm text-mute">Zalogowany jako</p>
        <p className="text-lg font-bold">{session.user?.display_name}</p>
        <p className="text-sm text-mute">{session.user?.login}</p>
        {club ? <p className="mt-2 text-sm">Aktywny klub: {club.club_name}</p> : null}
        {records?.current.total != null ? (
          <p className="mt-3 text-sm">
            Dwubój <strong className="text-xl font-black">{formatKg(records.current.total)} kg</strong>
            {records.current.sinclair != null ? <> · Sinclair <strong className="text-xl font-black text-accent-text">{formatKg(records.current.sinclair)} pkt</strong></> : null}
            <span className="block text-mute">Rwanie {formatKg(records.current.snatch)} kg · podrzut {formatKg(records.current.clean_and_jerk)} kg</span>
          </p>
        ) : null}
      </Card>
      <Card>
        <h2 className="mb-3 text-lg font-bold">Wygląd</h2>
        <p className="mb-2 text-sm font-semibold text-mute">Motyw</p>
        <div className="flex flex-wrap gap-2" role="group" aria-label="Motyw">
          {([["light", "Jasny"], ["dark", "Ciemny"], ["system", "Systemowy"]] as const).map(([key, label]) => (
            <button key={key} type="button" aria-pressed={themePref === key}
              onClick={() => { setThemePref(key); applyTheme(key); }}
              className={`min-h-12 rounded-full px-5 text-sm font-bold ${themePref === key ? "bg-accent text-on-accent" : "border border-line bg-card text-mute hover:text-paper"}`}>
              {label}
            </button>
          ))}
        </div>
        <p className="mt-4 mb-2 text-sm font-semibold text-mute">Kolor akcentu</p>
        <div className="flex flex-wrap gap-2" role="group" aria-label="Kolor akcentu">
          {ACCENTS.map((accent) => (
            <button key={accent.key} type="button" aria-pressed={accentPref === accent.key}
              onClick={() => { setAccentPref(accent.key); applyAccent(accent.key); }}
              className={`flex min-h-12 items-center gap-2 rounded-full px-4 text-sm font-bold ${accentPref === accent.key ? "bg-accent text-on-accent" : "border border-line bg-card text-mute hover:text-paper"}`}>
              <span aria-hidden className="h-4 w-4 rounded-full border border-line" style={{ backgroundColor: accent.color }} />
              {accent.label}
            </button>
          ))}
        </div>
      </Card>
      {session.clubs.length > 1 ? (
        <Card>
          <Field label="Klub">
            <select
              className="min-h-12 w-full rounded-xl border border-line bg-ink px-3"
              value={session.activeClubId ?? ""}
              onChange={(event) => session.setActiveClubId(event.target.value)}
            >
              {session.clubs.map((item) => (
                <option key={item.club_id} value={item.club_id}>
                  {item.club_name}
                </option>
              ))}
            </select>
          </Field>
        </Card>
      ) : null}
      <Card>
        <h2 className="mb-3 text-lg font-bold">Zmiana hasła</h2>
        <form onSubmit={(event) => void onSubmit(event)} className="grid max-w-md gap-3">
          <Field label="Obecne hasło">
            <PasswordInput value={current} onChange={setCurrent} autoComplete="current-password" />
          </Field>
          <Field label="Nowe hasło" error={fieldError?.field === "next" ? fieldError.message : null}>
            <PasswordInput value={next} onChange={(value) => { setNext(value); setFieldError(null); }} autoComplete="new-password" />
          </Field>
          <Field label="Powtórz nowe hasło" error={fieldError?.field === "repeat" ? fieldError.message : null}>
            <PasswordInput value={repeat} onChange={(value) => { setRepeat(value); setFieldError(null); }} autoComplete="new-password" />
          </Field>
          <Button type="submit" disabled={pending}>
            {pending ? "Zapisywanie…" : "Zmień hasło"}
          </Button>
        </form>
      </Card>
      <Button tone="line" onClick={() => void session.logout()}>
        Wyloguj
      </Button>
    </div>
  );
}
