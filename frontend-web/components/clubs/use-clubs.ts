"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { api } from "@/lib/api";
import { useSession } from "@/lib/session";
import type { Club, ClubDetail, ClubRole } from "@/lib/types";
import { roleLabel } from "./shared";

export function useClubs() {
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
  const [openForm, setOpenForm] = useState<"coach" | "invite" | "athlete" | "club" | "newClub" | null>(null);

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
        // Normalizacja: brakujące pola API nie mogą wywrócić całego panelu.
        const detail: ClubDetail = {
          ...data,
          club: {
            ...data.club,
            city: data.club?.city ?? "",
            address: data.club?.address ?? "",
            description: data.club?.description ?? "",
          },
          counts: data.counts ?? { coaches: 0, athletes: 0, groups: 0 },
          coaches: data.coaches ?? [],
          groups: data.groups ?? [],
          athletes: data.athletes ?? [],
        };
        setDetail(detail);
        setClubForm({
          name: detail.club.name ?? "",
          city: detail.club.city,
          address: detail.club.address,
          description: detail.club.description,
        });
        setAthleteForm((current) => ({
          ...current,
          coach_id: current.coach_id || (detail.coaches[0]?.user_id ?? ""),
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
      setOpenForm(null);
      feedback.toast(ok);
      await load();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Operacja nie powiodła się.");
    } finally {
      setBusy(false);
    }
  }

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
  return {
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
  };
}
