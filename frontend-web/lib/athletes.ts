/**
 * Linki zawodników ze slugiem (1.7.1): /athletes/<slug> zamiast UUID.
 * Backend zwraca pole `slug` w payloadach zawodnika i przyjmuje oba
 * warianty w /athletes/{slug|uuid}; bez sluga spadamy na id.
 */

const UUID_RE =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: string): boolean {
  return UUID_RE.test(value);
}

/** Href karty zawodnika: slug, gdy jest; inaczej id (stary link z UUID). */
export function athleteHref(slug: string | null | undefined, id: string): string {
  return `/athletes/${slug?.trim() ? slug : id}`;
}

/** Ukryte konto widzi tylko superadmin; reszta list je pomija. */
export function visibleAthletes<T extends { hidden?: boolean }>(
  rows: T[],
  isSuperadmin: boolean,
): T[] {
  return isSuperadmin ? rows : rows.filter((row) => !row.hidden);
}
