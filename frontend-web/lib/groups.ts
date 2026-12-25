/**
 * Zawodnik w wielu grupach (1.9.1): API zwraca group_ids/group_names
 * (grupa główna pierwsza) obok group_id/group_name dla starszych
 * klientów. Helpery znoszą brak nowych pól (stara odpowiedź API).
 */

export type GroupedAthlete = {
  group_id?: string | null;
  group_name?: string | null;
  group_ids?: string[] | null;
  group_names?: string[] | null;
};

/** Id wszystkich grup zawodnika, główna pierwsza, bez duplikatów. */
export function athleteGroupIds(row: GroupedAthlete): string[] {
  const ids = [...(row.group_ids ?? [])];
  if (row.group_id && !ids.includes(row.group_id)) ids.unshift(row.group_id);
  return [...new Set(ids)];
}

/** Nazwy wszystkich grup zawodnika, główna pierwsza, bez duplikatów. */
export function athleteGroupNames(row: GroupedAthlete): string[] {
  const names = [...(row.group_names ?? [])].filter(Boolean);
  if (row.group_name && !names.includes(row.group_name)) names.unshift(row.group_name);
  return [...new Set(names)];
}

/** Etykieta grup do list: „Cały klub · 65 kg · U20". */
export function athleteGroupsLabel(row: GroupedAthlete): string {
  return athleteGroupNames(row).join(" · ");
}

/** Przełączenie grupy w multi-wyborze; kolejność wyboru = kolejność
 *  listy, pierwsza wybrana zostaje grupą główną. */
export function toggleGroupId(selected: string[], groupId: string): string[] {
  return selected.includes(groupId)
    ? selected.filter((id) => id !== groupId)
    : [...selected, groupId];
}
