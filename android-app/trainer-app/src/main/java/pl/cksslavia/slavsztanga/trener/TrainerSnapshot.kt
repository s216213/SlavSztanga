package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.ClubDetail
import pl.cksslavia.slavsztanga.data.ClubRow
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.LocationStat
import pl.cksslavia.slavsztanga.data.ProgramRealization
import pl.cksslavia.slavsztanga.data.SessionRow

/** Ostatni komplet danych panelu trenera do odczytu offline. */
data class TrainerSnapshot(
    val dashboard: DashboardOut? = null,
    val alerts: List<AlertRow> = emptyList(),
    val athletes: List<AthleteRow> = emptyList(),
    val plans: List<PlanRow> = emptyList(),
    val attendance: List<AttendanceRow> = emptyList(),
    val ranking: List<RankRow> = emptyList(),
    val requests: List<NotificationRow> = emptyList(),
    val me: MeView? = null,
    val groups: List<GroupLite> = emptyList(),
    val clubs: List<ClubRow> = emptyList(),
    val clubDetail: ClubDetail? = null,
    val pendingSessions: List<SessionRow> = emptyList(),
    val locationStats: List<LocationStat> = emptyList(),
    val programRealizations: List<ProgramRealization> = emptyList(),
    val mutedAthleteIds: List<String> = emptyList(),
    val teamSinclair: TeamSinclairOut? = null,
)
