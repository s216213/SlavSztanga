"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { Note, NoteAudience, NoteUnread } from "@/lib/types";
import { AUDIENCE_LABELS } from "./shared";
import type { AudienceFilter } from "./shared";

export function useNotifications() {
  const { mode } = useSession();
  const feedback = useFeedback();
  const [rows, setRows] = useState<Note[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [filter, setFilter] = useState<"all" | "unread" | "requests">("all");
  const [roleFilter, setRoleFilter] = useState<AudienceFilter>("all");
  const [unreadCounts, setUnreadCounts] = useState<NoteUnread | null>(null);
  const [loading, setLoading] = useState(false);
  const loadSeq = useRef(0);
  const load = useCallback(() => {
    const seq = ++loadSeq.current;
    const path = roleFilter === "all" ? "/notifications" : `/notifications?audience=${roleFilter}`;
    api<{ notifications: Note[]; unread?: NoteUnread }>(path)
      .then((data) => {
        if (seq !== loadSeq.current) return;
        setRows(data.notifications);
        setError(null);
        if (data.unread) {
          setUnreadCounts(data.unread);
          return;
        }
        // Starsze API bez liczników per rola: policz z wierszy, a przy filtrze
        // roli zaktualizuj tylko tę rolę (druga zostaje z poprzedniego pobrania).
        const scopedUnread = data.notifications.filter((row) => !row.read_at);
        if (roleFilter === "all") {
          setUnreadCounts({
            athlete: scopedUnread.filter((row) => row.audience === "athlete").length,
            coach: scopedUnread.filter((row) => row.audience === "coach").length,
            total: scopedUnread.length,
          });
        } else {
          setUnreadCounts((prev) => {
            const base = prev ?? { athlete: 0, coach: 0, total: 0 };
            return {
              ...base,
              [roleFilter]: scopedUnread.length,
              total: Math.max(scopedUnread.length, base.total - (base[roleFilter] - scopedUnread.length)),
            };
          });
        }
      })
      .catch((err: unknown) => {
        if (seq === loadSeq.current) setError(err instanceof Error ? err.message : t.error);
      })
      .finally(() => {
        if (seq === loadSeq.current) setLoading(false);
      });
  }, [roleFilter]);
  useEffect(load, [load]);

  function dropUnread(audience: NoteAudience | undefined) {
    setUnreadCounts((prev) =>
      prev
        ? {
            athlete: Math.max(0, prev.athlete - (audience === "athlete" ? 1 : 0)),
            coach: Math.max(0, prev.coach - (audience === "coach" ? 1 : 0)),
            total: Math.max(0, prev.total - 1),
          }
        : prev,
    );
  }

  async function readAll() {
    try {
      const body = roleFilter === "all" ? "{}" : JSON.stringify({ audience: roleFilter });
      await api("/notifications/read", { method: "POST", body });
      setRows((current) => current?.map((row) => ({ ...row, read_at: row.read_at ?? new Date().toISOString() })) ?? null);
      setUnreadCounts((prev) => {
        if (!prev) return prev;
        if (roleFilter === "all") return { athlete: 0, coach: 0, total: 0 };
        return { ...prev, [roleFilter]: 0, total: Math.max(0, prev.total - prev[roleFilter]) };
      });
      feedback.toast(
        roleFilter === "all"
          ? "Oznaczono wszystkie jako przeczytane"
          : `Oznaczono powiadomienia roli „${AUDIENCE_LABELS[roleFilter]}” jako przeczytane`,
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  async function deleteOne(row: Note) {
    setRows((current) => current?.filter((item) => item.id !== row.id) ?? null);
    if (!row.read_at) dropUnread(row.audience);
    try {
      await api(`/notifications/${row.id}`, { method: "DELETE" });
      feedback.toast("Usunięto powiadomienie", () => {
        void api(`/notifications/${row.id}/restore`, { method: "POST", body: "{}" }).then(load);
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
      load();
    }
  }
  async function deleteRead() {
    const scope = roleFilter === "all" ? "wszystkie przeczytane powiadomienia" : `przeczytane powiadomienia roli „${AUDIENCE_LABELS[roleFilter]}”`;
    if (!window.confirm(`Usunąć ${scope}?`)) return;
    try {
      const body = roleFilter === "all" ? "{}" : JSON.stringify({ audience: roleFilter });
      const result = await api<{ deleted: number }>("/notifications/delete-read", { method: "POST", body });
      setRows((current) => current?.filter((row) => !row.read_at) ?? null);
      feedback.toast(`Usunięto przeczytane powiadomienia: ${result.deleted}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  async function readOne(row: Note) {
    if (row.read_at) return;
    try {
      await api("/notifications/read", { method: "POST", body: JSON.stringify({ ids: [row.id] }) });
      setRows((current) => current?.map((item) => (item.id === row.id ? { ...item, read_at: new Date().toISOString() } : item)) ?? null);
      dropUnread(row.audience);
    } catch {
      // oznaczenie pojedynczego powiadomienia jest best-effort
    }
  }
  return {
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
  };
}
