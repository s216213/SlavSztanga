"use client";

import type { KeyboardEvent } from "react";

/**
 * Zakładki (role=tablist): strzałki ←/→, Home/End i roving tabindex.
 * Użycie: kontener onKeyDown={tabListKeyDown}, przyciski role="tab"
 * z tabIndex={active ? 0 : -1} oraz panel role="tabpanel".
 */
export function tabListKeyDown(event: KeyboardEvent<HTMLElement>) {
  const keys = ["ArrowRight", "ArrowLeft", "Home", "End"];
  if (!keys.includes(event.key)) return;
  const tabs = Array.from(
    event.currentTarget.querySelectorAll<HTMLElement>('[role="tab"]:not([disabled])'),
  );
  if (tabs.length === 0) return;
  const current = tabs.indexOf(document.activeElement as HTMLElement);
  if (current < 0) return;
  event.preventDefault();
  const next =
    event.key === "Home"
      ? 0
      : event.key === "End"
        ? tabs.length - 1
        : (current + (event.key === "ArrowRight" ? 1 : -1) + tabs.length) % tabs.length;
  tabs[next].focus();
  tabs[next].click();
}
