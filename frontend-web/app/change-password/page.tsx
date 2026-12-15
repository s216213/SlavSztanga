"use client";

import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { Banner, Button, Field, fieldClass } from "@/components/ui";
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
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (next.length < 10) {
      setError(t.passwordHint);
      return;
    }
    setPending(true);
    try {
      const result = await api<Session>("/auth/change-password", {
        method: "POST",
        body: JSON.stringify({ current_password: current, new_password: next }),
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
      <h1 className="text-4xl font-semibold">{t.changePassword}</h1>
      <p className="mt-2 text-mute">{t.passwordHint}</p>
      <form onSubmit={onSubmit} className="mt-8 flex flex-col gap-4">
        {error ? <Banner kind="error">{error}</Banner> : null}
        <Field label={t.currentPassword}>
          <input className={fieldClass} type="password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </Field>
        <Field label={t.newPassword}>
          <input className={fieldClass} type="password" value={next} onChange={(e) => setNext(e.target.value)} />
        </Field>
        <Button type="submit" disabled={pending}>
          {t.save}
        </Button>
      </form>
    </main>
  );
}
