"use client";

import Image from "next/image";
import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { Banner, Button, Field, fieldClass } from "@/components/ui";
import { t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";

export default function LoginPage() {
  const session = useSession();
  const router = useRouter();
  const [login, setLogin] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!login.trim() || !password) {
      setError("Podaj login i hasło.");
      return;
    }
    setPending(true);
    try {
      const result = await session.login(login.trim(), password);
      if (result.must_change_password) {
        router.replace("/change-password");
        return;
      }
      const me = await session.refreshMe();
      const mode = me.modes.includes("coach") ? "coach" : (me.modes[0] ?? "athlete");
      router.replace(homePath(mode));
    } catch (err) {
      const raw = err instanceof Error ? err.message : t.error;
      setError(raw === "Failed to fetch" ? "Brak połączenia z serwerem." : raw);
    } finally {
      setPending(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-md flex-col justify-center px-6">
      <Image
        src="/brand/icon.png"
        alt=""
        width={88}
        height={88}
        priority
        className="rounded-[22%] shadow-lg shadow-black/40"
      />
      <p className="mt-6 text-sm tracking-[0.2em] text-accent uppercase">{t.club}</p>
      <h1 className="mt-3 text-5xl font-semibold tracking-tight">{t.app}</h1>
      <p className="mt-2 text-mute">{t.loginTitle}</p>
      <form onSubmit={onSubmit} className="mt-8 flex flex-col gap-4">
        {error ? <Banner kind="error">{error}</Banner> : null}
        <Field label={t.login}>
          <input
            className={fieldClass}
            autoComplete="username"
            value={login}
            onChange={(event) => setLogin(event.target.value)}
          />
        </Field>
        <Field label={t.password}>
          <input
            className={fieldClass}
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
        </Field>
        <Button type="submit" disabled={pending}>
          {t.signIn}
        </Button>
      </form>
      <a href={t.clubUrl} className="mt-8 text-sm text-mute">
        {t.club}
      </a>
    </main>
  );
}
