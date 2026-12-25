"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { FormEvent, useEffect, useState } from "react";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { Modal } from "@/components/modal";
import { api } from "@/lib/api";
import { useFeedback } from "@/components/feedback";
import { formatKg } from "@/lib/format";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { WorkoutLog } from "@/lib/types";
import { useAthleteQuery, groupSets } from "./shared";

export function HistoryScreen() {
  const query = useAthleteQuery();
  const feedback = useFeedback();
  const [logs, setLogs] = useState<WorkoutLog[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [clearOpen, setClearOpen] = useState(false);
  const [clearBusy, setClearBusy] = useState(false);

  async function clearAll() {
    setClearBusy(true);
    try {
      const suffix = query ? `&${query}` : "";
      const result = await api<{ deleted: number }>(`/logs?confirm=true${suffix}`, { method: "DELETE" });
      setLogs([]);
      setClearOpen(false);
      feedback.toast(`Usunięto historię treningów (${result.deleted} wpisów)`);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setClearBusy(false);
    }
  }

  async function remove(log: WorkoutLog) {
    const ok = await feedback.confirm(
      `Usunąć wpis z ${log.date}? Serie i komentarze znikną, a statystyki i osiągnięcia zostaną przeliczone.`,
    );
    if (!ok) return;
    try {
      await api(`/logs/${log.id}`, { method: "DELETE" });
      setLogs((prev) => (prev ?? []).filter((row) => row.id !== log.id));
      feedback.toast("Usunięto wpis");
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  useEffect(() => {
    api<WorkoutLog[]>(`/logs${query ? `?${query}` : ""}`)
      .then(setLogs)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [query]);
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!logs) return <Pending />;
  return (
    <div>
      <PageTitle title={t.history} />
      {logs.length > 0 ? (
        <div className="mb-3 flex justify-end">
          <Button tone="danger" onClick={() => setClearOpen(true)}>
            Wyczyść historię
          </Button>
        </div>
      ) : null}
      <Modal
        open={clearOpen}
        onClose={() => setClearOpen(false)}
        title="Wyczyścić historię treningów?"
        hint="Tej operacji nie da się cofnąć."
        icon="history"
      >
        <div className="flex flex-col gap-4">
          <p className="text-sm leading-relaxed text-mute">
            Usuniesz wszystkie wpisy treningów ({logs.length}). Serie i komentarze
            znikną, a statystyki i osiągnięcia zostaną przeliczone. Rekordy i masa
            ciała zostają.
          </p>
          <div className="flex gap-2">
            <Button tone="danger" disabled={clearBusy} onClick={() => void clearAll()}>
              {clearBusy ? "Usuwanie…" : "Usuń wszystkie wpisy"}
            </Button>
            <Button tone="ghost" onClick={() => setClearOpen(false)}>
              Anuluj
            </Button>
          </div>
        </div>
      </Modal>
      <div className="grid gap-3">
        {logs.length === 0 ? <Empty title="Brak wpisów" text="Po pierwszym zapisanym treningu historia pojawi się tutaj." href="/today" action="Przejdź do dziś" /> : null}
        {logs.map((log) => (
          <div key={log.id} className="rounded-2xl border border-line bg-card p-5">
            <Link href={`/history/${log.id}`} className="block">
              <p className="text-xl font-semibold">{log.date}</p>
              <p className="text-mute">
                {log.sets.filter((set) => !set.skipped).length} serii
                {log.wellbeing ? ` · samopoczucie ${log.wellbeing}` : ""}
              </p>
              {log.comments?.length ? <p className="mt-2 text-sm">Komentarz: {log.comments[log.comments.length - 1]?.body}</p> : null}
            </Link>
            <div className="mt-3 flex justify-end">
              <Button tone="danger" onClick={() => void remove(log)}>
                Usuń wpis
              </Button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

export function LogScreen({ id }: { id: string }) {
  const session = useSession();
  const router = useRouter();
  const feedback = useFeedback();
  const [log, setLog] = useState<WorkoutLog | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [comment, setComment] = useState("");
  const [commentError, setCommentError] = useState<string | null>(null);
  const staff = session.modes.includes("coach") || session.modes.includes("admin");
  useEffect(() => {
    api<WorkoutLog>(`/logs/${id}`)
      .then(setLog)
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, [id]);

  async function sendComment(event: FormEvent) {
    event.preventDefault();
    setCommentError(null);
    try {
      await api(`/logs/${id}/comments`, { method: "POST", body: JSON.stringify({ body: comment }) });
      setComment("");
      const fresh = await api<WorkoutLog>(`/logs/${id}`);
      setLog(fresh);
    } catch (err) {
      setCommentError(err instanceof Error ? err.message : t.error);
    }
  }

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!log) return <Pending />;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={log.date} hint={log.notes} />
      <div className="flex justify-end">
        <Button
          tone="danger"
          onClick={() => {
            void (async () => {
              const ok = await feedback.confirm(
                `Usunąć wpis z ${log.date}? Serie i komentarze znikną, a statystyki i osiągnięcia zostaną przeliczone.`,
              );
              if (!ok) return;
              try {
                await api(`/logs/${id}`, { method: "DELETE" });
                feedback.toast("Usunięto wpis");
                router.push("/history");
              } catch (err) {
                setError(err instanceof Error ? err.message : t.error);
              }
            })();
          }}
        >
          Usuń wpis
        </Button>
      </div>
      <div className="grid gap-3">
        {groupSets(log.sets).map((group) => (
          <Card key={`${group.name}-${group.sets[0]?.id}`}>
            <p className="text-lg font-semibold">{group.name}</p>
            {group.sets.map((set) => (
              <p key={set.id} className="text-mute">
                {set.skipped
                  ? `${set.set_index}. ${t.skip}`
                  : `${set.set_index}. ${set.reps} × ${formatKg(set.weight_kg)} kg${set.rpe ? ` · RPE ${set.rpe}` : ""}${set.success === false ? " · nieudana" : ""}`}
              </p>
            ))}
          </Card>
        ))}
      </div>
      <Card>
        <h2 className="mb-2 text-lg font-semibold">Komentarz trenera</h2>
        {(log.comments ?? []).length === 0 ? <p className="text-mute">Brak komentarza.</p> : null}
        {(log.comments ?? []).map((row) => (
          <p key={row.id} className="mt-2 text-sm">
            <span className="font-semibold">{row.author_name}</span>
            <span className="text-mute"> · {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })}</span>
            <br />
            {row.body}
          </p>
        ))}
        {staff ? (
          <form onSubmit={sendComment} className="mt-3 flex flex-col gap-3">
            <Field label="Nowy komentarz" error={commentError}>
              <textarea className={fieldClass} value={comment} onChange={(e) => setComment(e.target.value)} />
            </Field>
            <Button type="submit">Wyślij</Button>
          </form>
        ) : null}
      </Card>
    </div>
  );
}
