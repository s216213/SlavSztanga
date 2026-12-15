import Link from "next/link";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-screen max-w-lg flex-col justify-center gap-4 px-6">
      <p className="text-sm text-mute">404</p>
      <h1 className="text-4xl font-semibold">Nie ma takiej strony</h1>
      <p className="text-mute">Adres nie pasuje do dziennika. Wróć do planu albo na stronę główną.</p>
      <div className="flex gap-3">
        <Link href="/today" className="inline-flex min-h-11 items-center rounded-xl bg-accent px-4 font-semibold text-on-accent">
          Dziś
        </Link>
        <Link href="/" className="inline-flex min-h-11 items-center rounded-2xl border border-line px-4">
          Start
        </Link>
      </div>
    </main>
  );
}
