"use client";

/**
 * Słownik ćwiczeń (premium 2.0): pełne CRUD.
 * - lista aktywnych + widok zarchiwizowanych z przywracaniem,
 * - dodawanie i edycja ćwiczenia (nazwa, opis, kategoria, tagi partii
 *   mięśniowych, record_lift, wideo) z walidacją po polsku,
 * - archiwizacja oraz usuwanie trwałe (DELETE /exercises/{id}); przy 409
 *   pokazujemy komunikat backendu i proponujemy archiwizację,
 * - tagi: dodawanie, edycja nazwy (PATCH /tags/{id}), archiwizacja,
 *   przywracanie zarchiwizowanych,
 * - wyszukiwanie i filtry (fraza, kategoria, tagi) jak dotąd.
 */

export { DictionaryScreen } from "./dictionary/screen";
