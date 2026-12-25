"use client";

import Link from "next/link";
import { useState } from "react";
import { Banner, Button, Icon, Pending } from "@/components/ui";
import { AudienceBadge, CoachContactCard, CoachSendPanel, NoteActions, NoteKindBadge, NoteKindIcon, SentHistory, noteHref } from "@/components/messages";
import { groupNotes, relativeTimePl } from "@/lib/notifications";
import { t } from "@/lib/i18n/pl";
import type { NoteUnread } from "@/lib/types";
import { SwipeToDelete, AUDIENCE_LABELS } from "./shared";
import { useNotifications } from "./use-notifications";

export function NotificationsScreen() {
  const [tab, setTab] = useState<"send" | "inbox" | "history">("inbox");
  const {
    mode,
    rows,
    error,
    setError,
    filter,
    setFilter,
    roleFilter,
    setRoleFilter,
    unreadCounts,
    loading,
    setLoading,
    load,
    readAll,
    deleteOne,
    deleteRead,
    readOne,
  } = useNotifications();
  if (error && !rows) {
    return (
      <div className="flex flex-col gap-4">
        <Banner kind="error">{error}</Banner>
        <div>
          <Button
            tone="line"
            onClick={() => {
              setError(null);
              setLoading(true);
              load();
            }}
          >
            <Icon name="refresh" />
            Spróbuj ponownie
          </Button>
        </div>
      </div>
    );
  }
  if (!rows) return <Pending />;
  const requestKinds = ["plan_request", "presence", "question"];
  const visible = rows.filter((row) =>
    tab === "history" && mode === "athlete"
      ? Boolean(row.read_at)
      : filter === "unread" ? !row.read_at : filter === "requests" ? requestKinds.includes(row.kind) : true,
  );
  const unread = rows.filter((row) => !row.read_at).length;
  const requests = rows.filter((row) => requestKinds.includes(row.kind) && !row.read_at).length;
  const counts: NoteUnread = unreadCounts ?? {
    athlete: rows.filter((row) => !row.read_at && row.audience === "athlete").length,
    coach: rows.filter((row) => !row.read_at && row.audience === "coach").length,
    total: unread,
  };
  const roleOptions = [
    ["all", "Wszystkie", counts.total],
    ["athlete", AUDIENCE_LABELS.athlete, counts.athlete],
    ["coach", AUDIENCE_LABELS.coach, counts.coach],
  ] as const;
  const typeOptions = [
    ["all", "Wszystkie typy", rows.length],
    ["unread", "Nieprzeczytane", unread],
    ["requests", "Zgłoszenia zawodników", requests],
  ] as const;
  return (
    <div className="flex flex-col gap-5">
      {/* Nagłówek skrzynki: ciemny panel, limonkowa poświata, liczniki ról. */}
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span
          aria-hidden
          className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl"
        />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Skrzynka
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
              {t.notifications}
            </h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              {mode === "athlete"
                ? "Twoja osobista skrzynka — widzisz tylko powiadomienia swojego konta."
                : "Zgłoszenia zawodników i powiadomienia Twojego konta. Każdy widzi tylko własne."}
            </p>
          </div>
          <dl className="flex items-stretch gap-2.5" aria-label="Nieprzeczytane powiadomienia">
            {(
              [
                ["Nieprzeczytane", counts.total, true],
                [AUDIENCE_LABELS.athlete, counts.athlete, false],
                [AUDIENCE_LABELS.coach, counts.coach, false],
              ] as const
            ).map(([label, value, hero]) => (
              <div
                key={label}
                className={`min-w-[76px] rounded-2xl border px-3.5 py-3 text-center backdrop-blur ${
                  hero
                    ? "border-accent/40 bg-accent/10 shadow-[0_14px_32px_-18px_rgba(212,245,66,0.9)]"
                    : "border-line bg-ink/50"
                }`}
              >
                <dd
                  className={`text-2xl leading-none font-black tracking-tight tabular-nums ${
                    hero && value > 0 ? "text-accent-text" : ""
                  }`}
                >
                  {value}
                </dd>
                <dt className="mt-1.5 text-[10px] font-bold tracking-[0.14em] text-mute uppercase">
                  {label}
                </dt>
              </div>
            ))}
          </dl>
        </div>
      </header>

      <div className="grid grid-cols-3 gap-1 rounded-2xl border border-line bg-ink p-1" role="tablist" aria-label="Sekcje powiadomień">
        {([["send", "Wysyłka"], ["inbox", "Skrzynka"], ["history", "Historia"]] as const).map(([key, label]) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => setTab(key)}
            className={`inline-flex min-h-11 items-center justify-center rounded-xl px-2 text-sm font-bold transition ${tab === key ? "bg-accent text-on-accent" : "text-mute hover:bg-raised hover:text-paper"}`}>
            {label}{key === "inbox" && unread > 0 ? ` (${unread})` : ""}
          </button>
        ))}
      </div>
      {tab === "send" ? (mode === "athlete" ? <CoachContactCard /> : <CoachSendPanel />) : null}

      {error ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}

      {tab !== "send" && !(tab === "history" && mode !== "athlete") ? (<>
      {/* Pasek filtrów: rola (segmented) + typ + akcje zbiorcze. */}
      <div className="rounded-[24px] border border-line bg-[linear-gradient(160deg,var(--raised),var(--card)_55%)] p-3 shadow-[0_16px_40px_-28px_rgba(0,0,0,0.7)] sm:p-4">
        <div className="flex flex-wrap items-center gap-3">
          <div
            className="grid w-full grid-cols-3 gap-1 rounded-2xl border border-line bg-ink p-1 sm:w-auto sm:min-w-[380px]"
            role="group"
            aria-label="Filtr roli powiadomień"
          >
            {roleOptions.map(([key, label, count]) => {
              const active = roleFilter === key;
              return (
                <button
                  key={key}
                  type="button"
                  aria-pressed={active}
                  aria-label={`${label} — nieprzeczytanych: ${count}`}
                  onClick={() => {
                    if (key !== roleFilter) setLoading(true);
                    setRoleFilter(key);
                  }}
                  className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-2 text-sm font-bold whitespace-nowrap transition-all duration-200 sm:px-4 ${
                    active
                      ? "bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]"
                      : "text-mute hover:bg-raised hover:text-paper"
                  }`}
                >
                  {label}
                  <span
                    aria-hidden
                    className={`grid min-h-5 min-w-5 place-items-center rounded-full px-1 text-[11px] leading-none font-black tabular-nums ${
                      active
                        ? "bg-on-accent/15 text-on-accent"
                        : count > 0
                          ? "bg-accent text-on-accent"
                          : "bg-raised text-faint"
                    }`}
                  >
                    {count > 99 ? "99+" : count}
                  </span>
                </button>
              );
            })}
          </div>
          {loading ? (
            <span className="inline-flex items-center gap-2 text-sm text-mute" role="status">
              <span aria-hidden className="h-2 w-2 animate-pulse rounded-full bg-accent" />
              Ładowanie…
            </span>
          ) : null}
          <div className="flex flex-wrap items-center gap-1.5 sm:ml-auto">
            <Button tone="line" disabled={unread === 0} onClick={() => void readAll()}>
              <Icon name="checkCheck" />
              {t.markAll}
            </Button>
            <button
              type="button"
              onClick={() => {
                setLoading(true);
                load();
              }}
              className="inline-flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-semibold text-mute transition hover:bg-raised hover:text-paper"
            >
              <Icon name="refresh" />
              Odśwież
            </button>
            <button
              type="button"
              disabled={!rows.some((row) => row.read_at)}
              onClick={() => void deleteRead()}
              className="inline-flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-semibold text-mute transition hover:bg-danger/10 hover:text-danger disabled:opacity-40 disabled:hover:bg-transparent disabled:hover:text-mute"
            >
              <Icon name="trash" />
              Usuń przeczytane
            </button>
          </div>
        </div>
        <div className="mt-3 flex flex-wrap gap-2" role="group" aria-label="Filtr typu powiadomień">
          {typeOptions.map(([key, label, count]) => {
            const active = filter === key;
            return (
              <button
                key={key}
                type="button"
                aria-pressed={active}
                onClick={() => setFilter(key)}
                className={`inline-flex min-h-10 items-center gap-2 rounded-full border px-3.5 text-[13px] font-bold transition-all duration-200 ${
                  active
                    ? "border-accent/60 bg-accent/15 text-accent-text shadow-[0_10px_24px_-16px_rgba(212,245,66,0.9)]"
                    : "border-line text-mute hover:border-accent/40 hover:text-paper"
                }`}
              >
                {label}
                <span
                  aria-hidden
                  className={`rounded-full px-1.5 py-0.5 text-[11px] leading-none font-black tabular-nums ${
                    active ? "bg-accent text-on-accent" : "bg-raised text-faint"
                  }`}
                >
                  {count}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      {visible.length === 0 ? (
        <div className="rounded-[28px] border border-dashed border-line bg-card/60 px-6 py-12 text-center sm:py-16">
          <span
            aria-hidden
            className="mx-auto grid h-16 w-16 place-items-center rounded-[22px] border border-accent/40 bg-accent/10 text-accent-text shadow-[0_16px_36px_-18px_rgba(212,245,66,0.9)]"
          >
            <Icon name={filter === "unread" && rows.length > 0 ? "checkCheck" : "notifications"} />
          </span>
          <p className="mt-5 text-xl font-black tracking-[-0.02em]">
            {filter === "unread" && rows.length > 0 ? "Wszystko przeczytane" : "Brak powiadomień"}
          </p>
          <p className="mx-auto mt-2 max-w-md text-sm leading-relaxed text-mute">
            {filter === "unread" && rows.length > 0
              ? "Skrzynka jest czysta — nowe powiadomienia pojawią się tutaj i jako push w aplikacji."
              : filter === "requests"
                ? "Gdy zawodnik poprosi o plan albo zgłosi obecność, zobaczysz to tutaj i dostaniesz push w aplikacji trenera."
                : roleFilter !== "all"
                  ? `Brak powiadomień dla roli „${AUDIENCE_LABELS[roleFilter]}” w wybranym widoku.`
                  : "Nowe plany, komentarze i zgłoszenia pojawią się tutaj."}
          </p>
          <Link
            href={mode === "athlete" ? "/today" : "/plans"}
            className="mt-6 inline-flex min-h-11 items-center gap-2 rounded-xl bg-accent px-5 text-sm font-bold text-on-accent shadow-[0_12px_28px_-12px_rgba(212,245,66,0.9)] transition hover:bg-[var(--accent-hover)]"
          >
            {mode === "athlete" ? "Przejdź do treningu" : "Przejdź do planów"}
            <Icon name="arrowRight" />
          </Link>
        </div>
      ) : null}

      {groupNotes(visible).map((group) => {
        const groupUnread = group.notes.filter((row) => !row.read_at).length;
        return (
          <section key={group.label} aria-label={`Powiadomienia: ${group.label}`}>
            <div className="mb-3 flex items-center gap-3 px-1">
              <h2 className="text-xs font-black tracking-[0.2em] text-mute uppercase">{group.label}</h2>
              <span className="rounded-full bg-raised px-2 py-0.5 text-[11px] font-black text-mute tabular-nums">
                {group.notes.length}
              </span>
              {groupUnread > 0 ? (
                <span className="text-xs font-bold text-accent-text">
                  {groupUnread} {groupUnread === 1 ? "nowe" : "nowych"}
                </span>
              ) : null}
              <span aria-hidden className="h-px flex-1 bg-[linear-gradient(90deg,var(--line),transparent)]" />
            </div>
            <div className="divide-y divide-line/70 overflow-hidden rounded-[24px] border border-line bg-card shadow-[0_20px_48px_-32px_rgba(0,0,0,0.85)]">
              {group.notes.map((row, index) => {
                const isUnread = !row.read_at;
                return (
                  <SwipeToDelete key={row.id} onDelete={() => void deleteOne(row)}>
                    <article
                      className={`note-in relative flex gap-3.5 p-4 transition-colors duration-200 sm:gap-4 sm:p-5 ${
                        isUnread
                          ? "bg-[linear-gradient(120deg,rgba(212,245,66,0.07),transparent_55%)]"
                          : "hover:bg-raised/40"
                      }`}
                      style={{ animationDelay: `${Math.min(index, 8) * 45}ms` }}
                    >
                      {isUnread ? (
                        <span
                          aria-hidden
                          className="absolute inset-y-0 left-0 w-[3px] bg-[linear-gradient(180deg,var(--accent),rgba(212,245,66,0.25))]"
                        />
                      ) : null}
                      <NoteKindIcon kind={row.kind} unread={isUnread} />
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <NoteKindBadge kind={row.kind} />
                          {row.audience ? <AudienceBadge audience={row.audience} /> : null}
                          {isUnread ? (
                            <span className="inline-flex items-center gap-1.5 rounded-full bg-accent px-2.5 py-1 text-[11px] font-black tracking-wide text-on-accent uppercase">
                              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-on-accent" />
                              Nowe
                            </span>
                          ) : null}
                          <time
                            dateTime={row.created_at}
                            className={`ml-auto shrink-0 pl-2 text-xs whitespace-nowrap tabular-nums ${
                              isUnread ? "font-bold text-accent-text" : "text-faint"
                            }`}
                            title={new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}
                          >
                            {relativeTimePl(row.created_at)}
                          </time>
                        </div>
                        <h3
                          className={`mt-2.5 text-[15px] leading-snug tracking-[-0.01em] break-words sm:text-base ${
                            isUnread ? "font-extrabold" : "font-semibold text-paper/85"
                          }`}
                        >
                          {row.title}
                        </h3>
                        {row.body ? (
                          <p className="mt-1 text-sm leading-relaxed break-words whitespace-pre-wrap text-mute">
                            {row.body}
                          </p>
                        ) : null}
                        <NoteActions note={row} />
                        <div className="mt-3.5 flex flex-wrap items-center gap-2 border-t border-line/60 pt-3">
                          <Link
                            href={noteHref(row)}
                            onClick={() => void readOne(row)}
                            className="inline-flex min-h-10 items-center gap-1.5 rounded-xl bg-accent px-3.5 text-[13px] font-bold text-on-accent shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)] transition-all duration-200 hover:bg-[var(--accent-hover)] hover:-translate-y-px active:translate-y-0"
                          >
                            Otwórz
                            <Icon name="arrowRight" />
                          </Link>
                          {isUnread ? (
                            <button
                              type="button"
                              onClick={() => void readOne(row)}
                              aria-label="Oznacz jako przeczytane"
                              className="inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-line bg-raised/50 px-3.5 text-[13px] font-bold text-paper transition hover:border-accent/50 hover:text-accent-text"
                            >
                              <Icon name="check" />
                              Przeczytane
                            </button>
                          ) : null}
                          <span className="ml-auto hidden items-center text-xs text-faint lg:inline-flex">
                            Przesuń w lewo, aby usunąć
                          </span>
                          <button
                            type="button"
                            onClick={() => void deleteOne(row)}
                            aria-label={`Usuń powiadomienie: ${row.title}`}
                            className="inline-flex min-h-10 items-center gap-1.5 rounded-xl px-3 text-[13px] font-bold text-mute transition hover:bg-danger/10 hover:text-danger lg:ml-0"
                          >
                            <Icon name="trash" />
                            Usuń
                          </button>
                        </div>
                      </div>
                    </article>
                  </SwipeToDelete>
                );
              })}
            </div>
          </section>
        );
      })}
      </>) : null}
      {tab === "history" && mode !== "athlete" ? <SentHistory /> : null}
    </div>
  );
}
