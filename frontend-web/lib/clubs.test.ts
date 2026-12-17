import assert from "node:assert/strict";
import test from "node:test";
import { canManageClub, canViewClubPanel, clubRoleHint, clubRoleLabel } from "./clubs.ts";

test("role klubowe mają polskie etykiety i opisy zakresu", () => {
  assert.equal(clubRoleLabel.club_admin, "Admin klubu");
  assert.equal(clubRoleLabel.coach, "Trener");
  assert.match(clubRoleHint("coach"), /tylko swoich zawodników/);
  assert.match(clubRoleHint("club_admin"), /cały klub/);
});

test("panel klubu: trener widzi, zarządza tylko admin klubu i superadmin", () => {
  assert.equal(canViewClubPanel("coach", false), true);
  assert.equal(canViewClubPanel("athlete", false), false);
  assert.equal(canViewClubPanel(null, false), false);
  assert.equal(canViewClubPanel(null, true), true);
  assert.equal(canManageClub("coach", false), false);
  assert.equal(canManageClub("club_admin", false), true);
  assert.equal(canManageClub(null, true), true);
});
