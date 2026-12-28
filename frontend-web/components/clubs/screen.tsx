"use client";

import Link from "next/link";
import { Modal } from "@/components/modal";
import { Badge, Button, Card, Empty, Field, Initials, Icon, Pending, fieldClass } from "@/components/ui";
import { athleteHref } from "@/lib/athletes";
import { pathAllowed } from "@/lib/routes";
import { athleteGroupsLabel } from "@/lib/groups";
import { categoryGroupsFor } from "@/lib/numbers";
import { ClubHeader, ClubSummary, ClubSwitcher } from "./cards";
import { roleLabel } from "./shared";
import { useClubs } from "./use-clubs";

export function ClubsScreen() {
  const {
    session,
    clubs,
    detail,
    error,
    setError,
    busy,
    tempPassword,
    coachForm,
    setCoachForm,
    inviteForm,
    setInviteForm,
    athleteForm,
    setAthleteForm,
    clubForm,
    setClubForm,
    newClub,
    setNewClub,
    openForm,
    setOpenForm,
    activeClubId,
    isSuperadmin,
    canManage,
    createCoach,
    inviteMember,
    createAthlete,
    saveClub,
    createClub,
    changeRole,
    removeMember,
  } = useClubs();

  if (clubs === null) return <Pending />;

  return (
    <div className="flex flex-col gap-5">
      <ClubHeader error={error} setError={setError} tempPassword={tempPassword} />

      {clubs.length === 0 ? (
        <Empty
          title="Brak klubu"
          text="Twoje konto nie należy jeszcze do żadnego klubu. Admin klubu albo superadmin może dopisać Cię do klubu."
        />
      ) : (
        <>
          <ClubSwitcher clubs={clubs} activeClubId={activeClubId} onSelectClub={session.setActiveClubId} />

          {detail ? (
            <>
              <ClubSummary detail={detail} isSuperadmin={isSuperadmin} canManage={canManage} />

              <Card className="rounded-[24px] p-4 sm:p-6">
                <h3 className="text-lg font-extrabold tracking-[-0.01em]">Trenerzy klubu</h3>
                <div className="mt-3 grid gap-2">
                  {detail.coaches.filter((coach) => isSuperadmin || !coach.hidden).map((coach) => (
                    <div
                      key={coach.user_id}
                      className="flex flex-wrap items-center gap-3 rounded-2xl border border-line bg-ink px-3.5 py-3"
                    >
                      <Initials name={coach.display_name} />
                      <div className="min-w-0 flex-1">
                        <p className="truncate font-bold">{coach.display_name}</p>
                        <p className="text-sm text-mute">
                          @{coach.login} · {coach.athlete_count} zawodników · {coach.group_count}{" "}
                          grup{coach.blocked ? " · konto zablokowane" : ""}
                        </p>
                      </div>
                      {isSuperadmin && coach.hidden ? <Badge tone="warn">Ukryte</Badge> : null}
                      <Badge tone={coach.club_role === "club_admin" ? "good" : "neutral"}>
                        {roleLabel[coach.club_role]}
                      </Badge>
                      {canManage ? (
                        <>
                          <select
                            className={`${fieldClass} w-full sm:w-auto`}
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
                <Card className="rounded-[24px] p-4 sm:p-6">
                  <h3 className="text-lg font-extrabold tracking-[-0.01em]">Grupy</h3>
                  <div className="mt-3 grid gap-2">
                    {detail.groups.map((group) => (
                      <div
                        key={group.id}
                        className="flex flex-wrap items-center gap-3 rounded-2xl border border-line bg-ink px-3.5 py-3"
                      >
                        <div className="min-w-0 flex-1">
                          <p className="truncate font-bold">{group.name}</p>
                          <p className="text-sm text-mute">
                            Trener: {group.coach_name} · {group.athlete_count} zawodników
                          </p>
                        </div>
                        {pathAllowed(session.mode, "/groups") ? (
                          <Link href="/groups" className="inline-flex min-h-12 items-center rounded-xl px-3 text-sm font-bold text-accent-text transition hover:bg-accent/10">
                            Zarządzaj
                          </Link>
                        ) : null}
                      </div>
                    ))}
                    {detail.groups.length === 0 ? (
                      <p className="text-sm text-mute">Brak grup w tym widoku.</p>
                    ) : null}
                  </div>
                </Card>

                <Card className="rounded-[24px] p-4 sm:p-6">
                  <h3 className="text-lg font-extrabold tracking-[-0.01em]">Zawodnicy</h3>
                  <div className="mt-3 grid gap-2">
                    {detail.athletes.filter((athlete) => isSuperadmin || !athlete.hidden).map((athlete) => (
                      <div
                        key={athlete.user_id}
                        className="flex flex-wrap items-center gap-3 rounded-2xl border border-line bg-ink px-3.5 py-3"
                      >
                        <Initials name={athlete.display_name} />
                        <div className="min-w-0 flex-1">
                          <p className="truncate font-bold">{athlete.display_name}</p>
                          <p className="text-sm text-mute">
                            Trener: {athlete.coach_name}
                            {athleteGroupsLabel(athlete) ? ` · ${athleteGroupsLabel(athlete)}` : " · bez grupy"}
                            {athlete.weight_category ? ` · kat. ${athlete.weight_category}` : ""}
                          </p>
                        </div>
                        {isSuperadmin && athlete.hidden ? <Badge tone="warn">Ukryte</Badge> : null}
                        {pathAllowed(session.mode, "/athletes") ? (
                          <Link
                            href={athleteHref(athlete.slug, athlete.user_id)}
                            className="inline-flex min-h-12 items-center rounded-xl px-3 text-sm font-bold text-accent-text transition hover:bg-accent/10"
                          >
                            Karta zawodnika
                          </Link>
                        ) : athlete.user_id === session.user?.id ? (
                          <Link href="/account" className="inline-flex min-h-12 items-center rounded-xl px-3 text-sm font-bold text-accent-text transition hover:bg-accent/10">
                            Profil
                          </Link>
                        ) : null}
                      </div>
                    ))}
                    {detail.athletes.length === 0 ? (
                      <p className="text-sm text-mute">Brak zawodników w tym widoku.</p>
                    ) : null}
                  </div>
                </Card>
              </div>

              {canManage ? (
                <div className="flex flex-wrap gap-2">
                  <Button onClick={() => setOpenForm("athlete")}>
                    <Icon name="plus" />
                    Nowy zawodnik
                  </Button>
                  <Button tone="line" onClick={() => setOpenForm("coach")}>
                    <Icon name="plus" />
                    Konto trenerskie
                  </Button>
                  <Button tone="line" onClick={() => setOpenForm("invite")}>
                    <Icon name="send" />
                    Zaproś istniejące konto
                  </Button>
                  <Button tone="line" onClick={() => setOpenForm("club")}>
                    <Icon name="edit" />
                    Dane klubu
                  </Button>
                </div>
              ) : null}

              <Modal
                open={openForm === "coach"}
                onClose={() => { if (!busy) setOpenForm(null); }}
                icon="athletes"
                title="Nowe konto trenerskie"
                hint="Konto dostanie hasło tymczasowe — pokażemy je po utworzeniu."
              >
<form onSubmit={createCoach} className="grid gap-3">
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
              </Modal>
              <Modal
                open={openForm === "invite"}
                onClose={() => { if (!busy) setOpenForm(null); }}
                icon="send"
                title="Zaproszenie istniejącego konta"
                hint="Dopiszesz istniejące konto do tego klubu z wybraną rolą klubową."
              >
<form onSubmit={inviteMember} className="grid gap-3">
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
              </Modal>
              <Modal
                open={openForm === "athlete"}
                onClose={() => { if (!busy) setOpenForm(null); }}
                icon="plus"
                title="Nowy zawodnik klubu"
                hint="Konto dostanie hasło tymczasowe — pokażemy je po utworzeniu."
              >
<form onSubmit={createAthlete} className="grid gap-3">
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
                          {detail.coaches.filter((coach) => isSuperadmin || !coach.hidden).map((coach) => (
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
                              setAthleteForm({ ...athleteForm, sex: event.target.value, weight_category: "" })
                            }
                          >
                            <option value="male">Mężczyzna</option>
                            <option value="female">Kobieta</option>
                          </select>
                        </Field>
                        <Field label="Kategoria wagowa" hint="PZPC 2026">
                          <select
                            className={fieldClass}
                            value={athleteForm.weight_category}
                            onChange={(event) =>
                              setAthleteForm({
                                ...athleteForm,
                                weight_category: event.target.value,
                              })
                            }
                          >
                            <option value="">—</option>
                            {categoryGroupsFor(athleteForm.sex).map(({ group, label, categories }) => (
                              <optgroup key={group} label={label}>
                                {categories.map((category) => (
                                  <option key={category} value={category}>
                                    {category} kg
                                  </option>
                                ))}
                              </optgroup>
                            ))}
                          </select>
                        </Field>
                      </div>
                      <Button type="submit" disabled={busy || !athleteForm.coach_id}>
                        Utwórz zawodnika
                      </Button>
                    </form>
              </Modal>
              <Modal
                open={openForm === "club"}
                onClose={() => { if (!busy) setOpenForm(null); }}
                icon="edit"
                title="Dane klubu"
              >
<form onSubmit={saveClub} className="grid gap-3">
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
              </Modal>
            </>
          ) : (
            <Pending />
          )}
        </>
      )}

      {isSuperadmin ? (
        <div className="flex flex-wrap items-center gap-3">
          <Button tone="line" onClick={() => setOpenForm("newClub")}>
            <Icon name="plus" />
            Nowy klub
          </Button>
          <p className="text-sm text-mute">
            Tylko superadmin zakłada kluby — zostaniesz adminem nowego klubu.
          </p>
        </div>
      ) : null}
      <Modal
        open={openForm === "newClub"}
        onClose={() => { if (!busy) setOpenForm(null); }}
        icon="plus"
        title="Nowy klub"
        hint="Zostaniesz adminem nowego klubu i dopiszesz do niego trenerów."
      >
<form onSubmit={createClub} className="grid gap-3">
            <div>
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
            <div>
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
      </Modal>
    </div>
  );
}
