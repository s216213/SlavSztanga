"use client";

import { FormEvent, useState } from "react";
import { Banner, Button, Card, Field, PageTitle, PasswordInput } from "@/components/ui";
import { api, writeAccess } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { Session } from "@/lib/types";

export default function AccountPage() {
  const session = useSession();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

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
      <PageTitle title="Konto" hint="Hasło, klub i sesja na tym urządzeniu." />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {ok ? <Banner kind="ok">{ok}</Banner> : null}
      <Card>
        <p className="text-sm text-mute">Zalogowany jako</p>
        <p className="text-lg font-bold">{session.user?.display_name}</p>
        <p className="text-sm text-mute">{session.user?.login}</p>
        {club ? <p className="mt-2 text-sm">Aktywny klub: {club.club_name}</p> : null}
      </Card>
      {session.clubs.length > 1 ? (
        <Card>
          <Field label="Klub">
            <select
              className="min-h-11 w-full rounded-xl border border-line bg-ink px-3"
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
          <Field label="Nowe hasło">
            <PasswordInput value={next} onChange={setNext} autoComplete="new-password" />
          </Field>
          <Field label="Powtórz nowe hasło">
            <PasswordInput value={repeat} onChange={setRepeat} autoComplete="new-password" />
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
