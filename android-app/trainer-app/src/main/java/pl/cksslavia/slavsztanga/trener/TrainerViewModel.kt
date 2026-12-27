package pl.cksslavia.slavsztanga.trener

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.AnnouncementBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.GroupBody
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.GroupMembersBody
import pl.cksslavia.slavsztanga.data.ClubDetail
import pl.cksslavia.slavsztanga.data.ClubMemberBody
import pl.cksslavia.slavsztanga.data.ClubRow
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.NewClubCoachBody
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.ReminderBody
import pl.cksslavia.slavsztanga.data.ConfirmSessionBody
import pl.cksslavia.slavsztanga.data.LocationStat
import pl.cksslavia.slavsztanga.data.ProgramRealization
import pl.cksslavia.slavsztanga.data.SessionRow
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.util.Clubs
import pl.cksslavia.slavsztanga.data.AttendanceSaveBody
import pl.cksslavia.slavsztanga.data.AttendanceSaveMark
import pl.cksslavia.slavsztanga.data.FlagStore
import pl.cksslavia.slavsztanga.data.OfflineStore
import pl.cksslavia.slavsztanga.data.QueuedPlanAssign
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.data.Medal
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.ui.PlayManualUpdateOffer
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.update.readClientHealth
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
@HiltViewModel
class TrainerViewModel @Inject constructor(
    private val api: TrainerApi,
    private val shared: SlavApi,
    private val offline: OfflineStore,
    private val push: PushRegistrar,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
    val session: SessionStore, private val flagStore: FlagStore,
) : ViewModel() {
    var dashboard by mutableStateOf<DashboardOut?>(null)
    var alerts by mutableStateOf<List<AlertRow>>(emptyList())
    var weeklySummaries by mutableStateOf<List<WeeklySummaryRow>>(emptyList())
    var athletes by mutableStateOf<List<AthleteRow>>(emptyList())
    var plans by mutableStateOf<List<PlanRow>>(emptyList())
    var attendance by mutableStateOf<List<AttendanceRow>>(emptyList())
    var dayDate by mutableStateOf(LocalDate.now(ZoneId.of("Europe/Warsaw")).toString())
    var createdPassword by mutableStateOf<String?>(null)
    var salaMode by mutableStateOf(true)
    var assignAthleteId by mutableStateOf<String?>(null)
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var requests by mutableStateOf<List<NotificationRow>>(emptyList())
    var me by mutableStateOf<MeView?>(null)
    var groups by mutableStateOf<List<GroupLite>>(emptyList())
    var clubs by mutableStateOf<List<ClubRow>>(emptyList())
    var clubDetail by mutableStateOf<ClubDetail?>(null)
    var clubTempPassword by mutableStateOf<String?>(null)
    var pendingSessions by mutableStateOf<List<SessionRow>>(emptyList())
    var locationStats by mutableStateOf<List<LocationStat>>(emptyList())
    var programRealizations by mutableStateOf<List<ProgramRealization>>(emptyList())
    /** Id zawodników wyciszonych przez trenera; [mutedLoaded] = pobrano z serwera/cache. */
    var mutedAthleteIds by mutableStateOf<Set<String>>(emptySet())
    var mutedLoaded by mutableStateOf(false)
    var mutingAthleteId by mutableStateOf<String?>(null)
    var teamSinclair by mutableStateOf<TeamSinclairOut?>(null)
    /** Osiągnięcia wybranego zawodnika (strona w Więcej). */
    var athleteMedals by mutableStateOf<List<Medal>>(emptyList())
    var athleteMedalsId by mutableStateOf<String?>(null)
    var athleteMedalsLoading by mutableStateOf(false)
    var loading by mutableStateOf(true)
    var refreshing by mutableStateOf(false)
    var fromCache by mutableStateOf(false)
    var pending by mutableStateOf(0)
    var conflicts by mutableStateOf(0)
    var lastUpdatedAt by mutableStateOf<Long?>(null)
    var busy by mutableStateOf(false)
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)
    var playUpdateOffer by mutableStateOf<PlayManualUpdateOffer?>(null)

    fun dismissPlayUpdate() {
        playUpdateOffer = null
    }

    /** Toasty per ekran: komunikat znika sam, nie wisi na wszystkich zakładkach. */
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts = _toasts.asSharedFlow()

    init {
        registerPush()
        viewModelScope.launch {
            offline.pruneOtherUsersCache()
            offline.pendingFlow().collect {
                pending = it
                if (it > 0) SyncWorker.enqueue(context)
            }
        }
        viewModelScope.launch { offline.conflictFlow().collect { conflicts = it } }
        viewModelScope.launch { offline.lastUpdatedFlow().collect { lastUpdatedAt = it } }
        refresh()
    }

    private fun toast(message: String) {
        _toasts.tryEmit(message)
    }

    private fun registerPush() {
        push.start { token ->
            viewModelScope.launch {
                repeat(3) { attempt ->
                    session.savePushToken(token)
                    if (runCatching { shared.device(DeviceBody(token, app = "trainer")) }.isSuccess) return@launch
                    kotlinx.coroutines.delay(3_000L * (attempt + 1))
                }
            }
        }
    }

    fun refresh() {
        registerPush()
        viewModelScope.launch {
            flagStore.refresh(shared) // flagi przy odświeżaniu
            refreshing = true
            try {
                dashboard = api.dashboard(dayDate)
                alerts = runCatching { api.alerts().alerts }.getOrDefault(emptyList())
                weeklySummaries = runCatching { api.weeklySummary().summaries }.getOrDefault(emptyList())
                runCatching { api.mutedAthletes().athleteIds }.getOrNull()?.let {
                    mutedAthleteIds = it.toSet()
                    mutedLoaded = true
                }
                runCatching { api.teamSinclair() }.getOrNull()?.let { teamSinclair = it }
                athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                plans = runCatching { api.plans().filter { !it.archived } }.getOrDefault(emptyList())
                attendance = runCatching { api.attendance(dayDate).marks }.getOrDefault(emptyList())
                ranking = runCatching { shared.ranking().rows }.getOrDefault(emptyList())
                requests = runCatching {
                    shared.notifications(audience = "coach").notifications.filter {
                        it.kind in setOf("plan_request", "presence", "question")
                    }
                }.getOrDefault(emptyList())
                me = runCatching { shared.me() }.getOrNull()
                groups = runCatching { shared.groups() }.getOrDefault(emptyList())
                clubs = runCatching { shared.clubs().clubs }.getOrDefault(emptyList())
                val activeClub = Clubs.activeClubId(clubs.map { it.id }, session.activeClubId())
                clubDetail = activeClub?.let { clubId ->
                    runCatching { shared.club(clubId) }.getOrNull()
                }
                pendingSessions = runCatching { shared.pendingSessions().sessions }
                    .getOrDefault(emptyList())
                locationStats = runCatching { shared.statsByLocation().byLocation }
                    .getOrDefault(emptyList())
                programRealizations = runCatching {
                    shared.programs().programs
                        .filter { it.status == "published" }
                        .take(5)
                        .mapNotNull { program ->
                            runCatching { shared.programRealization(program.id) }.getOrNull()
                        }
                }.getOrDefault(emptyList())
                fromCache = false
                offline.write(
                    "trainer_snapshot",
                    TrainerSnapshot(
                        dashboard, alerts, athletes, plans, attendance, ranking,
                        requests, me, groups, clubs, clubDetail, pendingSessions,
                        locationStats, programRealizations,
                        mutedAthleteIds.toList(), teamSinclair,
                    ),
                )
            } catch (e: Exception) {
                // Offline: zawodnicy, plany i kalendarz z ostatniego pobrania
                // (cache per konto; panel klubu też, bez zmiany uprawnień —
                // serwer nadal egzekwuje zakres przy każdej synchronizacji).
                val hit = offline.read("trainer_snapshot", TrainerSnapshot::class.java)
                if (hit != null) {
                    val snap = hit.value
                    dashboard = snap.dashboard
                    alerts = snap.alerts
                    athletes = snap.athletes
                    plans = snap.plans
                    attendance = snap.attendance
                    ranking = snap.ranking
                    requests = snap.requests
                    me = snap.me
                    groups = snap.groups
                    clubs = snap.clubs
                    clubDetail = snap.clubDetail
                    pendingSessions = snap.pendingSessions
                    locationStats = snap.locationStats
                    programRealizations = snap.programRealizations
                    mutedAthleteIds = snap.mutedAthleteIds.orEmpty().toSet()
                    mutedLoaded = true
                    teamSinclair = snap.teamSinclair
                    fromCache = true
                } else {
                    toast(ApiErrors.message(e, "Nie udało się wczytać danych trenera."))
                }
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    private fun act(ok: String, block: suspend () -> String?) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val note = block()
                toast(ok + (note ?: ""))
                refresh()
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun assignPlan(planId: String, athleteIds: List<String>, date: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.assign(planId, AssignBody(date, athleteIds))
                toast("Plan przypisany — zawodnicy dostali powiadomienie.")
                refresh()
            } catch (_: java.io.IOException) {
                // Kolejka offline: przypisanie dojdzie po odzyskaniu sieci,
                // client_id chroni przed duplikatem i podwójnym powiadomieniem.
                val clientId = java.util.UUID.randomUUID().toString()
                val queued = offline.enqueue(
                    OutboxEntity.KIND_PLAN_ASSIGN,
                    clientId,
                    QueuedPlanAssign(planId, clientId, date, athleteIds),
                )
                SyncWorker.enqueue(context)
                toast(if (queued) "Zapisano offline — plan przypisze się po odzyskaniu sieci." else "Brak połączenia — zapis offline jest wyłączony.")
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun shiftDay(days: Long) {
        dayDate = LocalDate.parse(dayDate).plusDays(days).toString()
        refresh()
    }

    fun markAllPresent() {
        if (busy || attendance.isEmpty()) return
        viewModelScope.launch {
            busy = true
            try {
                api.markAttendance(
                    AttendanceMarkBody(
                        dayDate,
                        attendance.map { AttendanceMark(it.athleteId, present = true) },
                    ),
                )
                toast("Wszyscy obecni.")
                refresh()
            } catch (_: java.io.IOException) {
                attendance.forEach { row ->
                    val clientId = "attendance-$dayDate-${row.athleteId}"
                    offline.enqueue(
                        OutboxEntity.KIND_ATTENDANCE,
                        clientId,
                        AttendanceSaveBody(
                            dayDate,
                            listOf(AttendanceSaveMark(row.athleteId, present = true)),
                        ),
                    )
                }
                SyncWorker.enqueue(context)
                toast("Zapisano offline — obecność dojdzie po odzyskaniu sieci.")
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun createAthlete(login: String, name: String, sex: String, birth: String, category: String, groupIds: List<String> = emptyList()) {
        if (busy) return
        createdPassword = null
        viewModelScope.launch {
            busy = true
            try {
                val created = api.createAthlete(
                    NewAthleteBody(login.trim(), name.trim(), sex, birth.ifBlank { null }, category.ifBlank { null }, groupIds.firstOrNull(), groupIds),
                )
                createdPassword = created.temporaryPassword
                toast("Zawodnik dodany. Hasło tymczasowe pokażemy raz.")
                refresh()
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun mark(athleteId: String, present: Boolean, excused: Boolean = false) {
        val today = dayDate
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.markAttendance(
                    AttendanceMarkBody(
                        today,
                        listOf(AttendanceMark(athleteId, present, excused = excused)),
                    ),
                )
                toast("Obecność zapisana.")
                refresh()
            } catch (_: java.io.IOException) {
                // Obecność offline: upsert po stronie serwera, więc ponowna
                // wysyłka z kolejki nie dubluje oznaczenia.
                val clientId = "attendance-$today-$athleteId"
                val queued = offline.enqueue(
                    OutboxEntity.KIND_ATTENDANCE,
                    clientId,
                    AttendanceSaveBody(
                        today,
                        listOf(AttendanceSaveMark(athleteId, present, excused = excused)),
                    ),
                )
                SyncWorker.enqueue(context)
                attendance = attendance.map {
                    if (it.athleteId == athleteId) {
                        // Ręczna zmiana trenera kasuje znacznik automatycznej
                        // nieobecności także w widoku offline.
                        it.copy(present = present, excused = excused, auto = false)
                    } else {
                        it
                    }
                }
                toast(if (queued) "Obecność zapisana offline — wyśle się po odzyskaniu sieci." else "Brak połączenia — zapis offline jest wyłączony.")
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    /** Potwierdzenie/odrzucenie sesji pozaklubowej zawodnika (Etap A). */
    fun confirmSession(row: SessionRow, confirmed: Boolean) =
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

    fun reminder(athleteId: String?, body: String) =
        act("Przypomnienie wysłane.") {
            ApiErrors.pushNote(shared.reminder(ReminderBody(athleteId = athleteId, body = body)))
        }

    fun announcement(title: String, body: String) =
        act("Ogłoszenie wysłane do zawodników.") {
            ApiErrors.pushNote(shared.announcement(AnnouncementBody(title = title, body = body)))
        }

    fun createGroup(name: String) =
        act("Grupa utworzona.") {
            shared.createGroup(GroupBody(name.trim()))
            null
        }

    fun renameGroup(groupId: String, name: String) =
        act("Nazwa grupy zapisana.") {
            shared.renameGroup(groupId, GroupBody(name.trim()))
            null
        }

    fun deleteGroup(groupId: String) =
        act("Grupa usunięta — zawodnicy zostali w klubie, tylko bez grupy.") {
            shared.deleteGroup(groupId)
            null
        }

    fun setGroupMembers(groupId: String, athleteIds: List<String>) =
        act("Skład grupy zapisany.") {
            shared.setGroupMembers(groupId, GroupMembersBody(athleteIds))
            null
        }

    /** Przełączenie kontekstu klubu (konto w kilku klubach). */
    fun selectClub(clubId: String) {
        session.saveActiveClubId(clubId)
        refresh()
    }

    fun createClubCoach(login: String, displayName: String, clubRole: String) =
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

    fun inviteClubMember(login: String, clubRole: String) =
        act("Konto dopisane do klubu.") {
            val clubId = clubDetail?.club?.id ?: return@act null
            shared.addClubMember(clubId, ClubMemberBody(login = login.trim(), clubRole = clubRole))
            null
        }

    fun changeClubRole(userId: String, clubRole: String) =
        act("Rola klubowa zmieniona.") {
            val clubId = clubDetail?.club?.id ?: return@act null
            shared.patchClubMember(clubId, userId, ClubMemberBody(clubRole = clubRole))
            null
        }

    fun removeClubMember(userId: String) =
        act("Konto usunięte z klubu.") {
            val clubId = clubDetail?.club?.id ?: return@act null
            shared.removeClubMember(clubId, userId)
            null
        }

    /** Wyciszenie/odciszenie powiadomień od zawodnika (karta zawodnika). */
    fun setAthleteMuted(athleteId: String, muted: Boolean) {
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

    suspend fun planDetail(planId: String): PlanDetail? =
        runCatching { api.plan(planId) }.getOrNull()

    suspend fun athleteForm(athleteId: String): AthleteForm? =
        runCatching { api.athleteForm(athleteId) }.getOrNull()

    /** Trener uzupełnia rekord zawodnika; onDone odświeża kartę zawodnika. */
    fun addRecord(
        athleteId: String,
        lift: String,
        weightKg: Double,
        achievedOn: String,
        onDone: () -> Unit,
    ) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.addRecord(AddRecordBody(athleteId, lift, weightKg, achievedOn))
                toast("Rekord zapisany.")
                onDone()
                refresh()
            } catch (e: Exception) {
                toast(ApiErrors.message(e, "Nie udało się zapisać rekordu."))
            } finally {
                busy = false
            }
        }
    }

    /** Wylogowanie wyrejestrowuje token FCM tego konta w aplikacji trenera. */
    fun logout() {
        val token = session.pushToken()
        viewModelScope.launch {
            if (token != null) {
                runCatching { shared.unregisterDevice(DeviceBody(token, app = "trainer")) }
            }
            // Cache panelu znika przy wylogowaniu; kolejka zapisu zostaje
            // per konto i wyśle się po zalogowaniu tego samego trenera.
            offline.clearCacheOnLogout()
            session.clear()
        }
    }

    fun loadAthleteMedals(athleteId: String) {
        if (athleteMedalsId == athleteId && athleteMedals.isNotEmpty()) return
        athleteMedalsId = athleteId
        athleteMedalsLoading = true
        viewModelScope.launch {
            athleteMedals = runCatching {
                shared.athleteAchievements(athleteId).achievements
            }.getOrDefault(emptyList())
            athleteMedalsLoading = false
        }
    }

    fun checkAndInstall() {
        if (updating) return
        viewModelScope.launch {
            updating = true
            updateMessage = null
            playUpdateOffer = null
            try {
                if (BuildConfig.IS_PLAY_BUILD) {
                    val health = withContext(Dispatchers.IO) { readClientHealth(trainerApp = true) }
                    if (health == null) {
                        updateMessage = "Nie udało się sprawdzić aktualizacji. Sprawdź połączenie i spróbuj ponownie."
                        return@launch
                    }
                    val installed = installedVersionCode(context)
                    if (!health.newerThan(installed)) {
                        updateMessage = "Masz najnowszą wersję."
                        return@launch
                    }
                    playUpdateOffer = PlayManualUpdateOffer(
                        required = health.updateRequired(installed),
                        remoteVersion = health.version,
                    )
                    return@launch
                }
                if (!updater.canRequestPackageInstalls()) {
                    updateMessage = "Zezwól na instalację z tej aplikacji w ustawieniach."
                    context.startActivity(updater.settingsIntentForUnknownSources())
                    return@launch
                }
                val info = updater.checkForUpdate()
                if (info == null) {
                    updateMessage = "Masz najnowszą wersję."
                    return@launch
                }
                updateMessage = "Pobieram ${info.version}…"
                val apk = updater.download(info)
                updateMessage = "Instaluję ${info.version}…"
                updater.install(apk)
            } catch (err: Exception) {
                updateMessage = err.message ?: "Aktualizacja nie powiodła się"
            } finally {
                updating = false
            }
        }
    }
}
