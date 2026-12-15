import { AthleteScreen } from "@/components/coach";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return <AthleteScreen id={id} />;
}
