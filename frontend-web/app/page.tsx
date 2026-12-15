"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { t } from "@/lib/i18n/pl";
import { homePath, useSession } from "@/lib/session";

export default function Home() {
  const session = useSession();
  const router = useRouter();

  useEffect(() => {
    if (session.status === "anon") router.replace("/login");
    if (session.status === "ready" && session.user?.must_change_password) {
      router.replace("/change-password");
    }
    if (session.status === "ready" && session.user && !session.user.must_change_password) {
      router.replace(homePath(session.mode));
    }
  }, [session.status, session.user, session.mode, router]);

  return <main className="p-8 text-mute">{t.loading}</main>;
}
