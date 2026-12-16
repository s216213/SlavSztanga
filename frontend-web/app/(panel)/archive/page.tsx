"use client";

import { useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Card, Empty, PageTitle, Pending } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import type { Exercise, PlanListItem, Tag, User } from "@/lib/types";

type Assignment = { id: string; plan_name: string; display_name: string; date: string };
type ArchivedAchievement = { id: string; name: string; archived: boolean };

export default function ArchivePage() {
  const feedback = useFeedback();
  const [error, setError] = useState<string | null>(null);
  const [plans, setPlans] = useState<PlanListItem[] | null>(null);
  const [users, setUsers] = useState<User[]>([]);
  const [exercises, setExercises] = useState<Exercise[]>([]);
  const [tags, setTags] = useState<Tag[]>([]);
  const [assignments, setAssignments] = useState<Assignment[]>([]);
  const [achievements, setAchievements] = useState<ArchivedAchievement[]>([]);

  function load() {
    return Promise.all([
      api<PlanListItem[]>("/plans?archived=true"),
      api<{ users: User[] }>("/admin/users?archived=true").catch(() => ({ users: [] as User[] })),
      api<Exercise[]>("/exercises?include_archived=true"),
      api<Tag[]>("/tags?include_archived=true"),
      api<{ assignments: Assignment[] }>("/assignments?archived=true").catch(() => ({ assignments: [] as Assignment[] })),
      api<{ achievements: ArchivedAchievement[] }>("/admin/achievements?include_archived=true").catch(() => ({
        achievements: [] as ArchivedAchievement[],
      })),
    ]).then(([nextPlans, nextUsers, nextExercises, nextTags, nextAssignments, nextAchievements]) => {
      setPlans(nextPlans);
      setUsers(nextUsers.users);
      setExercises(nextExercises.filter((item) => item.archived));
      setTags(nextTags.filter((item) => item.archived));
      setAssignments(nextAssignments.assignments);
      setAchievements(nextAchievements.achievements.filter((item) => item.archived));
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
    }
  }

  function deleteButton(kind: string, id: string, label: string) {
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

  if (error) return <Banner kind="error">{error}</Banner>;
  if (!plans) return <Pending />;
  const empty = plans.length + users.length + exercises.length + tags.length + assignments.length + achievements.length === 0;

  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.archiveList} hint="Zarchiwizowane dane da się przywrócić albo usunąć na stałe (tylko superadmin)." />
      <div className="grid gap-3 sm:grid-cols-2">
      {empty ? <Empty title="Archiwum jest puste" text="Zarchiwizowane konta, plany, tagi i ćwiczenia pojawią się tutaj." /> : null}
      {users.map((user) => (
        <Card key={user.id}>
          <p className="font-semibold">Konto · {user.display_name}</p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/admin/users/${user.id}/restore`)}>{t.restore}</Button>{deleteButton("user", user.id, user.display_name)}</div>
        </Card>
      ))}
      {plans.map((plan) => (
        <Card key={plan.id}>
          <p className="font-semibold">Plan · {plan.name}</p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/plans/${plan.id}/restore`)}>{t.restore}</Button>{deleteButton("plan", plan.id, plan.name)}</div>
        </Card>
      ))}
      {assignments.map((row) => (
        <Card key={row.id}>
          <p className="font-semibold">
            Przypisanie · {row.plan_name} · {row.display_name} · {row.date}
          </p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/assignments/${row.id}/restore`)}>{t.restore}</Button>{deleteButton("assignment", row.id, row.plan_name)}</div>
        </Card>
      ))}
      {exercises.map((exercise) => (
        <Card key={exercise.id}>
          <p className="font-semibold">Ćwiczenie · {exercise.name}</p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/exercises/${exercise.id}/restore`)}>{t.restore}</Button>{deleteButton("exercise", exercise.id, exercise.name)}</div>
        </Card>
      ))}
      {tags.map((tag) => (
        <Card key={tag.id}>
          <p className="font-semibold">Tag · {tag.name}</p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/tags/${tag.id}/restore`)}>{t.restore}</Button>{deleteButton("tag", tag.id, tag.name)}</div>
        </Card>
      ))}
      {achievements.map((row) => (
        <Card key={row.id}>
          <p className="font-semibold">Osiągnięcie · {row.name}</p>
          <div className="flex flex-wrap gap-2"><Button onClick={() => void restore(`/admin/achievements/${row.id}/restore`)}>{t.restore}</Button>{deleteButton("achievement", row.id, row.name)}</div>
        </Card>
      ))}
      </div>
      {confirmDelete ? (
        <Card>
          <p className="font-semibold">Usunąć na stałe: {confirmDelete.label}?</p>
          <p className="text-mute">
            Tej operacji nie da się cofnąć. Aby potwierdzić, wpisz dokładnie nazwę: <strong>{confirmDelete.label}</strong>
          </p>
          <input
            className="mt-3 w-full rounded-xl border border-line bg-transparent px-3 py-2"
            value={typed}
            onChange={(e) => setTyped(e.target.value)}
            placeholder={confirmDelete.label}
            autoFocus
          />
          <div className="mt-3 flex flex-wrap gap-2">
            <Button tone="danger" disabled={typed.trim() !== confirmDelete.label} onClick={() => void removePermanent()}>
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
        </Card>
      ) : null}
    </div>
  );
}
