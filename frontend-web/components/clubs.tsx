"use client";

/**
 * Panel klubu (1.3.0): trenerzy, grupy i zawodnicy pod jednym klubem,
 * role klubowe i uprawnienia. Admin klubu zarządza całym klubem
 * (tworzenie kont trenerskich, zapraszanie istniejących kont, role,
 * dane klubu, zawodnicy pod trenerów); trener widzi tylko swoich
 * zawodników i swoje grupy. Kontekst klubu przełącza się, gdy konto
 * należy do więcej niż jednego klubu.
 */

import { FormEvent, useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { useFeedback } from "@/components/feedback";
import {
  Badge,
  Banner,
  Button,
  Card,
  Empty,
  Field,
  Initials,
  PageTitle,
  Pending,
  Stat,
  fieldClass,
} from "@/components/ui";
import { api } from "@/lib/api";
import { useSession } from "@/lib/session";
import { clubRoleLabel } from "@/lib/clubs";
import type { Club, ClubDetail, ClubRole } from "@/lib/types";

const roleLabel = clubRoleLabel;

export function ClubsScreen() {
  const feedback = useFeedback();
  const session = useSession();
  const [clubs, setClubs] = useState<Club[] | null>(null);
  const [detail, setDetail] = useState<ClubDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [tempPassword, setTempPassword] = useState<{ login: string; password: string } | null>(
    null,
  );

  // Formularze
  const [coachForm, setCoachForm] = useState({ login: "", display_name: "", club_role: "coach" });
  const [inviteForm, setInviteForm] = useState({ login: "", club_role: "coach" });
  const [athleteForm, setAthleteForm] = useState({
    login: "",
    display_name: "",
    sex: "male",
    coach_id: "",
    weight_category: "",
  });
  const [clubForm, setClubForm] = useState({ name: "", city: "", address: "", description: "" });
  const [newClub, setNewClub] = useState({ name: "", city: "" });

  const activeClubId =
    session.activeClubId && clubs?.some((club) => club.id === session.activeClubId)
      ? session.activeClubId
      : (clubs?.[0]?.id ?? null);

  const load = useCallback(async () => {
    try {
      const data = await api<{ clubs: Club[] }>("/clubs");
      setClubs(data.clubs);
      setError(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Nie udało się wczytać klubów.");
      setClubs((current) => current ?? []);
    }
  }, []);

  useEffect(() => {
    let live = true;
    api<{ clubs: Club[] }>("/clubs")
      .then((data) => {
        if (!live) return;
        setClubs(data.clubs);
        setError(null);
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : "Nie udało się wczytać klubów.");
        setClubs([]);
      });
    return () => {
      live = false;
    };
  }, []);

  useEffect(() => {
    if (!activeClubId) return;
    let live = true;
    api<ClubDetail>(`/clubs/${activeClubId}`)
      .then((data) => {
        if (!live) return;
        setDetail(data);
        setClubForm({
          name: data.club.name,
          city: data.club.city,
          address: data.club.address,
          description: data.club.description,
        });
        setAthleteForm((current) => ({
          ...current,
          coach_id: current.coach_id || (data.coaches[0]?.user_id ?? ""),
        }));
      })
      .catch((err: unknown) => {
        if (!live) return;
        setError(err instanceof Error ? err.message : "Nie udało się wczytać klubu.");
      });
    return () => {
      live = false;
    };
  }, [activeClubId, clubs]);

  async function act(action: () => Promise<void>, ok: string) {
    if (busy) return;
    setBusy(true);
    try {
      await action();
      feedback.toast(ok);
      await load();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Operacja nie powiodła się.");
    } finally {
      setBusy(false);
    }
  }

  if (clubs === null) return <Pending />;

  const isSuperadmin = session.user?.role === "superadmin";
  const canManage = detail?.can_manage ?? false;

  function createCoach(event: FormEvent) {
    event.preventDefault();
    if (!activeClubId) return;
    void act(async () => {
      const created = await api<{ temporary_password: string; user: { login: string } }>(
        `/clubs/${activeClubId}/coaches`,
        { method: "POST", body: JSON.stringify(coachForm) },
      );
      setTempPassword({ login: created.user.login, password: created.temporary_password });
      setCoachForm({ login: "", display_name: "", club_role: "coach" });
    }, "Konto trenerskie utworzone.");
  }

  function inviteMember(event: FormEvent) {
    event.preventDefault();
    if (!activeClubId) return;
    void act(async () => {
      await api(`/clubs/${activeClubId}/members`, {
        method: "POST",
        body: JSON.stringify(inviteForm),
      });
      setInviteForm({ login: "", club_role: "coach" });
    }, "Konto dopisane do klubu.");
  }

  function createAthlete(event: FormEvent) {
    event.preventDefault();
    if (!activeClubId) return;
    void act(async () => {
      const created = await api<{ temporary_password: string; user: { login: string } }>(
        `/clubs/${activeClubId}/athletes`,
        {
          method: "POST",
          body: JSON.stringify({
            ...athleteForm,
            weight_category: athleteForm.weight_category || null,
          }),
        },
      );
      setTempPassword({ login: created.user.login, password: created.temporary_password });
      setAthleteForm({ login: "", display_name: "", sex: "male", coach_id: athleteForm.coach_id, weight_category: "" });
    }, "Zawodnik utworzony.");
  }

  function saveClub(event: FormEvent) {
    event.preventDefault();
    if (!activeClubId) return;
    void act(async () => {
      await api(`/clubs/${activeClubId}`, {
        method: "PATCH",
        body: JSON.stringify(clubForm),
      });
    }, "Dane klubu zapisane.");
  }

  function createClub(event: FormEvent) {
    event.preventDefault();
    void act(async () => {
      const created = await api<{ club: Club }>("/clubs", {
        method: "POST",
        body: JSON.stringify(newClub),
      });
      session.setActiveClubId(created.club.id);
      setNewClub({ name: "", city: "" });
      await session.refreshMe();
    }, "Klub utworzony.");
  }

  async function changeRole(userId: string, clubRole: string, name: string) {
    if (!activeClubId) return;
    const confirmed = await feedback.confirm(
      `Zmienić rolę klubową konta ${name} na „${roleLabel[clubRole as ClubRole]}”?`,
    );
    if (!confirmed) return;
    void act(async () => {
      await api(`/clubs/${activeClubId}/members/${userId}`, {
        method: "PATCH",
        body: JSON.stringify({ club_role: clubRole }),
      });
      await session.refreshMe();
    }, "Rola klubowa zmieniona.");
  }

  async function removeMember(userId: string, name: string) {
    if (!activeClubId) return;
    const confirmed = await feedback.confirm(
      `Usunąć konto ${name} z tego klubu? Konto i dziennik zostają, znika tylko przynależność do klubu.`,
    );
    if (!confirmed) return;
    void act(async () => {
      await api(`/clubs/${activeClubId}/members/${userId}`, { method: "DELETE" });
      await session.refreshMe();
    }, "Konto usunięte z klubu.");
  }

  return (
    <div className="grid gap-4">
      <PageTitle
        title="Panel klubu"
        hint="Trenerzy, grupy i zawodnicy pod jednym klubem. Trener widzi tylko swoich zawodników i grupy; admin klubu widzi i zarządza całym klubem."
      />
      {error ? <Banner kind="error">{error}</Banner> : null}
      {tempPassword ? (
        <Banner kind="ok">
          Hasło tymczasowe dla konta <strong>{tempPassword.login}</strong>:{" "}
          <strong>{tempPassword.password}</strong> — przekaż je właścicielowi konta; przy
          pierwszym logowaniu ustawi własne hasło.
        </Banner>
      ) : null}

      {clubs.length === 0 ? (
        <Empty
          title="Brak klubu"
          text="Twoje konto nie należy jeszcze do żadnego klubu. Admin klubu albo superadmin może dopisać Cię do klubu."
        />
      ) : (
        <>
          {clubs.length > 1 ? (
            <Card>
              <Field label="Kontekst klubu" hint="Przełącz, aby pracować w innym klubie">
                <select
                  className={fieldClass}
                  value={activeClubId ?? ""}
                  onChange={(event) => session.setActiveClubId(event.target.value)}
                  aria-label="Kontekst klubu"
                >
                  {clubs.map((club) => (
                    <option key={club.id} value={club.id}>
                      {club.name}
                      {club.my_role ? ` — ${roleLabel[club.my_role]}` : ""}
                    </option>
                  ))}
                </select>
              </Field>
            </Card>
          ) : null}

          {detail ? (
            <>
              <Card>
                <div className="flex flex-wrap items-start gap-3">
                  <div className="min-w-0 flex-1">
                    <h2 className="text-2xl font-extrabold tracking-[-0.01em]">{detail.club.name}</h2>
                    <p className="mt-1 text-sm text-mute">
                      {[detail.club.city, detail.club.address].filter(Boolean).join(" · ") ||
                        "Brak adresu klubu"}
                    </p>
                    {detail.club.description ? (
                      <p className="mt-2 text-sm">{detail.club.description}</p>
                    ) : null}
                  </div>
                  {detail.club.my_role ? (
                    <Badge tone={detail.club.my_role === "club_admin" ? "good" : "neutral"}>
                      {roleLabel[detail.club.my_role]}
                    </Badge>
                  ) : isSuperadmin ? (
                    <Badge tone="good">Superadmin</Badge>
                  ) : null}
                </div>
                <div className="mt-4 grid grid-cols-3 gap-3">
                  <Stat label="Trenerzy" value={detail.counts.coaches} />
                  <Stat label="Zawodnicy" value={detail.counts.athletes} />
                  <Stat label="Grupy" value={detail.counts.groups} />
                </div>
                {!canManage ? (
                  <p className="mt-3 text-sm text-mute">
                    Widzisz tylko swoich zawodników i swoje grupy. Pełnym klubem zarządza admin
                    klubu.
                  </p>
                ) : null}
              </Card>

              <Card>
                <h3 className="text-lg font-extrabold">Trenerzy klubu</h3>
                <div className="mt-3 grid gap-2">
                  {detail.coaches.map((coach) => (
                    <div
                      key={coach.user_id}
                      className="flex flex-wrap items-center gap-3 rounded-2xl border border-line px-3 py-2"
                    >
                      <Initials name={coach.display_name} />
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-bold">{coach.display_name}</p>
                        <p className="text-sm text-mute">
                          @{coach.login} · {coach.athlete_count} zawodników · {coach.group_count}{" "}
                          grup{coach.blocked ? " · konto zablokowane" : ""}
                        </p>
                      </div>
                      <Badge tone={coach.club_role === "club_admin" ? "good" : "neutral"}>
                        {roleLabel[coach.club_role]}
                      </Badge>
                      {canManage ? (
                        <>
                          <select
                            className={`${fieldClass} w-auto`}
                            value={coach.club_role}
                            disabled={busy}
                            aria-label={`Rola klubowa: ${coach.display_name}`}
                            onChange={(event) =>
                              void changeRole(coach.user_id, event.target.value, coach.display_name)
                            }
                          >
                            <option value="coach">Trener</option>
                            <option value="club_admin">Admin klubu</option>
                          </select>
                          <Button
                            tone="danger"
                            disabled={busy}
                            onClick={() => void removeMember(coach.user_id, coach.display_name)}
                          >
                            Usuń z klubu
                          </Button>
                        </>
                      ) : null}
                    </div>
                  ))}
                  {detail.coaches.length === 0 ? (
                    <p className="text-sm text-mute">Brak trenerów w klubie.</p>
                  ) : null}
                </div>
              </Card>

              <div className="grid gap-4 lg:grid-cols-2">
                <Card>
                  <h3 className="text-lg font-extrabold">Grupy</h3>
                  <div className="mt-3 grid gap-2">
                    {detail.groups.map((group) => (
                      <div
                        key={group.id}
                        className="flex flex-wrap items-center gap-3 rounded-2xl border border-line px-3 py-2"
                      >
                        <div className="min-w-0 flex-1">
                          <p className="truncate font-bold">{group.name}</p>
                          <p className="text-sm text-mute">
                            Trener: {group.coach_name} · {group.athlete_count} zawodników
                          </p>
                        </div>
                        <Link href="/groups" className="text-sm font-bold text-accent-text">
                          Zarządzaj
                        </Link>
                      </div>
                    ))}
                    {detail.groups.length === 0 ? (
                      <p className="text-sm text-mute">Brak grup w tym widoku.</p>
                    ) : null}
                  </div>
                </Card>

                <Card>
                  <h3 className="text-lg font-extrabold">Zawodnicy</h3>
                  <div className="mt-3 grid gap-2">
                    {detail.athletes.map((athlete) => (
                      <div
                        key={athlete.user_id}
                        className="flex flex-wrap items-center gap-3 rounded-2xl border border-line px-3 py-2"
                      >
                        <Initials name={athlete.display_name} />
                        <div className="min-w-0 flex-1">
                          <p className="truncate font-bold">{athlete.display_name}</p>
                          <p className="text-sm text-mute">
                            Trener: {athlete.coach_name}
                            {athlete.group_name ? ` · ${athlete.group_name}` : " · bez grupy"}
                            {athlete.weight_category ? ` · kat. ${athlete.weight_category}` : ""}
                          </p>
                        </div>
                        <Link
                          href={`/athletes/${athlete.user_id}`}
                          className="text-sm font-bold text-accent-text"
                        >
                          Profil
                        </Link>
                      </div>
                    ))}
                    {detail.athletes.length === 0 ? (
                      <p className="text-sm text-mute">Brak zawodników w tym widoku.</p>
                    ) : null}
                  </div>
                </Card>
              </div>

              {canManage ? (
                <div className="grid gap-4 lg:grid-cols-2">
                  <Card>
                    <h3 className="text-lg font-extrabold">Nowe konto trenerskie</h3>
                    <form onSubmit={createCoach} className="mt-3 grid gap-3">
                      <Field label="Imię i nazwisko">
                        <input
                          className={fieldClass}
                          value={coachForm.display_name}
                          onChange={(event) =>
                            setCoachForm({ ...coachForm, display_name: event.target.value })
                          }
                          required
                          maxLength={80}
                        />
                      </Field>
                      <Field label="Login" hint="3–40 znaków: litery, cyfry, kropka, myślnik">
                        <input
                          className={fieldClass}
                          value={coachForm.login}
                          onChange={(event) =>
                            setCoachForm({ ...coachForm, login: event.target.value })
                          }
                          required
                          maxLength={40}
                        />
                      </Field>
                      <Field label="Rola klubowa">
                        <select
                          className={fieldClass}
                          value={coachForm.club_role}
                          onChange={(event) =>
                            setCoachForm({ ...coachForm, club_role: event.target.value })
                          }
                        >
                          <option value="coach">Trener — widzi tylko swoich zawodników</option>
                          <option value="club_admin">Admin klubu — widzi cały klub</option>
                        </select>
                      </Field>
                      <Button type="submit" disabled={busy}>
                        Utwórz konto trenera
                      </Button>
                    </form>
                  </Card>

                  <Card>
                    <h3 className="text-lg font-extrabold">Zaproszenie istniejącego konta</h3>
                    <form onSubmit={inviteMember} className="mt-3 grid gap-3">
                      <Field label="Login istniejącego konta">
                        <input
                          className={fieldClass}
                          value={inviteForm.login}
                          onChange={(event) =>
                            setInviteForm({ ...inviteForm, login: event.target.value })
                          }
                          required
                          maxLength={40}
                        />
                      </Field>
                      <Field label="Rola klubowa">
                        <select
                          className={fieldClass}
                          value={inviteForm.club_role}
                          onChange={(event) =>
                            setInviteForm({ ...inviteForm, club_role: event.target.value })
                          }
                        >
                          <option value="coach">Trener</option>
                          <option value="club_admin">Admin klubu</option>
                          <option value="athlete">Zawodnik</option>
                        </select>
                      </Field>
                      <Button type="submit" disabled={busy}>
                        Dopisz do klubu
                      </Button>
                    </form>
                  </Card>

                  <Card>
                    <h3 className="text-lg font-extrabold">Nowy zawodnik klubu</h3>
                    <form onSubmit={createAthlete} className="mt-3 grid gap-3">
                      <Field label="Imię i nazwisko">
                        <input
                          className={fieldClass}
                          value={athleteForm.display_name}
                          onChange={(event) =>
                            setAthleteForm({ ...athleteForm, display_name: event.target.value })
                          }
                          required
                          maxLength={80}
                        />
                      </Field>
                      <Field label="Login">
                        <input
                          className={fieldClass}
                          value={athleteForm.login}
                          onChange={(event) =>
                            setAthleteForm({ ...athleteForm, login: event.target.value })
                          }
                          required
                          maxLength={40}
                        />
                      </Field>
                      <Field label="Trener zawodnika">
                        <select
                          className={fieldClass}
                          value={athleteForm.coach_id}
                          onChange={(event) =>
                            setAthleteForm({ ...athleteForm, coach_id: event.target.value })
                          }
                          required
                        >
                          {detail.coaches.map((coach) => (
                            <option key={coach.user_id} value={coach.user_id}>
                              {coach.display_name} ({roleLabel[coach.club_role]})
                            </option>
                          ))}
                        </select>
                      </Field>
                      <div className="grid grid-cols-2 gap-3">
                        <Field label="Płeć">
                          <select
                            className={fieldClass}
                            value={athleteForm.sex}
                            onChange={(event) =>
                              setAthleteForm({ ...athleteForm, sex: event.target.value })
                            }
                          >
                            <option value="male">Mężczyzna</option>
                            <option value="female">Kobieta</option>
                          </select>
                        </Field>
                        <Field label="Kategoria wagowa">
                          <input
                            className={fieldClass}
                            value={athleteForm.weight_category}
                            onChange={(event) =>
                              setAthleteForm({
                                ...athleteForm,
                                weight_category: event.target.value,
                              })
                            }
                            placeholder="np. 65"
                            maxLength={20}
                          />
                        </Field>
                      </div>
                      <Button type="submit" disabled={busy || !athleteForm.coach_id}>
                        Utwórz zawodnika
                      </Button>
                    </form>
                  </Card>

                  <Card>
                    <h3 className="text-lg font-extrabold">Dane klubu</h3>
                    <form onSubmit={saveClub} className="mt-3 grid gap-3">
                      <Field label="Nazwa klubu">
                        <input
                          className={fieldClass}
                          value={clubForm.name}
                          onChange={(event) => setClubForm({ ...clubForm, name: event.target.value })}
                          required
                          maxLength={120}
                        />
                      </Field>
                      <Field label="Miasto">
                        <input
                          className={fieldClass}
                          value={clubForm.city}
                          onChange={(event) => setClubForm({ ...clubForm, city: event.target.value })}
                          maxLength={80}
                        />
                      </Field>
                      <Field label="Adres">
                        <input
                          className={fieldClass}
                          value={clubForm.address}
                          onChange={(event) =>
                            setClubForm({ ...clubForm, address: event.target.value })
                          }
                          maxLength={160}
                        />
                      </Field>
                      <Field label="Opis">
                        <textarea
                          className={fieldClass}
                          value={clubForm.description}
                          onChange={(event) =>
                            setClubForm({ ...clubForm, description: event.target.value })
                          }
                          maxLength={500}
                          rows={3}
                        />
                      </Field>
                      <Button type="submit" disabled={busy}>
                        Zapisz dane klubu
                      </Button>
                    </form>
                  </Card>
                </div>
              ) : null}
            </>
          ) : (
            <Pending />
          )}
        </>
      )}

      {isSuperadmin ? (
        <Card>
          <h3 className="text-lg font-extrabold">Nowy klub</h3>
          <p className="mt-1 text-sm text-mute">
            Tylko superadmin zakłada kluby. Zostaniesz adminem nowego klubu i dopiszesz do niego
            trenerów.
          </p>
          <form onSubmit={createClub} className="mt-3 flex flex-wrap items-end gap-3">
            <div className="min-w-56 flex-1">
              <Field label="Nazwa klubu">
                <input
                  className={fieldClass}
                  value={newClub.name}
                  onChange={(event) => setNewClub({ ...newClub, name: event.target.value })}
                  required
                  maxLength={120}
                />
              </Field>
            </div>
            <div className="min-w-40">
              <Field label="Miasto">
                <input
                  className={fieldClass}
                  value={newClub.city}
                  onChange={(event) => setNewClub({ ...newClub, city: event.target.value })}
                  maxLength={80}
                />
              </Field>
            </div>
            <Button type="submit" disabled={busy}>
              Utwórz klub
            </Button>
          </form>
        </Card>
      ) : null}
    </div>
  );
}
