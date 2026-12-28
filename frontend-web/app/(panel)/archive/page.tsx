"use client";

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Banner, Button, Card, Empty, Icon, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { useSession } from "@/lib/session";
import type { Exercise, PlanListItem, Tag, User } from "@/lib/types";

type Assignment = { id: string; plan_name: string; display_name: string; date: string };
type ArchivedAchievement = { id: string; name: string; archived: boolean };

/** Liczba usuniętych z odpowiedzi purge-all (kształt backendu może się różnić). */
function purgedCount(data: unknown): number | null {
  if (!data || typeof data !== "object") return null;
  const record = data as Record<string, unknown>;
  for (const key of ["deleted", "purged", "count", "total", "removed"]) {
    if (typeof record[key] === "number") return record[key] as number;
  }
  const nested = record.counts ?? record.deleted_by_kind;
  if (nested && typeof nested === "object") {
    const values = Object.values(nested as Record<string, unknown>).filter(
      (value): value is number => typeof value === "number",
    );
    if (values.length) return values.reduce((sum, value) => sum + value, 0);
  }
  return null;
}

export default function ArchivePage() {
  const feedback = useFeedback();
  const session = useSession();
  const isSuperadmin = session.user?.role === "superadmin";
  const [error, setError] = useState<string | null>(null);
  const [plans, setPlans] = useState<PlanListItem[] | null>(null);
  const [users, setUsers] = useState<User[]>([]);
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [tags, setTags] = useState<Tag[]>([]);
  const [assignments, setAssignments] = useState<Assignment[]>([]);
  const [achievements, setAchievements] = useState<ArchivedAchievement[]>([]);
  const [purgeOpen, setPurgeOpen] = useState(false);
  const [purging, setPurging] = useState(false);
  // Sekcje, których nie udało się wczytać: licznik jest wtedy dolnym
  // oszacowaniem („co najmniej"), a nie fałszywie dokładną liczbą.
  const [failedSections, setFailedSections] = useState<string[]>([]);

  function load() {
    const sections = [
      ["plany", () => api<PlanListItem[]>("/plans?archived=true")],
      ["konta", () => api<{ users: User[] }>("/admin/users?archived=true")],
      ["ćwiczenia", () => api<Exercise[]>("/exercises?include_archived=true")],
      ["tagi", () => api<Tag[]>("/tags?include_archived=true")],
      ["przypisania", () => api<{ assignments: Assignment[] }>("/assignments?archived=true")],
      ["osiągnięcia", () => api<{ achievements: ArchivedAchievement[] }>("/admin/achievements?include_archived=true")],
    ] as const;
    return Promise.allSettled(sections.map(([, run]) => run())).then((results) => {
      const failed: string[] = [];
      results.forEach((result, index) => {
        if (result.status === "rejected") failed.push(sections[index][0]);
      });
      setFailedSections(failed);
      const value = <T,>(index: number, fallback: T): T =>
        results[index].status === "fulfilled" ? (results[index].value as T) : fallback;
      setPlans(value<PlanListItem[]>(0, []));
      setUsers(value<{ users: User[] }>(1, { users: [] }).users);
      setExercises(value<Exercise[]>(2, []).filter((item) => item.archived));
      setTags(value<Tag[]>(3, []).filter((item) => item.archived));
      setAssignments(value<{ assignments: Assignment[] }>(4, { assignments: [] }).assignments);
      setAchievements(
        value<{ achievements: ArchivedAchievement[] }>(5, { achievements: [] }).achievements.filter(
          (item) => item.archived,
        ),
      );
      if (failed.length === sections.length) {
        throw new Error("Nie udało się wczytać archiwum.");
      }
    });
  }

  useEffect(() => {
    load().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  const [confirmDelete, setConfirmDelete] = useState<{ kind: string; id: string; label: string } | null>(null);
  const [typed, setTyped] = useState("");

  async function removePermanent() {
    if (!confirmDelete || typed.trim() !== confirmDelete.label) return;
    try {
      await api(`/admin/archive/${confirmDelete.kind}/${confirmDelete.id}`, { method: "DELETE" });
      feedback.toast("Usunięto na stałe");
      setConfirmDelete(null);
      setTyped("");
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
      setConfirmDelete(null);
      setTyped("");
      await load().catch(() => undefined);
    }
  }

  async function purgeAll() {
    setPurging(true);
    try {
      const result = await api<unknown>("/admin/archive/purge-all", { method: "POST", body: "{}" });
      const count = purgedCount(result);
      setPurgeOpen(false);
      feedback.toast(
        count != null
          ? `Usunięto na stałe zarchiwizowane pozycje: ${count}`
          : "Usunięto na stałe wszystkie zarchiwizowane pozycje",
      );
      await load();
    } catch (err) {
      const message = err instanceof Error ? err.message : t.error;
      setError(message);
      feedback.toast(message);
    } finally {
      setPurging(false);
    }
  }

  function deleteButton(kind: string, id: string, label: string) {
    // Trwałe usuwanie wyłącznie superadmin (jak „Usuń wszystko").
    if (!isSuperadmin) return null;
    return (
      <Button
        tone="danger"
        onClick={() => {
          setConfirmDelete({ kind, id, label });
          setTyped("");
        }}
      >
        Usuń na stałe
      </Button>
    );
  }

  async function restore(path: string) {
    try {
      await api(path, { method: "POST" });
      feedback.toast("Przywrócono");
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (!plans && !error) return <Pending />;
  if (!plans) return <Banner kind="error">{error}</Banner>;
  const total = plans.length + users.length + exercises.length + tags.length + assignments.length + achievements.length;
  const incomplete = failedSections.length > 0;
  const empty = total === 0 && !incomplete;
  const breakdown = [
    ["konta", users.length],
    ["plany", plans.length],
    ["przypisania", assignments.length],
    ["ćwiczenia", exercises.length],
    ["tagi", tags.length],
    ["osiągnięcia", achievements.length],
  ].filter(([, count]) => (count as number) > 0);

  return (
    <div className="flex flex-col gap-4">
      <PageTitle
        title={t.archiveList}
        hint="Zarchiwizowane dane da się przywrócić albo usunąć na stałe (tylko superadmin)."
        action={
          isSuperadmin ? (
            <Button tone="danger" disabled={empty || incomplete} onClick={() => setPurgeOpen(true)}>
              <Icon name="trash" />
              Usuń wszystko
            </Button>
          ) : undefined
        }
      />
      <div className="flex items-start gap-3 rounded-[24px] border border-accent/30 bg-accent/5 px-4 py-3.5 sm:px-5">
        <span aria-hidden className="grid h-10 w-10 shrink-0 place-items-center rounded-xl border border-accent/40 bg-accent/15 text-accent-text">
          <Icon name="archive" />
        </span>
        <p className="text-sm leading-relaxed text-mute">
          <strong className="text-paper">Archiwum czyści się samo:</strong> zarchiwizowane pozycje
          usuwają się automatycznie po <strong className="text-paper">30 dniach</strong> od
          zarchiwizowania. Do tego czasu możesz je przywrócić; usunięcie na stałe przed terminem
          jest nieodwracalne.
        </p>
      </div>
      {error ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}
      {incomplete ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="warn">
              Nie udało się wczytać części archiwum ({failedSections.join(", ")}). Widocznych pozycji: co
              najmniej {total} — licznik może być wyższy. „Usuń wszystko” jest wstrzymane do pełnego wczytania.
            </Banner>
          </div>
          <Button tone="line" onClick={() => void load().catch((err: unknown) => setError(err instanceof Error ? err.message : t.error))}>
            Spróbuj ponownie
          </Button>
        </div>
      ) : null}
      <div className="grid gap-3 sm:grid-cols-2">
        {empty ? (
          <Empty
            title="Archiwum jest puste"
            text="Zarchiwizowane konta, plany, tagi i ćwiczenia pojawią się tutaj i znikną same po 30 dniach."
          />
        ) : null}
        {users.map((user) => (
          <Card key={user.id}>
            <p className="font-semibold">Konto · {user.display_name}</p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/admin/users/${user.id}/restore`)}>{t.restore}</Button>
              {deleteButton("user", user.id, user.display_name)}
            </div>
          </Card>
        ))}
        {plans.map((plan) => (
          <Card key={plan.id}>
            <p className="font-semibold">Plan · {plan.name}</p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/plans/${plan.id}/restore`)}>{t.restore}</Button>
              {deleteButton("plan", plan.id, plan.name)}
            </div>
          </Card>
        ))}
        {assignments.map((row) => (
          <Card key={row.id}>
            <p className="font-semibold">
              Przypisanie · {row.plan_name} · {row.display_name} · {row.date}
            </p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/assignments/${row.id}/restore`)}>{t.restore}</Button>
              {deleteButton("assignment", row.id, row.plan_name)}
            </div>
          </Card>
        ))}
        {exercises.map((exercise) => (
          <Card key={exercise.id}>
            <p className="font-semibold">Ćwiczenie · {exercise.name}</p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/exercises/${exercise.id}/restore`)}>{t.restore}</Button>
              {deleteButton("exercise", exercise.id, exercise.name)}
            </div>
          </Card>
        ))}
        {tags.map((tag) => (
          <Card key={tag.id}>
            <p className="font-semibold">Tag · {tag.name}</p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/tags/${tag.id}/restore`)}>{t.restore}</Button>
              {deleteButton("tag", tag.id, tag.name)}
            </div>
          </Card>
        ))}
        {achievements.map((row) => (
          <Card key={row.id}>
            <p className="font-semibold">Osiągnięcie · {row.name}</p>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => void restore(`/admin/achievements/${row.id}/restore`)}>{t.restore}</Button>
              {deleteButton("achievement", row.id, row.name)}
            </div>
          </Card>
        ))}
      </div>

      <Modal
        open={confirmDelete != null}
        onClose={() => {
          setConfirmDelete(null);
          setTyped("");
        }}
        icon="trash"
        title={confirmDelete ? `Usunąć na stałe: ${confirmDelete.label}?` : "Usunąć na stałe?"}
        hint="Tej operacji nie da się cofnąć."
      >
        {confirmDelete ? (
          <form
            className="grid gap-4"
            onSubmit={(event) => {
              event.preventDefault();
              void removePermanent();
            }}
          >
            <p className="text-sm leading-relaxed text-mute">
              Aby potwierdzić, wpisz dokładnie nazwę: <strong className="text-paper">{confirmDelete.label}</strong>
            </p>
            <input
              className={`${fieldClass}`}
              value={typed}
              onChange={(e) => setTyped(e.target.value)}
              placeholder={confirmDelete.label}
              aria-label="Wpisz nazwę, aby potwierdzić usunięcie"
            />
            <div className="flex flex-wrap gap-2">
              <Button tone="danger" type="submit" disabled={typed.trim() !== confirmDelete.label}>
                <Icon name="trash" />
                Usuń na stałe
              </Button>
              <Button
                tone="line"
                onClick={() => {
                  setConfirmDelete(null);
                  setTyped("");
                }}
              >
                Anuluj
              </Button>
            </div>
          </form>
        ) : null}
      </Modal>

      <Modal
        open={purgeOpen}
        onClose={() => {
          if (!purging) setPurgeOpen(false);
        }}
        icon="trash"
        title="Usunąć wszystko z archiwum?"
        hint="Tylko zarchiwizowane pozycje — aktywne dane zostają bez zmian."
      >
        <div className="grid gap-4">
          <p className="text-sm leading-relaxed text-mute">
            Usuniesz na stałe <strong className="text-paper">{total}</strong>{" "}
            {total === 1 ? "zarchiwizowaną pozycję" : "zarchiwizowanych pozycji"}
            {breakdown.length
              ? ` (${breakdown.map(([label, count]) => `${label}: ${count}`).join(", ")})`
              : ""}
            . Tej operacji nie da się cofnąć — przywracanie nie będzie już możliwe. Bez tego
            archiwum i tak wyczyściłoby się samo po 30 dniach od zarchiwizowania każdej pozycji.
          </p>
          <div className="flex flex-wrap gap-2">
            <Button tone="danger" disabled={purging || empty} onClick={() => void purgeAll()}>
              <Icon name="trash" />
              {purging ? "Usuwanie…" : `Usuń wszystko (${total})`}
            </Button>
            <Button tone="line" disabled={purging} onClick={() => setPurgeOpen(false)}>
              Anuluj
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
