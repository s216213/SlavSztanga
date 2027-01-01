"use client";

import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { Banner, Button, Card, Field, PasswordInput } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";
import type { Session } from "@/lib/types";
import { writeAccess } from "@/lib/api";

export default function ChangePasswordPage() {
  const session = useSession();
  const router = useRouter();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const forced = session.user?.must_change_password ?? false;
  const known = session.status === "ready" && session.user != null;
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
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
        body: JSON.stringify(
          forced
            ? { new_password: next, new_password_confirm: repeat }
            : { current_password: current, new_password: next, new_password_confirm: repeat },
        ),
      });
      writeAccess(result.access_token);
      const me = await session.refreshMe();
      const mode = me.modes.includes("coach") ? "coach" : me.modes[0] ?? "athlete";
      router.replace(homePath(mode));
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setPending(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-md flex-col justify-center px-6">
      <p className="mb-2 text-[30px] font-semibold tracking-[-0.02em]">
        {t.app}
        <span className="text-accent">.</span>
      </p>
      <p className="mb-6 text-xs font-semibold tracking-[0.14em] text-faint uppercase">CKS Slavia · Ruda Śląska</p>
      <Card>
        <h1 className="text-lg font-semibold">{t.changePassword}</h1>
        <p className="mt-1 text-sm text-mute">{forced ? t.firstLoginPassword : t.passwordHint}</p>
        <form onSubmit={onSubmit} className="mt-5 flex flex-col gap-4">
          {error ? <Banner kind="error">{error}</Banner> : null}
          {!known || forced ? null : (
            <Field label={t.currentPassword}>
              <PasswordInput autoComplete="current-password" value={current} onChange={setCurrent} />
            </Field>
          )}
          <Field label={t.newPassword}>
            <PasswordInput autoComplete="new-password" value={next} onChange={setNext} />
          </Field>
          <Field label={t.repeatPassword}>
            <PasswordInput autoComplete="new-password" value={repeat} onChange={setRepeat} />
          </Field>
          <Button type="submit" disabled={pending || !known} className="w-full">
            {t.save}
          </Button>
        </form>
      </Card>
    </main>
  );
}
