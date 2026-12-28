"use client";

/**
 * Zarządzanie grupami (propozycja 5, web): tworzenie, zmiana nazwy,
 * przypisywanie zawodników i usuwanie grupy. Usunięcie grupy nie kasuje
 * zawodników — backend tylko odpina ich od grupy.
 */

import { FormEvent, useCallback, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Badge, Banner, Button, Card, Empty, Field, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { athleteGroupNames } from "@/lib/groups";
import type { Athlete, Group } from "@/lib/types";

export function GroupsScreen() {
  const feedback = useFeedback();
  const [groups, setGroups] = useState<Group[] | null>(null);
  const [athletes, setAthletes] = useState<Athlete[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [newName, setNewName] = useState("");
  const [renameId, setRenameId] = useState<string | null>(null);
  const [renameText, setRenameText] = useState("");
  const [membersId, setMembersId] = useState<string | null>(null);
  const [selected, setSelected] = useState<Set<string>>(new Set());

  const load = useCallback(async () => {
    try {
      const [nextGroups, nextAthletes] = await Promise.all([
        api<Group[]>("/groups"),
        api<Athlete[]>("/athletes"),
      ]);
      setGroups(nextGroups);
      setAthletes(nextAthletes.filter((row) => !row.hidden));
      setError(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
      setGroups((current) => current ?? []);
    }
  }, []);

  useEffect(() => {
    let live = true;
    Promise.all([api<Group[]>("/groups"), api<Athlete[]>("/athletes")])
      .then(([nextGroups, nextAthletes]) => {
        if (!live) return;
        setGroups(nextGroups);
        setAthletes(nextAthletes.filter((row) => !row.hidden));
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : t.error);
        setGroups([]);
      });
    return () => {
      live = false;
    };
  }, []);

  async function act(action: () => Promise<void>, ok: string) {
    if (busy) return;
    setBusy(true);
    try {
      await action();
      feedback.toast(ok);
      await load();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setBusy(false);
    }
  }

  function create(event: FormEvent) {
    event.preventDefault();
    const name = newName.trim();
    if (name.length < 2) return;
    void act(async () => {
      await api("/groups", { method: "POST", body: JSON.stringify({ name }) });
      setNewName("");
    }, "Grupa utworzona.");
  }

  function rename(group: Group) {
    const name = renameText.trim();
    if (name.length < 2) return;
    void act(async () => {
      await api(`/groups/${group.id}`, { method: "PATCH", body: JSON.stringify({ name }) });
      setRenameId(null);
    }, "Nazwa grupy zapisana.");
  }

  async function remove(group: Group) {
    const count = group.athlete_count ?? group.athlete_ids?.length ?? 0;
    const confirmed = await feedback.confirm(
      `Usunąć grupę „${group.name}”? Zawodnicy (${count}) nie zostaną usunięci — stracą tylko przypisanie do tej grupy.`,
    );
    if (!confirmed) return;
    void act(async () => {
      await api(`/groups/${group.id}`, { method: "DELETE" });
      if (membersId === group.id) setMembersId(null);
    }, "Grupa usunięta — zawodnicy zostali w klubie, tylko bez grupy.");
  }

  function openMembers(group: Group) {
    if (membersId === group.id) {
      setMembersId(null);
      return;
    }
    setMembersId(group.id);
    setSelected(new Set(group.athlete_ids ?? []));
  }

  function saveMembers(group: Group) {
    void act(async () => {
      await api(`/groups/${group.id}/members`, {
        method: "PUT",
        body: JSON.stringify({ athlete_ids: [...selected] }),
      });
      setMembersId(null);
    }, "Skład grupy zapisany.");
  }

  if (groups === null) return <Pending />;

  return (
    <div className="grid gap-4">
      <PageTitle
        title="Grupy"
        hint="Zawodnik może być w kilku grupach naraz (np. cały klub, kategoria wagowa i wiekowa). Usunięcie grupy nie kasuje zawodników."
      />
      {error ? <Banner kind="error">{error}</Banner> : null}

      <Card>
        <form onSubmit={create} className="flex flex-wrap items-end gap-3">
          <div className="min-w-56 flex-1">
            <Field label="Nowa grupa" hint="Np. kategoria wagowa albo poziom zaawansowania">
              <input
                className={fieldClass}
                value={newName}
                onChange={(event) => setNewName(event.target.value)}
                placeholder="np. Seniorzy 65 kg"
                maxLength={80}
              />
            </Field>
          </div>
          <Button type="submit" disabled={busy || newName.trim().length < 2}>
            Utwórz grupę
          </Button>
        </form>
      </Card>

      {groups.length === 0 ? (
        <Empty
          title="Brak grup"
          text="Utwórz pierwszą grupę powyżej i przypisz do niej zawodników."
        />
      ) : (
        groups.map((group) => {
          const memberIds = new Set(group.athlete_ids ?? []);
          const members = athletes.filter((athlete) => memberIds.has(athlete.user_id));
          const count = group.athlete_count ?? members.length;
          return (
            <Card key={group.id}>
              <div className="flex flex-wrap items-center gap-3">
                <div className="min-w-0 flex-1">
                  {renameId === group.id ? (
                    <div className="flex flex-wrap items-center gap-2">
                      <input
                        className={`${fieldClass} max-w-72`}
                        value={renameText}
                        onChange={(event) => setRenameText(event.target.value)}
                        maxLength={80}
                        aria-label="Nowa nazwa grupy"
                        autoFocus
                      />
                      <Button disabled={busy || renameText.trim().length < 2} onClick={() => rename(group)}>
                        Zapisz
                      </Button>
                      <Button tone="line" onClick={() => setRenameId(null)}>
                        Anuluj
                      </Button>
                    </div>
                  ) : (
                    <>
                      <h2 className="truncate text-lg font-extrabold tracking-[-0.01em]">{group.name}</h2>
                      <p className="mt-0.5 text-sm text-mute">
                        {count === 0
                          ? "Brak zawodników"
                          : count === 1
                            ? "1 zawodnik"
                            : `${count} zawodników`}
                        {members.length > 0
                          ? ` · ${members.map((athlete) => athlete.display_name).join(", ")}`
                          : ""}
                      </p>
                    </>
                  )}
                </div>
                <Badge tone={count > 0 ? "good" : "neutral"}>{count}</Badge>
                <Button tone="line" disabled={busy} onClick={() => openMembers(group)}>
                  {membersId === group.id ? "Zamknij skład" : "Przypisz zawodników"}
                </Button>
                <Button
                  tone="ghost"
                  disabled={busy}
                  onClick={() => {
                    setRenameId(group.id);
                    setRenameText(group.name);
                  }}
                >
                  Zmień nazwę
                </Button>
                <Button tone="danger" disabled={busy} onClick={() => void remove(group)}>
                  Usuń grupę
                </Button>
              </div>

              {membersId === group.id ? (
                <div className="mt-4 border-t border-line pt-4">
                  <p className="mb-3 text-sm text-mute">
                    Zaznacz zawodników tej grupy. Odznaczeni zostaną wypisani tylko z niej —
                    inne grupy, konta i dzienniki zostają bez zmian.
                  </p>
                  {athletes.length === 0 ? (
                    <p className="text-sm text-mute">Brak zawodników do przypisania.</p>
                  ) : (
                    <ul className="grid gap-1 sm:grid-cols-2">
                      {athletes.map((athlete) => {
                        const checked = selected.has(athlete.user_id);
                        return (
                          <li key={athlete.user_id}>
                            <label className="flex min-h-12 cursor-pointer items-center gap-3 rounded-xl px-2 py-1.5 hover:bg-raised">
                              <input
                                type="checkbox"
                                className="h-5 w-5 accent-[var(--accent)]"
                                checked={checked}
                                onChange={(event) => {
                                  setSelected((current) => {
                                    const next = new Set(current);
                                    if (event.target.checked) next.add(athlete.user_id);
                                    else next.delete(athlete.user_id);
                                    return next;
                                  });
                                }}
                              />
                              <Initials name={athlete.display_name} />
                              <span className="min-w-0">
                                <span className="block truncate font-semibold">{athlete.display_name}</span>
                                <span className="block truncate text-xs text-mute">
                                  {athleteGroupNames(athlete).filter((name) => name !== group.name).length > 0
                                    ? `też w: ${athleteGroupNames(athlete).filter((name) => name !== group.name).join(", ")}`
                                    : athlete.login}
                                </span>
                              </span>
                            </label>
                          </li>
                        );
                      })}
                    </ul>
                  )}
                  <div className="mt-4 flex flex-wrap gap-2">
                    <Button disabled={busy} onClick={() => saveMembers(group)}>
                      Zapisz skład ({selected.size})
                    </Button>
                    <Button tone="line" onClick={() => setMembersId(null)}>
                      Anuluj
                    </Button>
                  </div>
                </div>
              ) : null}
            </Card>
          );
        })
      )}
    </div>
  );
}
