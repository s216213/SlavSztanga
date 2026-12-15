import { Suspense } from "react";
import { RecordsScreen } from "@/components/journal";
import { Pending } from "@/components/ui";

export default function Page() {
  return (
    <Suspense fallback={<Pending />}>
      <RecordsScreen />
    </Suspense>
  );
}
