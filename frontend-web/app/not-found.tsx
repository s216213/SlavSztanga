import Link from "next/link";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col justify-center px-6 py-12">
      <p className="text-sm font-semibold tracking-[0.14em] text-accent-text">404</p>
      <h1 className="mt-3 text-3xl font-semibold tracking-[-0.03em]">Nie ma takiej strony</h1>
      <p className="mt-3 text-sm leading-relaxed text-mute">Adres nie pasuje do dziennika. Wróć do planu albo na stronę główną.</p>
      <div className="mt-7 flex flex-wrap gap-2.5">
        <Link href="/today" className="inline-flex min-h-12 items-center rounded-xl bg-accent px-4 font-semibold text-on-accent transition-colors hover:bg-[var(--accent-hover)]">
          Dziś
        </Link>
        <Link href="/" className="inline-flex min-h-12 items-center rounded-xl border border-line bg-card px-4 font-semibold transition-colors hover:bg-ink">
          Start
        </Link>
      </div>
    </main>
  );
}
