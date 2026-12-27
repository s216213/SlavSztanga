import Link from "next/link";

export default function NotFound() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col justify-center px-6 py-12">
      <p className="text-sm font-black tracking-[0.18em] text-accent-text">404</p>
      <h1 className="mt-3 text-4xl font-black tracking-[-0.03em] sm:text-5xl">Nie ma takiej strony</h1>
      <p className="mt-3 text-base leading-relaxed text-mute">Adres nie pasuje do dziennika. Wróć do planu albo na stronę główną.</p>
      <div className="mt-7 flex flex-wrap gap-2.5">
        <Link href="/today" className="inline-flex min-h-12 items-center rounded-full bg-accent px-6 font-bold text-on-accent shadow-[var(--shadow-accent)] transition-colors hover:bg-[var(--accent-hover)] active:scale-[0.98]">
          Dziś
        </Link>
        <Link href="/" className="inline-flex min-h-12 items-center rounded-full border border-line bg-card px-6 font-bold transition-colors hover:bg-ink active:bg-raised">
          Start
        </Link>
      </div>
    </main>
  );
}
