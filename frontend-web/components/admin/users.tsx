"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Modal } from "@/components/modal";
import { Badge, Banner, Button, Card, Empty, Field, Icon, Initials, PageTitle, Pending, fieldClass } from "@/components/ui";
import { useSession } from "@/lib/session";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import type { User } from "@/lib/types";
import { modesLabel } from "./shared";

export function UsersScreen() {
  const session = useSession();
  const feedback = useFeedback();
  const [users, setUsers] = useState<User[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [password, setPassword] = useState<{ login: string; value: string } | null>(null);
  const [query, setQuery] = useState("");
  const [form, setForm] = useState({ login: "", display_name: "", roles: ["coach"] as string[], sex: "male", coach_id: "" });
  const [editUser, setEditUser] = useState<User | null>(null);
  const [editRoles, setEditRoles] = useState<string[]>([]);
  const [editCoachId, setEditCoachId] = useState("");
  const [rolesBusy, setRolesBusy] = useState(false);
  const [coaches, setCoaches] = useState<User[]>([]);
  const [hiddenBusy, setHiddenBusy] = useState<string | null>(null);
  const [hiddenConfirm, setHiddenConfirm] = useState<User | null>(null);

  function reload() {
    return api<{ users: User[] }>("/admin/users?limit=100").then((data) => setUsers(data.users));
  }
  useEffect(() => {
    api<{ users: User[] }>("/admin/users?limit=100")
      .then((data) => setUsers(data.users))
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
    Promise.all([
      api<{ users: User[] }>("/admin/users?role=coach"),
      api<{ users: User[] }>("/admin/users?role=superadmin"),
    ])
      .then(([coachRows, adminRows]) => setCoaches([...new Map([...coachRows.users, ...adminRows.users].map((u) => [u.id, u])).values()]))
      .catch(() => setCoaches([]));
  }, []);

  async function create(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!form.login.trim() || !form.display_name.trim()) {
      setFieldError("Uzupełnij login i imię. Pusty formularz nie zostanie zapisany.");
      return;
    }
    if (form.roles.length === 0) {
      setFieldError("Wybierz co najmniej jedną rolę konta.");
      return;
    }
    const formStaff = form.roles.includes("coach") || form.roles.includes("superadmin");
    if (form.roles.includes("athlete") && !formStaff && !form.coach_id) {
      setFieldError("Wybierz trenera zawodnika.");
      return;
    }
    setFieldError(null);
    try {
      const created = await api<{ temporary_password: string; user: User }>("/admin/users", {
        method: "POST",
        body: JSON.stringify({
          login: form.login,
          display_name: form.display_name,
          role: form.roles.includes("superadmin") ? "superadmin" : form.roles.includes("coach") ? "coach" : "athlete",
          roles: form.roles,
          sex: form.sex,
          coach_id: form.roles.includes("athlete") && form.coach_id ? form.coach_id : undefined,
          has_athlete_profile: form.roles.includes("athlete"),
        }),
      });
      setPassword({ login: created.user?.login ?? form.login, value: created.temporary_password });
      setForm({ login: "", display_name: "", roles: ["coach"], sex: "male", coach_id: "" });
      feedback.toast("Konto utworzone");
      await reload();
    } catch (err) {
      setFieldError(err instanceof Error ? err.message : t.error);
    }
  }

  function toggleRole(roles: string[], role: string, checked: boolean) {
    let next = checked ? [...roles, role] : roles.filter((item) => item !== role);
    // Superadmin działa też jak trener — rola coach dokłada się sama.
    if (next.includes("superadmin") && !next.includes("coach")) next = [...next, "coach"];
    return ["superadmin", "coach", "athlete"].filter((item) => next.includes(item));
  }

  function openRoles(user: User) {
    setEditUser(user);
    setEditRoles(user.roles && user.roles.length > 0 ? user.roles : [user.role]);
    setEditCoachId("");
    setError(null);
  }

  async function saveRoles() {
    if (!editUser) return;
    if (editRoles.length === 0) {
      setError("Konto musi mieć co najmniej jedną rolę.");
      return;
    }
    const staff = editRoles.includes("coach") || editRoles.includes("superadmin");
    if (editRoles.includes("athlete") && !staff && !editUser.has_athlete_profile && !editCoachId) {
      setError("Wybierz trenera zawodnika.");
      return;
    }
    setRolesBusy(true);
    try {
      await api(`/admin/users/${editUser.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          roles: editRoles,
          coach_id: editRoles.includes("athlete") && editCoachId ? editCoachId : undefined,
        }),
      });
      feedback.toast(`Zapisano role konta ${editUser.login}`);
      const mine = editUser.id === session.user?.id;
      setEditUser(null);
      await reload();
      if (mine) await session.refreshMe();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    } finally {
      setRolesBusy(false);
    }
  }

  function roleCheckboxes(
    roles: string[],
    onChange: (next: string[]) => void,
    lockSuperadmin: boolean,
  ) {
    return (
      <div className="grid gap-2">
        {[
          ["superadmin", t.modeAdmin, "Pełny panel, edycja ról kont; działa też jak trener"],
          ["coach", t.coach, "Plany, zawodnicy, aplikacja trenera"],
          ["athlete", t.athlete, "Własny plan, dziennik i rekordy"],
        ].map(([role, label, hint]) => {
          const checked = roles.includes(role);
          const locked =
            (role === "superadmin" && lockSuperadmin) ||
            (role === "coach" && roles.includes("superadmin"));
          return (
            <label
              key={role}
              className="flex min-h-12 cursor-pointer items-start gap-3 rounded-xl border border-line bg-raised px-3 py-2"
            >
              <input
                type="checkbox"
                className="mt-1 h-5 w-5 shrink-0"
                checked={checked}
                disabled={locked}
                onChange={(e) => onChange(toggleRole(roles, role, e.target.checked))}
              />
              <span>
                <span className="block font-bold">{label}</span>
                <span className="block text-sm text-mute">{hint}</span>
              </span>
            </label>
          );
        })}
      </div>
    );
  }

  /**
   * Ukryte konto (superadmin): PATCH /admin/users/{id} z polem hidden —
   * ten sam endpoint, którym zmieniamy rolę. Konto działa normalnie, ale
   * nie widnieje na listach/rankingu dla innych i nie wysyła powiadomień.
   */
  async function setHidden(user: User, hidden: boolean) {
    setHiddenBusy(user.id);
    setUsers((rows) => rows?.map((row) => (row.id === user.id ? { ...row, hidden } : row)) ?? null);
    try {
      await api(`/admin/users/${user.id}`, {
        method: "PATCH",
        body: JSON.stringify({ hidden }),
      });
      feedback.toast(
        hidden
          ? `Ukryto konto ${user.login} — nie widnieje na listach ani w rankingu dla innych.`
          : `Odkryto konto ${user.login} — znów widnieje na listach i w rankingu.`,
      );
      await reload();
    } catch (err) {
      const message = err instanceof Error ? err.message : t.error;
      setError(message);
      feedback.toast(message);
      await reload().catch(() => undefined);
    } finally {
      setHiddenBusy(null);
    }
  }

  async function block(id: string, blocked: boolean) {
    if (id === session.user?.id) return;
    const ok = await feedback.confirm(blocked ? "Zablokować to konto?" : "Odblokować to konto?");
    if (!ok) return;
    try {
      await api(`/admin/users/${id}/block`, { method: "POST", body: JSON.stringify({ blocked }) });
      feedback.toast(blocked ? "Zablokowano" : "Odblokowano");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function showTemporary(user: User) {
    try {
      const result = await api<{ temporary_password: string; login?: string }>(
        `/admin/users/${user.id}/temporary-password`,
      );
      setPassword({ login: result.login ?? user.login, value: result.temporary_password });
    } catch (err) {
      feedback.toast(err instanceof Error ? err.message : t.error);
    }
  }

  async function reset(user: User) {
    const ok = await feedback.confirm(`Zresetować hasło konta ${user.login}?`);
    if (!ok) return;
    try {
      const result = await api<{ temporary_password: string; login?: string }>(`/admin/users/${user.id}/reset-password`, {
        method: "POST",
      });
      setPassword({ login: result.login ?? user.login, value: result.temporary_password });
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function archive(user: User) {
    if (user.id === session.user?.id) return;
    const ok = await feedback.confirm(`Zarchiwizować konto ${user.login}?`);
    if (!ok) return;
    try {
      await api(`/admin/users/${user.id}/archive`, { method: "POST" });
      feedback.toast("Zarchiwizowano", () => void api(`/admin/users/${user.id}/restore`, { method: "POST" }).then(() => reload()));
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  if (!users && error) return <Banner kind="error">{error}</Banner>;
  if (!users) return <Pending />;
  const needle = query.trim().toLocaleLowerCase("pl-PL");
  const visibleUsers = needle
    ? users.filter(
        (user) =>
          user.display_name.toLocaleLowerCase("pl-PL").includes(needle) ||
          user.login.toLocaleLowerCase("pl-PL").includes(needle),
      )
    : users;
  return (
    <div className="flex flex-col gap-4">
      <PageTitle title={t.users} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {password ? (
        <Banner kind="ok">
          {t.temporaryPassword} dla loginu {password.login}: {password.value}{" "}
          <button
            type="button"
            className="ml-2 min-h-12 underline"
            onClick={() => void navigator.clipboard.writeText(password.value)}
          >
            {t.copyPassword}
          </button>
          <button type="button" className="ml-2 min-h-12 underline" onClick={() => setPassword(null)}>
            {t.close}
          </button>
        </Banner>
      ) : null}
      <form onSubmit={create} className="app-card grid gap-3 rounded-2xl border border-line bg-card p-5 shadow-[var(--shadow-card)] sm:grid-cols-2">
        <Field label={t.login} error={fieldError && (!form.login.trim() || fieldError.toLowerCase().includes("login")) ? fieldError : null}>
          <input className={fieldClass} value={form.login} onChange={(e) => setForm({ ...form, login: e.target.value })} />
        </Field>
        <Field label={t.displayName}>
          <input className={fieldClass} value={form.display_name} onChange={(e) => setForm({ ...form, display_name: e.target.value })} />
        </Field>
        <Field label="Role konta">
          {roleCheckboxes(form.roles, (roles) => setForm({ ...form, roles }), false)}
        </Field>
        {form.roles.includes("athlete") ? (
          <Field label="Płeć">
            <select className={fieldClass} value={form.sex} onChange={(e) => setForm({ ...form, sex: e.target.value })}>
              <option value="male">Mężczyzna</option>
              <option value="female">Kobieta</option>
            </select>
          </Field>
        ) : null}
        {form.roles.includes("athlete") ? (
          <Field label={t.coach} error={fieldError && !form.coach_id && !form.roles.includes("coach") && !form.roles.includes("superadmin") ? "Wybierz trenera" : null}>
            <select className={fieldClass} value={form.coach_id} onChange={(e) => setForm({ ...form, coach_id: e.target.value })}>
              <option value="">Wybierz trenera</option>
              {coaches.map((coach) => (
                <option key={coach.id} value={coach.id}>
                  {coach.display_name} ({coach.login})
                </option>
              ))}
            </select>
          </Field>
        ) : null}
        {fieldError ? (
          <div className="sm:col-span-2">
            <Banner kind="error">{fieldError}</Banner>
          </div>
        ) : null}
        <div className="sm:col-span-2">
          <Button type="submit">{t.add}</Button>
        </div>
      </form>
      <Field label={t.search}>
        <input
          className={fieldClass}
          value={query}
          placeholder="Nazwa albo login, np. test"
          onChange={(e) => setQuery(e.target.value)}
        />
      </Field>
      {visibleUsers.length === 0 ? (
        <Empty
          title={t.noResults}
          text={`Żadne konto nie pasuje do frazy „${query.trim()}”. Sprawdź pisownię albo wyczyść wyszukiwarkę.`}
          action="Wyczyść wyszukiwarkę"
          onAction={() => setQuery("")}
        />
      ) : null}
      <div className="grid gap-3 lg:grid-cols-2">
      {visibleUsers.map((user) => {
        const mine = user.id === session.user?.id;
        return (
        <Card key={user.id}>
          <div className="flex items-center gap-3">
            <Initials name={user.display_name} />
            <div>
              <p className="flex flex-wrap items-center gap-2 text-lg font-semibold">
                {user.display_name} <span className="text-mute">{user.login}</span>
                {user.hidden ? <Badge tone="warn">Ukryte</Badge> : null}
                {user.blocked ? <Badge tone="danger">Zablokowane</Badge> : null}
              </p>
              <p className="text-mute">{modesLabel(user.role, user.roles)}</p>
            </div>
          </div>
          <div className="mt-3 flex flex-wrap gap-2">
            <Button tone="line" onClick={() => openRoles(user)}>Role</Button>
            <Button tone="danger" disabled={mine} onClick={() => void block(user.id, !user.blocked)}>
              {user.blocked ? t.unblock : t.block}
            </Button>
            <Button tone="line" onClick={() => void reset(user)}>
              {t.resetPassword}
            </Button>
            {user.must_change_password ? (
              <Button tone="line" onClick={() => void showTemporary(user)}>
                {t.showTemporaryPassword}
              </Button>
            ) : null}
            <Button tone="danger" disabled={mine} onClick={() => void archive(user)}>
              {t.archive}
            </Button>
          </div>
          <div className="mt-4 flex items-center justify-between gap-3 border-t border-line/60 pt-4">
            <span className="flex min-w-0 items-start gap-3">
              <span
                aria-hidden
                className={`grid h-10 w-10 shrink-0 place-items-center rounded-xl border ${
                  user.hidden
                    ? "border-warn/40 bg-warn/15 text-warn"
                    : "border-line bg-raised text-mute"
                }`}
              >
                <Icon name={user.hidden ? "eyeOff" : "eye"} />
              </span>
              <span className="min-w-0">
                <span className="block font-bold">Ukryte konto</span>
                <span className="mt-0.5 block text-sm leading-relaxed text-mute">
                  Nie widnieje na listach ani w rankingu dla innych, powiadomienia od
                  niego są wyłączone, a samo konto działa normalnie.
                </span>
              </span>
            </span>
            <button
              type="button"
              role="switch"
              aria-checked={Boolean(user.hidden)}
              aria-label={`Ukryte konto: ${user.display_name} (${user.login})`}
              disabled={hiddenBusy === user.id}
              onClick={() => setHiddenConfirm(user)}
              className="inline-flex min-h-12 shrink-0 items-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-[rgba(217,35,35,0.45)] disabled:opacity-50"
            >
              <span
                className={`relative h-8 w-14 shrink-0 rounded-full border transition-colors duration-200 ${
                  user.hidden ? "border-accent bg-accent" : "border-line bg-ink"
                }`}
              >
                <span
                  className={`absolute top-1/2 h-6 w-6 -translate-y-1/2 rounded-full transition-all duration-200 ${
                    user.hidden ? "left-[1.625rem] bg-on-accent" : "left-1 bg-mute"
                  }`}
                />
              </span>
            </button>
          </div>
        </Card>
        );
      })}
      </div>
      <Modal
        open={editUser != null}
        onClose={() => { if (!rolesBusy) setEditUser(null); }}
        title={editUser ? `Role konta ${editUser.display_name}` : "Role konta"}
        hint={editUser ? `Login: ${editUser.login}. Konto może mieć kilka ról naraz.` : undefined}
      >
        {editUser ? (
          <div className="grid gap-4">
            {roleCheckboxes(editRoles, setEditRoles, editUser.id === session.user?.id)}
            {editUser.id === session.user?.id ? (
              <p className="text-sm text-mute">Własnej roli superadmina nie można sobie odebrać.</p>
            ) : null}
            {editRoles.includes("athlete") &&
            !editRoles.includes("coach") &&
            !editRoles.includes("superadmin") ? (
              <Field label={t.coach}>
                <select className={fieldClass} value={editCoachId} onChange={(e) => setEditCoachId(e.target.value)}>
                  <option value="">Wybierz trenera</option>
                  {coaches
                    .filter((coach) => coach.id !== editUser.id)
                    .map((coach) => (
                      <option key={coach.id} value={coach.id}>
                        {coach.display_name} ({coach.login})
                      </option>
                    ))}
                </select>
              </Field>
            ) : null}
            <p className="text-sm leading-relaxed text-mute">
              Usunięcie roli zawodnika chowa tryb zawodnika, ale dane treningowe zostają.
              Usunięcie roli trenera odbiera dostęp do aplikacji trenera i panelu trenera.
            </p>
            <div className="flex flex-wrap gap-2">
              <Button disabled={rolesBusy || editRoles.length === 0} onClick={() => void saveRoles()}>
                Zapisz role
              </Button>
              <Button tone="line" disabled={rolesBusy} onClick={() => setEditUser(null)}>
                Anuluj
              </Button>
            </div>
          </div>
        ) : null}
      </Modal>
      <Modal
        open={hiddenConfirm != null}
        onClose={() => { if (!hiddenBusy) setHiddenConfirm(null); }}
        icon={hiddenConfirm?.hidden ? "eye" : "eyeOff"}
        title={
          hiddenConfirm
            ? hiddenConfirm.hidden
              ? `Odkryć konto ${hiddenConfirm.display_name}?`
              : `Ukryć konto ${hiddenConfirm.display_name}?`
            : "Ukryte konto"
        }
        hint={hiddenConfirm ? `Login: ${hiddenConfirm.login}` : undefined}
      >
        {hiddenConfirm ? (
          <div className="grid gap-4">
            <p className="text-sm leading-relaxed text-mute">
              {hiddenConfirm.hidden
                ? "Konto znów będzie widnieć na listach zawodników i w rankingu dla innych, a jego powiadomienia wrócą do skrzynek odbiorców."
                : "Konto nie będzie widnieć na listach ani w rankingu dla innych, a powiadomienia od niego zostaną wyłączone. Samo konto działa dalej normalnie — logowanie, plany i dziennik bez zmian. Możesz to cofnąć w każdej chwili tym samym przełącznikiem."}
            </p>
            <div className="flex flex-wrap gap-2">
              <Button
                disabled={hiddenBusy === hiddenConfirm.id}
                onClick={() => {
                  const user = hiddenConfirm;
                  setHiddenConfirm(null);
                  void setHidden(user, !user.hidden);
                }}
              >
                <Icon name={hiddenConfirm.hidden ? "eye" : "eyeOff"} />
                {hiddenConfirm.hidden ? "Odkryj konto" : "Ukryj konto"}
              </Button>
              <Button tone="line" disabled={hiddenBusy === hiddenConfirm.id} onClick={() => setHiddenConfirm(null)}>
                Anuluj
              </Button>
            </div>
          </div>
        ) : null}
      </Modal>
    </div>
  );
}
