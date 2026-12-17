import type { ClubRole } from "./types";

/** Panel klubu (1.3.0): etykiety i reguły ról klubowych po polsku. */

export const clubRoleLabel: Record<ClubRole, string> = {
  club_admin: "Admin klubu",
  coach: "Trener",
  athlete: "Zawodnik",
};

export function clubRoleHint(role: ClubRole): string {
  switch (role) {
    case "club_admin":
      return "Widzi cały klub i zarządza trenerami, grupami oraz zawodnikami.";
    case "coach":
      return "Widzi tylko swoich zawodników i swoje grupy.";
    case "athlete":
      return "Nie ma dostępu do panelu klubu.";
  }
}

/** Czy konto zarządza klubem (admin klubu albo superadmin). */
export function canManageClub(myRole: ClubRole | null | undefined, isSuperadmin: boolean): boolean {
  return isSuperadmin || myRole === "club_admin";
}

/** Czy konto w ogóle widzi panel klubu (personel klubu albo superadmin). */
export function canViewClubPanel(
  myRole: ClubRole | null | undefined,
  isSuperadmin: boolean,
): boolean {
  return isSuperadmin || myRole === "club_admin" || myRole === "coach";
}
