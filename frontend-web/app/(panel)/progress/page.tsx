import { Suspense } from "react";
import { ProgressScreen } from "@/components/journal";
import { Pending } from "@/components/ui";

export default function Page() {
  return (
    <Suspense fallback={<Pending />}>
      <ProgressScreen />
    </Suspense>
  );
}
