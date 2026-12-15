import { Suspense } from "react";
import { HistoryScreen } from "@/components/journal";
import { Pending } from "@/components/ui";

export default function Page() {
  return (
    <Suspense fallback={<Pending />}>
      <HistoryScreen />
    </Suspense>
  );
}
