"use client";

/** Ustawienia One UI: listy grupowane, wygląd w jednym miejscu, formularze w modalu. */

import { FormEvent, useEffect, useState } from "react";
import { Modal } from "@/components/modal";
import {
  Banner, Button, Field, GroupRow, GroupedList, PageTitle, PasswordInput, Segmented,
} from "@/components/ui";
import {
  APPEARANCE_EVENT, fontScaleOptions, readAppearance, saveAppearance, themeOptions,
  type FontScale, type ThemePreference,
} from "@/lib/appearance";
import { api, writeAccess } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { Session } from "@/lib/types";

export default function AccountPage() {
  const session = useSession();
  const [theme, setTheme] = useState<ThemePreference>("dark");
  const [fontScale, setFontScale] = useState<FontScale>("m");
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    const sync = () => {
      const appearance = readAppearance();
      setTheme(appearance.theme);
      setFontScale(appearance.fontScale);
    };
    sync();
    window.addEventListener(APPEARANCE_EVENT, sync);
    return () => window.removeEventListener(APPEARANCE_EVENT, sync);
  }, []);

  function changeTheme(value: ThemePreference) {
    setTheme(value);
    saveAppearance(value, fontScale);
  }
  function changeFontScale(value: FontScale) {
    setFontScale(value);
    saveAppearance(theme, value);
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setOk(null);
    if (next.length < 10 || next.length > 128 || !/[A-Za-z]/.test(next) || !/[0-9]/.test(next)) {
      setError(t.passwordHint);
      return;
    }
    if (next !== repeat) {
      setError(t.passwordsDiffer);
      return;
    }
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
      setPasswordOpen(false);
      setOk("Hasło zostało zmienione.");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setPending(false);
    }
  }

  const club = session.clubs.find((item) => item.club_id === session.activeClubId) ?? session.clubs[0];

  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-6">
      <PageTitle title="Konto i ustawienia" hint="Profil, wygląd i bezpieczeństwo na tym urządzeniu." />
      {error && !passwordOpen ? <Banner kind="error">{error}</Banner> : null}
      {ok ? <Banner kind="ok">{ok}</Banner> : null}

      <GroupedList label="Profil">
        <GroupRow
          icon="users"
          title={session.user?.display_name ?? "—"}
          hint={`${session.user?.login ?? ""}${club ? ` · ${club.club_name}` : ""}`}
        />
        {session.clubs.length > 1 ? (
          <div className="ss-row">
            <Field label="Aktywny klub">
              <select
                className="min-h-12 w-full rounded-[var(--ss-radius-sm)] border border-line bg-ink px-3"
                value={session.activeClubId ?? ""}
                onChange={(event) => session.setActiveClubId(event.target.value)}
              >
                {session.clubs.map((item) => (
                  <option key={item.club_id} value={item.club_id}>{item.club_name}</option>
                ))}
              </select>
            </Field>
          </div>
        ) : null}
      </GroupedList>

      <GroupedList label="Wygląd">
        <div className="px-4 py-4">
          <p className="text-[15px] font-semibold">Motyw</p>
          <p className="mt-0.5 mb-3 text-sm text-mute">Jasny, ciemny albo zgodny z systemem.</p>
          <Segmented label="Motyw" value={theme} options={themeOptions} onChange={changeTheme} />
        </div>
        <div className="px-4 py-4">
          <p className="text-[15px] font-semibold">Rozmiar czcionki</p>
          <p className="mt-0.5 mb-3 text-sm text-mute">Cały interfejs skaluje się od razu.</p>
          <Segmented
            label="Rozmiar czcionki"
            value={fontScale}
            options={fontScaleOptions.map((option) => ({ key: option.key, label: option.label }))}
            onChange={changeFontScale}
          />
          <p className="mt-3 rounded-[var(--ss-radius-md)] bg-raised px-4 py-3" aria-live="polite">
            <span className="block font-bold">Podgląd: rwanie 84 kg</span>
            <span className="text-sm text-mute">Plan na dziś i raport serii w wybranym rozmiarze.</span>
          </p>
        </div>
        <GroupRow
          icon="spark"
          title="Wprowadzenie w 60 sekund"
          hint="Pokaż ponownie trzy kroki startowe"
          onClick={() => window.dispatchEvent(new Event("slavsztanga-onboarding"))}
        />
      </GroupedList>

      <GroupedList label="Bezpieczeństwo i sesja">
        <GroupRow
          icon="admin"
          title="Zmiana hasła"
          hint="Minimum 10 znaków, litera i cyfra"
          onClick={() => { setError(null); setPasswordOpen(true); }}
        />
        <GroupRow icon="arrowRight" title="Wyloguj" hint="Zakończ sesję na tym urządzeniu" onClick={() => void session.logout()} />
      </GroupedList>

      <Modal open={passwordOpen} onClose={() => setPasswordOpen(false)} title="Zmiana hasła" icon="admin">
        <form onSubmit={(event) => void onSubmit(event)} className="grid gap-3">
          {error ? <Banner kind="error">{error}</Banner> : null}
          <Field label="Obecne hasło">
            <PasswordInput value={current} onChange={setCurrent} autoComplete="current-password" />
          </Field>
          <Field label="Nowe hasło" hint={t.passwordHint}>
            <PasswordInput value={next} onChange={setNext} autoComplete="new-password" />
          </Field>
          <Field label="Powtórz nowe hasło">
            <PasswordInput value={repeat} onChange={setRepeat} autoComplete="new-password" />
          </Field>
          <div className="mt-2 flex gap-2">
            <Button type="submit" disabled={pending} className="flex-1">
              {pending ? "Zapisywanie…" : "Zmień hasło"}
            </Button>
            <Button tone="line" onClick={() => setPasswordOpen(false)}>Anuluj</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
