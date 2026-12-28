import assert from "node:assert/strict";
import test from "node:test";
import { ROUTES, bottomItems, guardPath, navSections, pathAllowed } from "./routes.ts";
import type { Mode } from "./types.ts";

test("strażnik: zawodnik nie wchodzi na plany, trener nie na admina", () => {
  assert.equal(pathAllowed("athlete", "/plans"), false);
  assert.equal(pathAllowed("athlete", "/today"), true);
  assert.equal(pathAllowed("coach", "/admin"), false);
  assert.equal(pathAllowed("coach", "/dashboard"), true);
  // Karta zawodnika linkuje do historii, rekordów i statystyk tego zawodnika.
  assert.equal(pathAllowed("coach", "/history"), true);
  assert.equal(pathAllowed("coach", "/records"), true);
  assert.equal(pathAllowed("coach", "/progress"), true);
  assert.equal(pathAllowed("admin", "/records"), true);
  assert.equal(pathAllowed("admin", "/progress"), true);
  assert.equal(pathAllowed("admin", "/admin/users"), true);
  assert.equal(pathAllowed("coach", "/readiness"), false);
  assert.equal(guardPath("athlete", "/plans"), "/today");
  assert.equal(guardPath("admin", "/account"), "/account");
});

test("admin ma ranking, zawodników i obecność (nav + guard zgodne)", () => {
  for (const href of ["/ranking", "/athletes", "/attendance"]) {
    assert.equal(pathAllowed("admin", href), true, href);
    const inNav = navSections("admin").flatMap((section) => section.items).some((item) => item.href === href);
    assert.equal(inNav, true, `nav ${href}`);
  }
  assert.ok(bottomItems("admin").some((item) => item.href === "/ranking"));
});

test("jedna tabela: każda pozycja nav/dolnej nawigacji przechodzi guard trybu", () => {
  for (const mode of ["athlete", "coach", "admin"] as Mode[]) {
    for (const item of navSections(mode).flatMap((section) => section.items)) {
      assert.equal(pathAllowed(mode, item.href), true, `${mode} nav ${item.href}`);
    }
    for (const item of bottomItems(mode)) {
      assert.equal(pathAllowed(mode, item.href), true, `${mode} bottom ${item.href}`);
    }
  }
  // Bez duplikatów tras w tabeli.
  assert.equal(new Set(ROUTES.map((route) => route.href)).size, ROUTES.length);
});

test("nazwy spójne: Skrzynka, Profil, Plany, Programy", () => {
  const label = (href: string) => ROUTES.find((route) => route.href === href)?.label;
  assert.equal(label("/notifications"), "Skrzynka");
  assert.equal(label("/account"), "Profil");
  assert.equal(label("/plans"), "Plany");
  assert.equal(label("/programs"), "Programy");
});
