"use client";

/**
 * Komunikacja i powiadomienia weba (Redesign 2026: krem, czerń, czerwień, Inter).
 * Karty kontaktu/wysyłki, historia wysyłek oraz wspólne elementy wiersza
 * skrzynki: ikona i kolor per typ powiadomienia, badge roli, akcje kontekstowe.
 */

export { pushNote, KIND_LABELS, KIND_VISUALS, kindVisual, noteHref, NoteKindIcon, NoteKindBadge, AudienceBadge } from "./messages/kinds";
export type { MessageResult, SentRow } from "./messages/kinds";
export { CoachContactCard, CoachSendPanel } from "./messages/contact";
export { SentHistory, NoteActions } from "./messages/history";
