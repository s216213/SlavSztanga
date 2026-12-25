"use client";

import Link from "next/link";
import { Icon, Initials, Pending, VersionTag } from "@/components/ui";
import { writeView } from "@/lib/api";
import { modes, t } from "@/lib/i18n/pl";
import { offlineTimeLabel } from "@/lib/offline";
import { homePath } from "@/lib/session";
import { useFlags } from "@/lib/flags-context";
import type { Mode } from "@/lib/types";
import { ease, isActive, UnreadBadge, SidebarLink, RailLink } from "./nav";
import { useShell } from "./use-shell";
import { Onboarding } from "@/components/onboarding";
import { themeLabel } from "@/lib/appearance";

export function Shell({ children }: { children: React.ReactNode }) {
  const { flags } = useFlags();
  const {
    session,
    pathname,
    router,
    unread,
    theme,
    viewAs,
    setViewAs,
    sheetOpen,
    paletteOpen,
    setSheetOpen,
    setPaletteOpen,
    paletteQuery,
    setPaletteQuery,
    setPaletteHits,
    paletteIndex,
    setPaletteIndex,
    paletteInputRef,
    online,
    offlineDataAt,
    navSections,
    allItems,
    bottomItems,
    sheetItems,
    sheetActive,
    paletteEntries,
    toggleTheme,
    openPalette,
    paletteSubmit,
    paletteKeys,
  } = useShell();

  if (session.status !== "ready" || !session.user || session.user.must_change_password) {
    return (
      <main className="mx-auto w-full max-w-6xl px-4 py-6">
        <Pending />
      </main>
    );
  }

  const role = modes[session.mode] ?? session.mode;
  const displayName = session.user.display_name || session.user.login;


  const modeSelect = session.modes.length > 1 ? (
    <label className="block">
      <span className="sr-only">Widok</span>
      <select
        className="min-h-12 w-full rounded-2xl border border-line bg-ink px-3 text-sm font-semibold text-paper"
        value={session.mode}
        onChange={(event) => {
          const next = event.target.value as Mode;
          session.setMode(next);
          setSheetOpen(false);
          router.push(homePath(next));
        }}
      >
        {session.modes.map((item) => (
          <option key={item} value={item}>
            {modes[item]}
          </option>
        ))}
      </select>
    </label>
  ) : null;

  const bell = (
    <Link
      href="/notifications"
      className="relative grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-paper transition-colors duration-300 hover:bg-raised"
      aria-label={unread > 0 ? `${t.notifications}: ${unread} nieprzeczytanych` : t.notifications}
    >
      <Icon name="bell" />
      <UnreadBadge unread={unread} className="absolute top-0.5 right-0.5" />
    </Link>
  );

  return (
    <div className="min-h-screen">
      <Onboarding />
      {/* ── Sidebar (desktop ≥1440 px) ─────────────────────────────── */}
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-[232px] flex-col border-r border-line bg-card/70 backdrop-blur-xl min-[1440px]:flex">
        <div className="px-5 pt-6 pb-4">
          <Link href={homePath(session.mode)} className="text-xl font-black tracking-[-0.02em]">
            {t.app}
            <span className="text-accent">.</span>
          </Link>
          <p className="mt-1 text-xs font-semibold tracking-wide text-mute">CKS Slavia · Ruda Śląska</p>
          <p className="mt-0.5 text-[11px] font-semibold tracking-[0.14em] text-faint uppercase">
            {session.mode === "admin" ? "Panel platformy" : session.mode === "athlete" ? "Dziennik zawodnika" : "Panel trenera"}
          </p>
        </div>
        <nav aria-label="Główne" className="scrollbar-none flex-1 overflow-y-auto px-3 pb-4">
          {navSections.map((section) => (
            <div key={section.title} className="mt-4 first:mt-0">
              <p className="px-3 pb-2 text-[11px] font-bold tracking-[0.14em] text-faint uppercase">{section.title}</p>
              <div className="flex flex-col gap-1">
                {section.items.map((item) => (
                  <SidebarLink key={item.href} item={item} pathname={pathname} unread={unread} />
                ))}
              </div>
            </div>
          ))}
        </nav>
        <div className="border-t border-line px-4 py-4">
          {modeSelect ? <div className="mb-3">{modeSelect}</div> : null}
          <div className="flex items-center gap-3">
            <Initials name={displayName} />
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-bold">{displayName}</p>
              <p className="truncate text-xs text-mute">{role}</p>
            </div>
          </div>
          <div className="mt-3 flex items-center justify-between gap-2">
            <VersionTag className="text-[11px] text-faint" />
            <div className="flex gap-1">
              <button
                type="button"
                className="min-h-12 rounded-full px-3 text-xs font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={toggleTheme}
              >
                Motyw: {themeLabel(theme)}
              </button>
              <button
                type="button"
                className="min-h-12 rounded-full px-3 text-xs font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={() => void session.logout()}
              >
                {t.signOut}
              </button>
            </div>
          </div>
        </div>
      </aside>

      {/* ── Rail (tablet 768–1439 px) ──────────────────────────────── */}
      <aside className="fixed inset-y-0 left-0 z-40 hidden w-[84px] flex-col items-center border-r border-line bg-card/70 backdrop-blur-xl md:max-[1439px]:flex">
        <Link
          href={homePath(session.mode)}
          aria-label={`${t.app} — strona główna`}
          className="mt-4 grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-accent text-lg font-black text-on-accent"
        >
          S
        </Link>
        <nav aria-label="Główne" className="scrollbar-none mt-4 flex flex-1 flex-col items-center gap-1 overflow-y-auto px-1 pb-2">
          {allItems.map((item) => (
            <RailLink key={item.href} item={item} pathname={pathname} unread={unread} />
          ))}
        </nav>
        <div className="flex shrink-0 flex-col items-center gap-1 pb-4">
          <span title={`${displayName} · ${role}`}>
            <Initials name={displayName} />
          </span>
          <button
            type="button"
            className="min-h-12 rounded-full px-2 text-[11px] font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
            onClick={() => void session.logout()}
          >
            {t.signOut}
          </button>
        </div>
      </aside>

      {/* ── Treść ──────────────────────────────────────────────────── */}
      <div className="md:max-[1439px]:pl-[84px] min-[1440px]:pl-[232px]">
        <header className="sticky top-0 z-30 border-b border-line bg-ink/80 pt-[env(safe-area-inset-top)] shadow-[0_12px_32px_-24px_rgba(0,0,0,0.9)] backdrop-blur-xl">
          <div className="mx-auto flex min-h-16 w-full max-w-[1200px] items-center gap-2 px-4 sm:px-6 lg:px-10">
            {/* Telefon: marka + rola; tablet/desktop: wyszukiwarka ⌘K. */}
            <div className="min-w-0 md:hidden">
              <Link href={homePath(session.mode)} className="block truncate text-lg leading-tight font-black tracking-[-0.02em]">
                {t.app}
                <span className="text-accent">.</span>
              </Link>
              <p className="truncate text-[11px] font-semibold tracking-wide text-mute uppercase">
                {session.mode === "admin" ? "Platforma" : session.mode === "athlete" ? "Zawodnik" : "Trener"} · {role}
              </p>
            </div>
            <button
              type="button"
              onClick={openPalette}
              className={`hidden min-h-12 w-full max-w-md items-center gap-3 rounded-2xl border border-line bg-card px-4 text-sm text-mute transition-all duration-300 ${ease} hover:border-accent/50 hover:text-paper md:flex`}
              aria-label="Wyszukiwarka globalna (⌘K)"
            >
              <Icon name="search" />
              <span className="flex-1 text-left">Szukaj zawodnika, planu, wydarzenia…</span>
              <kbd className="rounded-md border border-line bg-raised px-1.5 py-0.5 text-[11px] font-bold text-faint">⌘K</kbd>
            </button>
            <div className="ml-auto flex shrink-0 items-center gap-1">
              <button
                type="button"
                onClick={openPalette}
                className="grid min-h-12 min-w-12 place-items-center rounded-full text-paper transition-colors duration-300 hover:bg-raised md:hidden"
                aria-label={t.search}
              >
                <Icon name="search" />
              </button>
              {bell}
              <button
                type="button"
                className="hidden min-h-12 rounded-full px-3 text-sm font-semibold text-mute transition-colors duration-300 hover:bg-raised hover:text-paper md:max-[1439px]:block"
                onClick={toggleTheme}
              >
                Motyw: {themeLabel(theme)}
              </button>
              <button
                type="button"
                onClick={() => setSheetOpen(true)}
                className="shrink-0 rounded-full md:hidden"
                aria-label={`Profil: ${displayName}, ${role}. Otwórz menu „Więcej”`}
              >
                <Initials name={displayName} />
              </button>
            </div>
          </div>
        </header>

        <main
          id="tresc"
          key={pathname}
          className="page-in mx-auto w-full max-w-[1200px] px-4 pt-5 pb-[calc(104px+env(safe-area-inset-bottom))] sm:px-6 sm:pt-6 md:pb-8 lg:px-10"
        >
          {flags.maintenance_mode ? (
            <p className="mb-4 rounded-2xl border border-warn/40 bg-warn/15 px-4 py-3 text-sm font-semibold" role="alert">
              Tryb konserwacji{flags.maintenance_message ? `: ${flags.maintenance_message}` : "."}
              {session.user.role === "superadmin" ? " Jesteś superadminem — panel pozostaje dostępny." : ""}
            </p>
          ) : null}
          {!online && flags.offline ? (
            <p
              className="mb-4 rounded-2xl border border-warn/30 bg-warn/15 px-4 py-3 text-sm font-semibold"
              role="status"
            >
              Tryb offline
              {offlineDataAt
                ? ` — pokazuję ostatnie dane z ${offlineTimeLabel(offlineDataAt)}. Zapisy wrócą po odzyskaniu połączenia.`
                : " — pokazuję ostatnie zapisane dane. Zapisy wrócą po odzyskaniu połączenia."}
            </p>
          ) : null}
          {viewAs ? (
            <p className="mb-4 rounded-2xl border border-warn/30 bg-warn/15 px-4 py-3 text-sm" role="status">
              Podgląd jako zawodnik — tylko odczyt.{" "}
              <button
                type="button"
                className="min-h-12 font-semibold underline"
                onClick={() => {
                  writeView(null);
                  setViewAs(null);
                  const back = session.modes.includes("coach") ? "coach" : "admin";
                  session.setMode(back);
                  router.push(homePath(back));
                }}
              >
                Zakończ
              </button>
            </p>
          ) : null}
          {flags.maintenance_mode && session.user.role !== "superadmin" ? (
            <section className="app-card mx-auto max-w-xl rounded-[28px] border border-line bg-card p-6 text-center">
              <p className="text-2xl font-black">Przerwa techniczna</p>
              <p className="mt-2 text-mute">{flags.maintenance_message || "Platforma jest chwilowo niedostępna. Wróć za chwilę."}</p>
              <button type="button" className="mt-5 min-h-11 rounded-xl border border-line px-4 text-sm font-semibold" onClick={() => void session.logout()}>Wyloguj</button>
            </section>
          ) : children}
        </main>

        <footer className="mx-auto hidden w-full max-w-[1200px] flex-wrap items-center justify-between gap-2 px-4 pb-8 text-xs text-faint sm:px-6 md:flex lg:px-10">
          <span>CKS Slavia · Ruda Śląska</span>
          <VersionTag />
        </footer>
      </div>

      {/* ── Dolna nawigacja (telefon) ──────────────────────────────── */}
      <nav
        aria-label="Główne"
        className="fixed inset-x-0 bottom-0 z-40 border-t border-line bg-card/90 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl md:hidden"
      >
        <div className="mx-auto grid max-w-xl grid-cols-6 px-1">
          {bottomItems.map((item) => {
            const active = isActive(pathname, item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                aria-current={active ? "page" : undefined}
                aria-label={item.badge && unread > 0 ? `${item.label}: ${unread} nieprzeczytanych` : item.label}
                className={`flex min-h-[64px] flex-col items-center justify-center gap-1 px-0.5 py-1.5 text-[11px] leading-tight font-semibold transition-colors duration-300 ${ease} ${
                  active ? "text-accent-text" : "text-mute"
                }`}
              >
                <span
                  className={`relative grid h-8 w-12 place-items-center rounded-full transition-all duration-300 ${ease} ${
                    active ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.85)]" : ""
                  }`}
                >
                  <Icon name={item.icon} />
                  {item.badge ? <UnreadBadge unread={unread} className="absolute -top-1.5 -right-1" /> : null}
                </span>
                <span className="max-w-full truncate">{item.short}</span>
              </Link>
            );
          })}
          <button
            type="button"
            onClick={() => setSheetOpen(true)}
            aria-expanded={sheetOpen}
            aria-label="Więcej sekcji"
            className={`flex min-h-[64px] flex-col items-center justify-center gap-1 px-0.5 py-1.5 text-[11px] leading-tight font-semibold transition-colors duration-300 ${ease} ${
              sheetActive || sheetOpen ? "text-accent-text" : "text-mute"
            }`}
          >
            <span
              className={`grid h-8 w-12 place-items-center rounded-full transition-all duration-300 ${ease} ${
                sheetActive ? "bg-accent text-on-accent shadow-[0_8px_24px_-10px_rgba(212,245,66,0.85)]" : ""
              }`}
            >
              <Icon name="more" />
            </span>
            Więcej
          </button>
        </div>
      </nav>

      {/* ── Arkusz „Więcej" (telefon) ──────────────────────────────── */}
      {sheetOpen ? (
        <div className="fixed inset-0 z-50 md:hidden" role="dialog" aria-modal="true" aria-label="Więcej sekcji">
          <button
            type="button"
            aria-label="Zamknij menu"
            className="fade-in absolute inset-0 h-full w-full bg-black/60 backdrop-blur-sm"
            onClick={() => setSheetOpen(false)}
          />
          <div className="sheet-up absolute inset-x-0 bottom-0 max-h-[86dvh] overflow-y-auto rounded-t-[30px] border-t border-line bg-card px-4 pt-3 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-[0_-24px_64px_-24px_rgba(0,0,0,0.9)]">
            <div aria-hidden className="mx-auto mb-4 h-1.5 w-12 rounded-full bg-line" />
            <div className="mb-4 flex items-center gap-3">
              <Initials name={displayName} />
              <div className="min-w-0 flex-1">
                <p className="truncate text-base font-bold">{displayName}</p>
                <p className="truncate text-sm text-mute">
                  {role} · CKS Slavia · Ruda Śląska
                </p>
              </div>
              <button
                type="button"
                aria-label="Zamknij menu"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-300 hover:bg-raised hover:text-paper"
                onClick={() => setSheetOpen(false)}
              >
                <Icon name="close" />
              </button>
            </div>
            {modeSelect ? <div className="mb-4">{modeSelect}</div> : null}
            <nav aria-label="Pozostałe sekcje" className="flex flex-col gap-1">
              {sheetItems.map((item) => {
                const active = isActive(pathname, item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    aria-current={active ? "page" : undefined}
                    className={`flex min-h-[52px] items-center gap-3 rounded-2xl px-3 text-[15px] font-semibold transition-all duration-300 ${ease} ${
                      active ? "bg-accent text-on-accent" : "text-paper hover:bg-raised"
                    }`}
                  >
                    <Icon name={item.icon} />
                    <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    {item.badge ? <UnreadBadge unread={unread} className={active ? "bg-on-accent text-accent" : ""} /> : null}
                  </Link>
                );
              })}
            </nav>
            <div className="mt-4 flex gap-2 border-t border-line pt-4">
              <button
                type="button"
                className="min-h-12 flex-1 rounded-2xl border border-line text-sm font-semibold transition-colors duration-300 hover:bg-raised"
                onClick={toggleTheme}
              >
                Motyw: {themeLabel(theme)}
              </button>
              <button
                type="button"
                className="min-h-12 flex-1 rounded-2xl border border-line text-sm font-semibold transition-colors duration-300 hover:bg-raised"
                onClick={() => void session.logout()}
              >
                {t.signOut}
              </button>
            </div>
            <p className="mt-4 text-center text-[11px] text-faint">
              <VersionTag />
            </p>
          </div>
        </div>
      ) : null}

      {/* ── Paleta wyszukiwania ⌘K ─────────────────────────────────── */}
      {paletteOpen ? (
        <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-label="Wyszukiwarka globalna">
          <button
            type="button"
            aria-label="Zamknij wyszukiwarkę"
            className="fade-in absolute inset-0 h-full w-full bg-black/60 backdrop-blur-sm"
            onClick={() => setPaletteOpen(false)}
          />
          <div className="palette-in relative mx-auto mt-[max(16px,env(safe-area-inset-top))] w-[calc(100%-24px)] max-w-xl overflow-hidden rounded-[26px] border border-line bg-card shadow-[0_32px_80px_-24px_rgba(0,0,0,0.95)] sm:mt-[10dvh]">
            <form onSubmit={paletteSubmit} className="flex items-center gap-2 border-b border-line px-4">
              <span className="shrink-0 text-mute">
                <Icon name="search" />
              </span>
              <label className="sr-only" htmlFor="palette-search">
                {t.search}
              </label>
              <input
                id="palette-search"
                ref={paletteInputRef}
                className="min-h-14 w-full min-w-0 bg-transparent text-base outline-none"
                placeholder="Szukaj zawodnika, planu, wydarzenia…"
                value={paletteQuery}
                onChange={(event) => {
                  setPaletteQuery(event.target.value);
                  setPaletteIndex(0);
                  if (event.target.value.trim().length < 2) setPaletteHits([]);
                }}
                onKeyDown={paletteKeys}
                autoComplete="off"
                enterKeyHint="search"
              />
              <kbd className="hidden shrink-0 rounded-md border border-line bg-raised px-1.5 py-0.5 text-[11px] font-bold text-faint sm:block">
                ESC
              </kbd>
              <button
                type="button"
                aria-label="Zamknij wyszukiwarkę"
                className="grid min-h-12 min-w-12 shrink-0 place-items-center rounded-full text-mute transition-colors duration-300 hover:bg-raised hover:text-paper sm:hidden"
                onClick={() => setPaletteOpen(false)}
              >
                <Icon name="close" />
              </button>
            </form>
            <div className="max-h-[min(56dvh,480px)] overflow-y-auto p-2" role="listbox" aria-label="Wyniki wyszukiwania">
              {paletteEntries.length === 0 ? (
                <p className="px-3 py-6 text-center text-sm text-mute">{t.noResults}</p>
              ) : (
                paletteEntries.map((entry, index) => (
                  <Link
                    key={`${entry.href}-${entry.label}-${index}`}
                    href={entry.href}
                    role="option"
                    aria-selected={index === paletteIndex}
                    onMouseEnter={() => setPaletteIndex(index)}
                    onClick={() => setPaletteOpen(false)}
                    className={`flex min-h-[52px] items-center gap-3 rounded-2xl px-3 transition-colors duration-200 ${ease} ${
                      index === paletteIndex ? "bg-raised text-paper" : "text-mute"
                    }`}
                  >
                    <span className={index === paletteIndex ? "text-accent-text" : ""}>
                      <Icon name={entry.icon} />
                    </span>
                    <span className="min-w-0 flex-1 truncate text-[15px] font-semibold text-paper">{entry.label}</span>
                    <span className="shrink-0 text-xs text-faint">{entry.hint}</span>
                  </Link>
                ))
              )}
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
