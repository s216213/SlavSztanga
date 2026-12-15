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
      <PageTitle title={t.archiveList} hint="Usunięte dane da się przywrócić. Nic nie znika na stałe." />
      <div className="grid gap-3 sm:grid-cols-2">
      {empty ? <Empty title="Archiwum jest puste" text="Zarchiwizowane konta, plany, tagi i ćwiczenia pojawią się tutaj." /> : null}
      {users.map((user) => (
        <Card key={user.id}>
          <p className="font-semibold">Konto · {user.display_name}</p>
          <Button onClick={() => void restore(`/admin/users/${user.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      {plans.map((plan) => (
        <Card key={plan.id}>
          <p className="font-semibold">Plan · {plan.name}</p>
          <Button onClick={() => void restore(`/plans/${plan.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      {assignments.map((row) => (
        <Card key={row.id}>
          <p className="font-semibold">
            Przypisanie · {row.plan_name} · {row.display_name} · {row.date}
          </p>
          <Button onClick={() => void restore(`/assignments/${row.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      {exercises.map((exercise) => (
        <Card key={exercise.id}>
          <p className="font-semibold">Ćwiczenie · {exercise.name}</p>
          <Button onClick={() => void restore(`/exercises/${exercise.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      {tags.map((tag) => (
        <Card key={tag.id}>
          <p className="font-semibold">Tag · {tag.name}</p>
          <Button onClick={() => void restore(`/tags/${tag.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      {achievements.map((row) => (
        <Card key={row.id}>
          <p className="font-semibold">Osiągnięcie · {row.name}</p>
          <Button onClick={() => void restore(`/admin/achievements/${row.id}/restore`)}>{t.restore}</Button>
        </Card>
      ))}
      </div>
    </div>
  );
}
