"use client";

import { useState } from "react";
import { tabListKeyDown } from "@/components/tabs";
import { Banner, Empty, PageTitle } from "@/components/ui";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import { PlatformPanel } from "./platform";
import { FlagsEditor } from "./dev/flags-editor";
import { AccountPanel, DataPanel, NotificationsPanel, TasksPanel } from "./dev/panels";
import { PushTest } from "./dev/push";

const TABS = [
  { id: "flags", label: "Flagi" },
  { id: "system", label: "System" },
  { id: "push", label: "Powiadomienia" },
  { id: "tasks", label: "Zadania" },
  { id: "account", label: "Konto" },
  { id: "data", label: "Dane" },
] as const;
type Tab = (typeof TABS)[number]["id"];

/** Dev tools superadmina: minimalne zakładki, szczegóły w modalach. */
export function DevToolsScreen() {
  const session = useSession();
  const [tab, setTab] = useState<Tab>("flags");
  if (session.user && session.user.role !== "superadmin") {
    return (
      <div className="flex flex-col gap-5">
        <PageTitle title={t.devTools} />
        <Empty title="Tylko superadmin" text="Dev tools są dostępne wyłącznie dla konta superadmina platformy." href="/admin" action="Wróć do panelu" />
      </div>
    );
  }
  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.devTools} hint="Flagi, system, powiadomienia, zadania i inspekcja — tylko superadmin." />
      <div className="scrollbar-none flex gap-2 overflow-x-auto" role="tablist" onKeyDown={tabListKeyDown} aria-label="Dev tools">
        {TABS.map((item) => (
          <button
            key={item.id} type="button" role="tab" aria-selected={tab === item.id} tabIndex={tab === item.id ? 0 : -1}
            onClick={() => setTab(item.id)}
            className={`min-h-12 shrink-0 rounded-full px-4 text-sm font-semibold transition ${tab === item.id ? "bg-accent text-on-accent" : "border border-line text-mute hover:text-paper"}`}
          >
            {item.label}
          </button>
        ))}
      </div>
      <div role="tabpanel" aria-label="Wybrana sekcja Dev tools" className="flex flex-col gap-5">
      {tab === "flags" ? <FlagsEditor /> : null}
      {tab === "system" ? <PlatformPanel /> : null}
      {tab === "push" ? (<><PushTest /><NotificationsPanel /></>) : null}
      {tab === "tasks" ? <TasksPanel /> : null}
      {tab === "account" ? <AccountPanel /> : null}
      {tab === "data" ? <DataPanel /> : null}
      </div>
      <Banner kind="warn">Akcje Dev tools działają na żywym backendzie. Reset TEST poza stagingiem archiwizuje tylko nazwane wpisy audytu.</Banner>
    </div>
  );
}
