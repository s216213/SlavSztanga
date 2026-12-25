"use client";

import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { Banner, Button, Card, Field, PasswordInput, VersionTag, fieldClass } from "@/components/ui";
import { t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";
import { useFlags } from "@/lib/flags-context";

export default function LoginPage() {
  const session = useSession();
  const { flags } = useFlags();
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
      <p className="mb-2 text-[30px] font-black tracking-[-0.02em]">
        {t.app}
        <span className="text-accent">.</span>
      </p>
      <p className="mb-6 text-xs font-semibold tracking-[0.14em] text-faint uppercase">CKS Slavia · Ruda Śląska</p>
      <Card>
        <h1 className="text-lg font-semibold">{t.loginTitle}</h1>
        {flags.maintenance_mode ? <div className="mt-4"><Banner kind="warn">Tryb konserwacji{flags.maintenance_message ? `: ${flags.maintenance_message}` : "."} Zalogować może się tylko superadmin.</Banner></div> : null}
        <form onSubmit={onSubmit} className="mt-5 flex flex-col gap-4">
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
            <PasswordInput autoComplete="current-password" value={password} onChange={setPassword} />
          </Field>
          <Button type="submit" disabled={pending} className="w-full">
            {t.signIn}
          </Button>
        </form>
      </Card>
      <div className="mt-6 flex items-center justify-between gap-3 text-sm text-mute">
        <a href={t.clubUrl}>{t.club}</a>
        <VersionTag className="text-xs text-faint" />
      </div>
    </main>
  );
}
