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
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.ClubDetail
import pl.cksslavia.slavsztanga.data.ClubRow
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.RankRow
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
    internal val api: TrainerApi,
    internal val shared: SlavApi,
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
    var athleteMedalsError by mutableStateOf<String?>(null)
    /** Błąd/częściowy błąd odświeżania — nie mylić z pustymi danymi. */
    var loadError by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    var refreshing by mutableStateOf(false)
    var fromCache by mutableStateOf(false)
    var pending by mutableStateOf(0)
    var conflicts by mutableStateOf(0)
    /** Wpisy kolejki z błędem trwałym bieżącego konta (błąd + usuń). */
    var failedQueue by mutableStateOf<List<pl.cksslavia.slavsztanga.data.db.OutboxEntity>>(emptyList())
    fun deleteFailedQueue(clientId: String) {
        viewModelScope.launch { offline.deleteFailed(clientId) }
    }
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
        viewModelScope.launch { offline.failedFlow().collect { failedQueue = it } }
        viewModelScope.launch { offline.lastUpdatedFlow().collect { lastUpdatedAt = it } }
        refresh()
    }

    internal fun toast(message: String) {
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
                // Częściowe błędy nie kasują list do pustych: poprzednie dane
                // zostają, a loadError nazywa to, co się nie wczytało.
                val failed = mutableListOf<String>()
                suspend fun <T> part(name: String, current: T, fetch: suspend () -> T): T =
                    runCatching { fetch() }.getOrElse { failed += name; current }
                alerts = part("alerty", alerts) { api.alerts().alerts }
                weeklySummaries = part("podsumowanie tygodnia", weeklySummaries) { api.weeklySummary().summaries }
                runCatching { api.mutedAthletes().athleteIds }
                    .onSuccess { mutedAthleteIds = it.toSet(); mutedLoaded = true }
                    .onFailure { failed += "wyciszenia" }
                teamSinclair = part("Sinclair drużyny", teamSinclair) { api.teamSinclair() }
                athletes = part("zawodnicy", athletes) { api.athletes() }
                plans = part("plany", plans) { api.plans().filter { !it.archived } }
                attendance = part("obecność", attendance) { api.attendance(dayDate).marks }
                ranking = part("ranking", ranking) { shared.ranking().rows }
                requests = part("zgłoszenia", requests) {
                    shared.notifications(audience = "coach").notifications.filter {
                        it.kind in setOf("plan_request", "presence", "question")
                    }
                }
                me = part("profil", me) { shared.me() }
                groups = part("grupy", groups) { shared.groups() }
                clubs = part("kluby", clubs) { shared.clubs().clubs }
                val activeClub = Clubs.activeClubId(clubs.map { it.id }, session.activeClubId())
                clubDetail = if (activeClub == null) {
                    null
                } else {
                    part("panel klubu", clubDetail) { shared.club(activeClub) }
                }
                pendingSessions = part("sesje do potwierdzenia", pendingSessions) {
                    shared.pendingSessions().sessions
                }
                locationStats = part("statystyki miejsc", locationStats) {
                    shared.statsByLocation().byLocation
                }
                programRealizations = part("programy", programRealizations) {
                    shared.programs().programs
                        .filter { it.status == "published" }
                        .take(5)
                        .mapNotNull { program ->
                            runCatching { shared.programRealization(program.id) }.getOrNull()
                        }
                }
                loadError = if (failed.isEmpty()) {
                    null
                } else {
                    "Nie udało się wczytać: ${failed.joinToString(", ")}. " +
                        "Pokazuję poprzednie dane — sprawdź połączenie i odśwież."
                }
                fromCache = false
                if (failed.isEmpty()) {
                    offline.write(
                        "trainer_snapshot",
                        TrainerSnapshot(
                            dashboard, alerts, athletes, plans, attendance, ranking,
                            requests, me, groups, clubs, clubDetail, pendingSessions,
                            locationStats, programRealizations,
                            mutedAthleteIds.toList(), teamSinclair,
                        ),
                    )
                }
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
                    loadError = "Brak połączenia — pokazuję dane z ostatniego pobrania."
                } else {
                    loadError = ApiErrors.message(e, "Nie udało się wczytać danych trenera.")
                }
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    internal fun act(ok: String, block: suspend () -> String?) {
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

    /** Forma zawodnika; błąd sieci leci do wywołującego (nie pusty stan). */
    suspend fun athleteForm(athleteId: String): AthleteForm = api.athleteForm(athleteId)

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
            runCatching { shared.athleteAchievements(athleteId).achievements }
                .onSuccess { athleteMedals = it; athleteMedalsError = null }
                .onFailure {
                    athleteMedalsError = ApiErrors.message(it, "Nie udało się wczytać osiągnięć.")
                }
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
