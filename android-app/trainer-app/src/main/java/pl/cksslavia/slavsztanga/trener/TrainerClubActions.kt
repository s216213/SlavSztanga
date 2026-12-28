package pl.cksslavia.slavsztanga.trener

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.AnnouncementBody
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.ClubMemberBody
import pl.cksslavia.slavsztanga.data.ConfirmSessionBody
import pl.cksslavia.slavsztanga.data.GroupBody
import pl.cksslavia.slavsztanga.data.GroupMembersBody
import pl.cksslavia.slavsztanga.data.NewClubCoachBody
import pl.cksslavia.slavsztanga.data.ReminderBody
import pl.cksslavia.slavsztanga.data.SessionRow

/**
 * Akcje trenera wydzielone z TrainerViewModel (limit ~500 linii na plik):
 * sesje pozaklubowe, przypomnienia/ogłoszenia, grupy, panel klubu
 * i wyciszanie powiadomień. Stan zostaje w TrainerViewModel.
 */
/** Potwierdzenie/odrzucenie sesji pozaklubowej zawodnika (Etap A). */
internal fun TrainerViewModel.confirmSession(row: SessionRow, confirmed: Boolean) =
    act(
        if (confirmed) "Sesja potwierdzona — zawodnik dostał powiadomienie."
        else "Sesja odrzucona — zawodnik dostał powiadomienie.",
    ) {
        shared.confirmSession(
            row.assignmentId,
            ConfirmSessionBody(if (confirmed) "confirmed" else "rejected"),
        )
        null
    }

internal fun TrainerViewModel.reminder(athleteId: String?, body: String) =
    act("Przypomnienie wysłane.") {
        ApiErrors.pushNote(shared.reminder(ReminderBody(athleteId = athleteId, body = body)))
    }

internal fun TrainerViewModel.announcement(title: String, body: String) =
    act("Ogłoszenie wysłane do zawodników.") {
        ApiErrors.pushNote(shared.announcement(AnnouncementBody(title = title, body = body)))
    }

internal fun TrainerViewModel.createGroup(name: String) =
    act("Grupa utworzona.") {
        shared.createGroup(GroupBody(name.trim()))
        null
    }

internal fun TrainerViewModel.renameGroup(groupId: String, name: String) =
    act("Nazwa grupy zapisana.") {
        shared.renameGroup(groupId, GroupBody(name.trim()))
        null
    }

internal fun TrainerViewModel.deleteGroup(groupId: String) =
    act("Grupa usunięta — zawodnicy zostali w klubie, tylko bez grupy.") {
        shared.deleteGroup(groupId)
        null
    }

internal fun TrainerViewModel.setGroupMembers(groupId: String, athleteIds: List<String>) =
    act("Skład grupy zapisany.") {
        shared.setGroupMembers(groupId, GroupMembersBody(athleteIds))
        null
    }

/** Przełączenie kontekstu klubu (konto w kilku klubach). */
internal fun TrainerViewModel.selectClub(clubId: String) {
    session.saveActiveClubId(clubId)
    refresh()
}

internal fun TrainerViewModel.createClubCoach(login: String, displayName: String, clubRole: String) =
    act("Konto trenerskie utworzone.") {
        val clubId = clubDetail?.club?.id ?: return@act null
        val created = shared.createClubCoach(
            clubId,
            NewClubCoachBody(login.trim(), displayName.trim(), clubRole),
        )
        clubTempPassword =
            "Hasło tymczasowe konta ${created.user.login}: ${created.temporaryPassword}"
        null
    }

internal fun TrainerViewModel.inviteClubMember(login: String, clubRole: String) =
    act("Konto dopisane do klubu.") {
        val clubId = clubDetail?.club?.id ?: return@act null
        shared.addClubMember(clubId, ClubMemberBody(login = login.trim(), clubRole = clubRole))
        null
    }

internal fun TrainerViewModel.changeClubRole(userId: String, clubRole: String) =
    act("Rola klubowa zmieniona.") {
        val clubId = clubDetail?.club?.id ?: return@act null
        shared.patchClubMember(clubId, userId, ClubMemberBody(clubRole = clubRole))
        null
    }

internal fun TrainerViewModel.removeClubMember(userId: String) =
    act("Konto usunięte z klubu.") {
        val clubId = clubDetail?.club?.id ?: return@act null
        shared.removeClubMember(clubId, userId)
        null
    }

/** Wyciszenie/odciszenie powiadomień od zawodnika (karta zawodnika). */
internal fun TrainerViewModel.setAthleteMuted(athleteId: String, muted: Boolean) {
    if (mutingAthleteId != null) return
    val previous = mutedAthleteIds
    mutedAthleteIds = if (muted) previous + athleteId else previous - athleteId
    mutingAthleteId = athleteId
    viewModelScope.launch {
        try {
            api.setMutedAthlete(athleteId, MutedBody(muted))
            toast(
                if (muted) "Powiadomienia od zawodnika wyciszone."
                else "Powiadomienia od zawodnika włączone.",
            )
        } catch (e: Exception) {
            mutedAthleteIds = previous
            toast(ApiErrors.message(e, "Nie udało się zmienić wyciszenia."))
        } finally {
            mutingAthleteId = null
        }
    }
}

