"use client";

import { AchievementsScreen } from "@/components/journal";
import { useSession } from "@/lib/session";

export default function Page() {
  const session = useSession();
  return <AchievementsScreen athleteId={session.athlete?.user_id ?? session.user?.id} />;
}
