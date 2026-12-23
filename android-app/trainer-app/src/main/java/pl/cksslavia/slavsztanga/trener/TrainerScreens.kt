package pl.cksslavia.slavsztanga.trener

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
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
import pl.cksslavia.slavsztanga.util.Sessions
import pl.cksslavia.slavsztanga.data.AttendanceSaveBody
import pl.cksslavia.slavsztanga.data.AttendanceSaveMark
import pl.cksslavia.slavsztanga.data.OfflineStore
import pl.cksslavia.slavsztanga.data.QueuedPlanAssign
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.ui.OfflineBanner
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.ui.BottomTab
import pl.cksslavia.slavsztanga.ui.CoachStage2Section
import pl.cksslavia.slavsztanga.ui.EventsScreen
import pl.cksslavia.slavsztanga.ui.NotificationBell
import pl.cksslavia.slavsztanga.ui.SlavBottomBar
import pl.cksslavia.slavsztanga.ui.InboxScreen
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.AccentSelector
import pl.cksslavia.slavsztanga.ui.StyleSelector
import pl.cksslavia.slavsztanga.ui.AttendanceHeatmap
import pl.cksslavia.slavsztanga.ui.ChartHeader
import pl.cksslavia.slavsztanga.ui.GradientLineChart
import pl.cksslavia.slavsztanga.ui.HeatmapDay
import pl.cksslavia.slavsztanga.ui.ThemeModeSelector
import pl.cksslavia.slavsztanga.ui.infoColor
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.ui.PlayManualUpdateDialog
import pl.cksslavia.slavsztanga.ui.PlayManualUpdateOffer
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.update.readClientHealth
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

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

@HiltViewModel
class TrainerViewModel @Inject constructor(
    private val api: TrainerApi,
    private val shared: SlavApi,
    private val offline: OfflineStore,
    private val push: PushRegistrar,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
    val session: SessionStore,
) : ViewModel() {
    var dashboard by mutableStateOf<DashboardOut?>(null)
    var alerts by mutableStateOf<List<AlertRow>>(emptyList())
    var weeklySummaries by mutableStateOf<List<WeeklySummaryRow>>(emptyList())
    var athletes by mutableStateOf<List<AthleteRow>>(emptyList())
    var plans by mutableStateOf<List<PlanRow>>(emptyList())
    var attendance by mutableStateOf<List<AttendanceRow>>(emptyList())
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
            refreshing = true
            try {
                dashboard = api.dashboard()
                alerts = runCatching { api.alerts().alerts }.getOrDefault(emptyList())
                weeklySummaries = runCatching { api.weeklySummary().summaries }.getOrDefault(emptyList())
                runCatching { api.mutedAthletes().athleteIds }.getOrNull()?.let {
                    mutedAthleteIds = it.toSet()
                    mutedLoaded = true
                }
                runCatching { api.teamSinclair() }.getOrNull()?.let { teamSinclair = it }
                athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                plans = runCatching { api.plans().filter { !it.archived } }.getOrDefault(emptyList())
                attendance = runCatching { api.attendance().marks }.getOrDefault(emptyList())
                ranking = runCatching { shared.ranking().rows }.getOrDefault(emptyList())
                requests = runCatching {
                    shared.notifications(audience = "coach").notifications.filter {
                        it.kind in setOf("plan_request", "presence", "wellbeing", "question")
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
                offline.enqueue(
                    OutboxEntity.KIND_PLAN_ASSIGN,
                    clientId,
                    QueuedPlanAssign(planId, clientId, date, athleteIds),
                )
                SyncWorker.enqueue(context)
                toast("Zapisano offline — plan przypisze się po odzyskaniu sieci.")
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun mark(athleteId: String, present: Boolean, excused: Boolean = false) {
        val today = LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()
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
                offline.enqueue(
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
                        it.copy(present = present, excused = excused)
                    } else {
                        it
                    }
                }
                toast("Obecność zapisana offline — wyśle się po odzyskaniu sieci.")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainerHome(model: TrainerViewModel = hiltViewModel()) {
    var tab by remember { mutableStateOf("day") }
    var morePage by remember { mutableStateOf<String?>(null) }
    var inbox by remember { mutableStateOf(false) }
    val deepLink by DeepLinkBus.pending.collectAsState()
    LaunchedEffect(deepLink) {
        when (DeepLinkBus.consume()) {
            DeepLinkTarget.INBOX -> inbox = true
            DeepLinkTarget.TODAY -> { inbox = false; tab = "day" }
            DeepLinkTarget.PLANS -> { inbox = false; tab = "plans" }
            DeepLinkTarget.EVENTS -> { inbox = false; tab = "events" }
            DeepLinkTarget.ATTENDANCE -> { inbox = false; tab = "more"; morePage = "attendance" }
            DeepLinkTarget.RECORDS, DeepLinkTarget.ACHIEVEMENTS -> {
                inbox = false; tab = "more"; morePage = "ranking"
            }
            DeepLinkTarget.MORE -> { inbox = false; tab = "more"; morePage = null }
            null -> Unit
        }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.toasts.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    if (inbox) {
        InboxScreen(onBack = { inbox = false; model.refresh() }, audience = "coach")
    } else {
        val tabs = listOf(
            BottomTab("day", "Dzień", Icons.Filled.CalendarMonth),
            BottomTab("athletes", "Zawodnicy", Icons.Filled.People),
            BottomTab("plans", "Plany", Icons.Filled.FitnessCenter),
            BottomTab("events", "Zawody", Icons.Filled.EmojiEvents),
            BottomTab("more", "Więcej", Icons.Filled.Leaderboard),
        )
        if (tab == "events") {
            Column(Modifier.fillMaxSize()) {
                OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt)
                Box(Modifier.weight(1f)) {
                    EventsScreen(
                trainer = true,
                        bottomBar = {
                            SlavBottomBar(tabs = tabs, selectedId = tab, onSelect = { tab = it })
                        },
                    )
                }
            }
        } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("SlavSztanga Trener", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            model.me?.user?.displayName?.let {
                                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    },
                    actions = {
                        NotificationBell(onClick = { inbox = true }, audience = "coach")
                        IconButton(onClick = { model.logout() }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Filled.Logout, contentDescription = "Wyloguj")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            bottomBar = {
                SlavBottomBar(tabs = tabs, selectedId = tab, onSelect = { tab = it })
            },
        ) { padding ->
            if (tab == "plans") {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    PlanCreatorRoot()
                }
                return@Scaffold
            }
            PullToRefreshBox(
                isRefreshing = model.refreshing,
                onRefresh = { model.refresh() },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt)
                    }
                    item { Spacer(Modifier.height(4.dp)) }
                    if (model.loading && model.dashboard == null) {
                        items(4) { SkeletonCard() }
                    } else {
                        when (tab) {
                            "day" -> dayTab(model, openInbox = { inbox = true }, openPlans = { tab = "plans" })
                            "athletes" -> athletesTab(model)
                                                    else -> moreTab(model, openInbox = { inbox = true }, page = morePage, onPage = { morePage = it })
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
        }
    }
}

// ---------------------------------------------------------------------------
// Wspólne komponenty
// ---------------------------------------------------------------------------

@Composable
private fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun SkeletonCard() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth().height(92.dp),
    ) {}
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, body: String, cta: String? = null, onCta: (() -> Unit)? = null) {
    Card {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            if (cta != null && onCta != null) {
                Button(onClick = onCta, shape = Pill, modifier = Modifier.height(44.dp)) {
                    Text(cta, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int = 48) {
    val initials = name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials.ifBlank { "?" },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size / 2.6).sp,
        )
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(top = 4.dp))
}

private fun statusLabel(status: String): String = when (status) {
    "finished" -> "Skończył"
    "in_progress" -> "W trakcie"
    "absent" -> "Nieobecny"
    "not_started" -> "Nie zaczął"
    "no_plan" -> "Brak planu"
    else -> "Brak danych"
}

@Composable
private fun statusColor(status: String): Color = when (status) {
    "finished" -> successColor()
    "in_progress" -> MaterialTheme.colorScheme.primary
    "absent" -> MaterialTheme.colorScheme.error
    "no_plan" -> warningColor()
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun polishDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("pl", "PL")))
        .replaceFirstChar { it.uppercase() }

private fun kg(value: Double?): String =
    value?.let { if (it % 1.0 == 0.0) "${it.toInt()} kg" else "%.1f kg".format(it) } ?: "—"

// ---------------------------------------------------------------------------
// Dzień trenera
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.dayTab(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    openPlans: () -> Unit,
) {
    val dash = model.dashboard
    item {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Dzień trenera", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text(
                polishDate(LocalDate.now(ZoneId.of("Europe/Warsaw"))),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        }
    }
    if (dash == null) {
        item {
            EmptyState(
                Icons.Filled.CalendarMonth,
                "Brak danych dnia",
                "Nie udało się wczytać podsumowania. Pociągnij w dół, żeby odświeżyć.",
                "Odśwież",
            ) { model.refresh() }
        }
        return
    }
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Zawodnicy", dash.summary.total, Modifier.weight(1f))
            StatCard("W trakcie", dash.summary.inProgress, Modifier.weight(1f))
            StatCard("Skończyło", dash.summary.finished, Modifier.weight(1f))
            StatCard("Nieobecni", dash.summary.absent, Modifier.weight(1f))
        }
    }
    val unreadRequests = model.requests.filter { it.readAt == null }
    if (unreadRequests.isNotEmpty()) {
        item { SectionTitle("Prośby i zgłoszenia (${unreadRequests.size})") }
        items(unreadRequests.take(5)) { request ->
            Card(onClick = openInbox) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(request.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            request.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (model.pendingSessions.isNotEmpty()) {
        item { SectionTitle("Sesje pozaklubowe do potwierdzenia (${model.pendingSessions.size})") }
        items(model.pendingSessions) { row ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${row.displayName ?: "Zawodnik"} · ${row.planName}",
                        fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    )
                    Text(
                        "${row.date} · " + Sessions.badge(
                            row.locationType, row.locationName, row.startsAtTime,
                        ) + " · " + Sessions.sessionTypeLabel(row.sessionType),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { model.confirmSession(row, true) },
                            enabled = !model.busy,
                            shape = Pill, modifier = Modifier.weight(1f).height(42.dp),
                        ) { Text("Potwierdź", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { model.confirmSession(row, false) },
                            enabled = !model.busy,
                            shape = Pill, modifier = Modifier.weight(1f).height(42.dp),
                        ) {
                            Text(
                                "Odrzuć",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
    val activeStats = model.locationStats.filter {
        it.plannedSessions > 0 || it.volumeKg > 0 || it.attendanceMarked > 0
    }
    if (activeStats.isNotEmpty()) {
        item { SectionTitle("Frekwencja i objętość wg miejsca") }
        items(activeStats) { stat ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stat.locationLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Sesje ${stat.completedSessions}/${stat.plannedSessions} " +
                            "(${stat.completionPercent.toInt()}%) · objętość ${kg(stat.volumeKg)}" +
                            if (stat.attendanceMarked > 0) {
                                " · obecność ${stat.attendancePresent}/${stat.attendanceMarked} " +
                                    "(${stat.attendancePercent.toInt()}%)"
                            } else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
            }
        }
    }
    if (model.programRealizations.isNotEmpty()) {
        item { SectionTitle("Realizacja programów") }
        items(model.programRealizations) { realization ->
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(realization.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Wykonane ${realization.done}/${realization.planned} " +
                            "(${realization.completionPercent.toInt()}%) · pominięte " +
                            "${realization.missed} · dodatkowe własne ${realization.extraSessions}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    LinearProgressIndicator(
                        progress = {
                            (realization.completionPercent / 100.0).toFloat().coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(Pill),
                    )
                    val current = realization.weekRows.firstOrNull { it.upcoming > 0 }
                        ?: realization.weekRows.lastOrNull()
                    current?.let { week ->
                        Text(
                            "Tydzień ${week.weekNo}: wykonane ${week.done}, pominięte " +
                                "${week.missed}, nadchodzące ${week.upcoming}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
    if (model.alerts.isNotEmpty()) {
        item { SectionTitle("Alerty") }
        items(model.alerts) { alert ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = warningColor())
                    Column(Modifier.weight(1f)) {
                        Text(alert.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(alert.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    item { SectionTitle("Zawodnicy dziś") }
    if (dash.athletes.isEmpty()) {
        item {
            EmptyState(
                Icons.Filled.People,
                "Brak zawodników",
                "Dodaj zawodników w wersji webowej, a pojawią się tutaj ze statusami dnia.",
            )
        }
    }
    items(dash.athletes) { athlete ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(athlete.displayName)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        when {
                            !athlete.hasPlan -> "Bez planu na dziś"
                            else -> "${athlete.exerciseCount} ćwiczeń · serie ${athlete.setsDone}/${athlete.setsPlanned} · ${kg(athlete.volumeKg)}"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    if (athlete.hasPlan && athlete.setsPlanned > 0) {
                        LinearProgressIndicator(
                            progress = { (athlete.setsDone.toFloat() / athlete.setsPlanned).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(Pill),
                        )
                    }
                }
                Badge(statusLabel(athlete.status), statusColor(athlete.status))
            }
            if (!athlete.hasPlan) {
                OutlinedButton(onClick = openPlans, shape = Pill, modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    Text("Przypisz plan", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("$value", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------
// Zawodnicy
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.athletesTab(model: TrainerViewModel) {
    item { AthletesContent(model) }
}

@Composable
private fun AthletesContent(model: TrainerViewModel) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AthleteRow?>(null) }
    var reminder by remember { mutableStateOf("") }
    var form by remember { mutableStateOf<AthleteForm?>(null) }
    LaunchedEffect(selected?.userId) {
        form = selected?.let { model.athleteForm(it.userId) }
    }
    val filtered = model.athletes.filter {
        query.isBlank() ||
            it.displayName.contains(query, ignoreCase = true) ||
            it.login.contains(query, ignoreCase = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Zawodnicy", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
        OutlinedTextField(
            query,
            { query = it },
            label = { Text("Szukaj zawodnika") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
            EmptyState(
                Icons.Filled.People,
                if (model.athletes.isEmpty()) "Brak zawodników" else "Nic tu nie ma",
                if (model.athletes.isEmpty()) {
                    "Dodaj zawodników w wersji webowej."
                } else {
                    "Żaden zawodnik nie pasuje do wyszukiwania."
                },
            )
        }
        filtered.forEach { athlete ->
            val dash = model.dashboard?.athletes?.firstOrNull { it.athleteId == athlete.userId }
            val mark = model.attendance.firstOrNull { it.athleteId == athlete.userId }
            Card(onClick = { selected = if (selected?.userId == athlete.userId) null else athlete }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(athlete.displayName)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            listOfNotNull(
                                athlete.login.takeIf { it.isNotBlank() },
                                athlete.weightCategory?.let { "kat. $it kg" },
                                athlete.groupName,
                            ).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (dash != null) Badge(statusLabel(dash.status), statusColor(dash.status))
                            Badge(
                                when {
                                    mark?.present == true -> "Obecny"
                                    mark?.excused == true -> "Usprawiedliwiony"
                                    mark?.present == false -> "Nieobecny"
                                    else -> "Brak oznaczenia"
                                },
                                when {
                                    mark?.present == true -> successColor()
                                    mark?.excused == true -> infoColor()
                                    mark?.present == false -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (athlete.userId in model.mutedAthleteIds) {
                                Badge("Wyciszony", MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selected?.userId == athlete.userId) {
                Card {
                    Text("Karta zawodnika", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    val current = form?.current
                    if (current != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniStat("Rwanie", kg(current.snatch))
                            MiniStat("Podrzut", kg(current.cleanAndJerk))
                            MiniStat("Dwubój", kg(current.total))
                            MiniStat("Sinclair", current.sinclair?.let { "%.1f".format(it) } ?: "—")
                        }
                        Text(
                            "Masa ciała: ${kg(current.bodyWeightKg)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        form?.recentPrs?.takeIf { it.isNotEmpty() }?.let { prs ->
                            Text("Ostatnie rekordy", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            prs.forEach { pr ->
                                Text(
                                    "${liftLabel(pr.lift)} ${kg(pr.weightKg)} · ${pr.achievedOn}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else {
                        Text(
                            "Brak rekordów — forma pojawi się po zalogowaniu treningów.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    val trendPoints = form?.trend.orEmpty().filter { it.sinclair != null }
                    if (trendPoints.size >= 2) {
                        ChartHeader(
                            "Forma i Sinclair (6 mies.)",
                            trendPoints.last().sinclair?.let { "%.1f pkt".format(Locale("pl"), it) },
                        )
                        GradientLineChart(
                            values = trendPoints.map { it.sinclair ?: 0.0 },
                            chartDescription = "Trend Sinclair zawodnika ${athlete.displayName} " +
                                "od ${trendPoints.first().month} do ${trendPoints.last().month}",
                            scaleFromZero = false,
                            heightDp = 140,
                        )
                    }
                    val heatmap = form?.attendance?.heatmap.orEmpty()
                    if (heatmap.isNotEmpty()) {
                        Text("Heatmapa obecności", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        AttendanceHeatmap(
                            marks = heatmap.mapNotNull { mark ->
                                runCatching { LocalDate.parse(mark.date) }.getOrNull()?.let { date ->
                                    date to when {
                                        mark.present && mark.late -> HeatmapDay.LATE
                                        mark.present -> HeatmapDay.PRESENT
                                        mark.excused -> HeatmapDay.EXCUSED
                                        else -> HeatmapDay.ABSENT
                                    }
                                }
                            }.toMap(),
                        )
                    }
                    Text("Obecność dziś", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    AttendanceActions(model, athlete.userId)
                    val muted = athlete.userId in model.mutedAthleteIds
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Wycisz powiadomienia", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                when {
                                    !model.mutedLoaded -> "Wczytuję ustawienia powiadomień…"
                                    muted -> "Powiadomienia od tego zawodnika są wyciszone."
                                    else -> "Nie dostaniesz powiadomień od tego zawodnika."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Switch(
                            checked = muted,
                            onCheckedChange = { model.setAthleteMuted(athlete.userId, it) },
                            enabled = model.mutedLoaded && model.mutingAthleteId == null,
                        )
                    }
                    OutlinedTextField(
                        reminder,
                        { reminder = it },
                        label = { Text("Przypomnienie do zawodnika") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                    )
                    Button(
                        onClick = {
                            if (reminder.isNotBlank()) {
                                model.reminder(athlete.userId, reminder.trim())
                                reminder = ""
                            }
                        },
                        enabled = !model.busy && reminder.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = Pill,
                    ) { Text("Wyślij przypomnienie", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

private fun liftLabel(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk" -> "Podrzut"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    "total" -> "Dwubój"
    else -> lift
}

@Composable
private fun AttendanceActions(model: TrainerViewModel, athleteId: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { model.mark(athleteId, true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Obecny", color = successColor(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(onClick = { model.mark(athleteId, false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Nieobecny", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(onClick = { model.mark(athleteId, false, excused = true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Uspraw.", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Więcej: hub kategorii i osobne strony (ranking/obecność/grupy/…)
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.moreTab(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    page: String?,
    onPage: (String?) -> Unit,
) {
    item { MoreContent(model, openInbox, page, onPage) }
}

/**
 * „Więcej” to hub kategorii, nie jedna długa lista: każda podstrona ma
 * tylko jedną kategorię (ranking / obecność / grupy / progresja /
 * ogłoszenie / skrzynka / wygląd / profil).
 */
@Composable
private fun MoreContent(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    page: String?,
    onPage: (String?) -> Unit,
) {
    when (page) {
        "ranking" -> MorePage("Ranking Sinclair", onPage) { RankingPage(model) }
        "attendance" -> MorePage("Obecność dziś", onPage) { AttendancePage(model) }
        "club" -> MorePage("Panel klubu", onPage) { ClubPage(model) }
        "groups" -> MorePage("Grupy", onPage) { GroupsContent(model) }
        "progression" -> MorePage("Progresja i gotowość", onPage) { CoachStage2Section() }
        "weekly" -> MorePage("Podsumowanie tygodnia", onPage) { WeeklySummaryPage(model) }
        "announcement" -> MorePage("Ogłoszenie do zawodników", onPage) { AnnouncementPage(model) }
        "appearance" -> MorePage("Wygląd", onPage) { AppearancePage() }
        "profile" -> MorePage("Profil i aplikacja", onPage) { ProfilePage(model) }
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Więcej", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text(
                "Wybierz kategorię — każda ma własną stronę.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            MoreCategoryRow(Icons.Filled.Leaderboard, "Ranking Sinclair", "Miejsca, dwubój i punkty Sinclair") { onPage("ranking") }
            MoreCategoryRow(Icons.Filled.EventAvailable, "Obecność dziś", "Oznacz obecnych, nieobecnych i usprawiedliwionych") { onPage("attendance") }
            MoreCategoryRow(Icons.Filled.Groups, "Panel klubu", "Trenerzy, grupy i zawodnicy klubu oraz role klubowe") { onPage("club") }
            MoreCategoryRow(Icons.Filled.Groups, "Grupy", "Składy grup i przypisywanie zawodników") { onPage("groups") }
            MoreCategoryRow(Icons.Filled.Summarize, "Podsumowanie tygodnia", "Treningi, opuszczenia, gotowość i rekordy z poprzedniego tygodnia") { onPage("weekly") }
            MoreCategoryRow(Icons.Filled.TrendingUp, "Progresja i gotowość", "Propozycje ciężarów i alerty drużyny") { onPage("progression") }
            MoreCategoryRow(Icons.Filled.Campaign, "Ogłoszenie do zawodników", "Wiadomość push i do skrzynki wszystkich zawodników") { onPage("announcement") }
            MoreCategoryRow(Icons.Filled.Notifications, "Skrzynka powiadomień", "Zgłoszenia zawodników i powiadomienia") { openInbox() }
            MoreCategoryRow(Icons.Filled.Palette, "Wygląd", "Motyw i akcent aplikacji") { onPage("appearance") }
            MoreCategoryRow(Icons.Filled.Person, "Profil i aplikacja", "Konto, wersja, aktualizacja i wylogowanie") { onPage("profile") }
        }
    }
}

@Composable
private fun MorePage(title: String, onPage: (String?) -> Unit, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { onPage(null) }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć do kategorii")
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
        }
        content()
    }
}

@Composable
private fun MoreCategoryRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeeklySummaryPage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.weeklySummaries.isEmpty()) {
            EmptyState(
                Icons.Filled.Summarize,
                "Brak podsumowania",
                "Pierwsze podsumowanie tygodnia pojawi się w poniedziałek rano.",
            )
        }
        model.weeklySummaries.forEach { item ->
            Card {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Tydzień od ${item.weekStart}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(item.summary, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun RankingPage(model: TrainerViewModel) {
    val ranked = model.ranking.filter { it.sinclair != null }
    val unranked = model.ranking.filter { it.sinclair == null }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TeamSinclairSection(model)
if (ranked.isEmpty()) {
    EmptyState(
        Icons.Filled.EmojiEvents,
        "Brak wyników w rankingu",
        "Miejsca i medale pojawią się, gdy zawodnicy będą mieli rekordy dwuboju i masę ciała.",
    )
}
ranked.forEachIndexed { index, row ->
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(
                        when (index) {
                            0 -> Color(0xFFFFD54F).copy(alpha = 0.35f)
                            1 -> Color(0xFFB0BEC5).copy(alpha = 0.35f)
                            2 -> Color(0xFFFFAB91).copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text("${index + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "Rwanie ${kg(row.snatch)} · Podrzut ${kg(row.cleanAndJerk)} · Dwubój ${kg(row.total)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "%.1f".format(row.sinclair),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
                Text("Sinclair", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}
if (unranked.isNotEmpty()) {
    Text("Bez wyniku", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    unranked.forEach { row ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(row.displayName, size = 40)
                Column(Modifier.weight(1f)) {
                    Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Brak rekordów dwuboju albo masy ciała",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                Badge("Bez miejsca", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
    }
}

/** Suma Sinclair drużyny: suma pkt, sklasyfikowani X/Y i wkłady zawodników. */
@Composable
private fun TeamSinclairSection(model: TrainerViewModel) {
    val team = model.teamSinclair
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Suma Sinclair drużyny", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(
                    if (team != null) {
                        "Sklasyfikowani ${team.classifiedCount}/${team.athletesCount} zawodników"
                    } else {
                        "Brak danych — suma pojawi się po połączeniu z serwerem."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (team != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "%.1f".format(Locale("pl"), team.totalSinclair),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                    )
                    Text("pkt Sinclair", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        if (team != null) {
            val contributions = team.rows.filter { it.sinclair != null }
                .sortedByDescending { it.sinclair }
            if (contributions.isEmpty()) {
                Text(
                    "Nikt nie jest jeszcze sklasyfikowany — wkłady pojawią się, " +
                        "gdy zawodnicy będą mieli rekordy dwuboju i masę ciała.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            } else {
                contributions.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Avatar(row.displayName, size = 36)
                        Column(Modifier.weight(1f)) {
                            Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                "Dwubój ${kg(row.total)} · masa ${kg(row.bodyWeightKg)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            "+%.1f pkt".format(Locale("pl"), row.sinclair),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementPage(model: TrainerViewModel) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var confirmAnnouncement by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
Card {
    Text(
        "Odbiorcy: ${model.athletes.size} zawodników (push + skrzynka w aplikacji).",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
    OutlinedTextField(title, { title = it }, label = { Text("Tytuł") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true)
    OutlinedTextField(body, { body = it }, label = { Text("Treść") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), minLines = 3)
    Button(
        onClick = { confirmAnnouncement = true },
        enabled = !model.busy && title.isNotBlank() && body.isNotBlank() && model.athletes.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = Pill,
    ) { Text("Wyślij ogłoszenie", fontWeight = FontWeight.Bold) }
    if (model.athletes.isEmpty()) {
        Text("Brak zawodników — ogłoszenie nie ma odbiorców.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}
    }
    if (confirmAnnouncement) {
        AlertDialog(
            onDismissRequest = { confirmAnnouncement = false },
            title = { Text("Wysłać ogłoszenie?") },
            text = { Text("„${title.trim()}” trafi do ${model.athletes.size} zawodników (push + skrzynka).") },
            confirmButton = {
                TextButton(onClick = {
                    model.announcement(title.trim(), body.trim())
                    title = ""
                    body = ""
                    confirmAnnouncement = false
                }) { Text("Wyślij") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAnnouncement = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun AttendancePage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
if (model.attendance.isEmpty()) {
    EmptyState(
        Icons.Filled.EventAvailable,
        "Brak listy obecności",
        "Zawodnicy pojawią się tutaj, gdy będą mieli konta i plany.",
    )
}
model.attendance.forEach { row ->
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(row.displayName, size = 40)
            Column(Modifier.weight(1f)) {
                Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    when {
                        row.present == true -> "Obecny"
                        row.excused == true -> "Usprawiedliwiony"
                        row.present == false -> "Nieobecny"
                        else -> "Brak oznaczenia"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Badge(
                when {
                    row.present == true -> "Obecny"
                    row.excused == true -> "Uspraw."
                    row.present == false -> "Nieobecny"
                    else -> "Do oznaczenia"
                },
                when {
                    row.present == true -> successColor()
                    row.excused == true -> infoColor()
                    row.present == false -> MaterialTheme.colorScheme.error
                    else -> warningColor()
                },
            )
        }
        AttendanceActions(model, row.athleteId)
    }
}
    }
}

@Composable
private fun AppearancePage() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
Card {
    Text("Motyw", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    ThemeModeSelector()
    Text("Akcent aplikacji", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    AccentSelector()
    Text("Styl interfejsu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    StyleSelector()
    Text(
        "Aplikacja trenera domyślnie startuje w ciemnym motywie. Systemowy podąża za ustawieniem telefonu, a wybór zapisuje się na tym urządzeniu.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
}
    }
}

@Composable
private fun ProfilePage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
Card {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(model.me?.user?.displayName ?: "Trener")
        Column(Modifier.weight(1f)) {
            Text(model.me?.user?.displayName ?: "Trener", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                listOfNotNull(
                    model.me?.user?.login,
                    when (model.me?.user?.role) {
                        "superadmin" -> "Superadmin"
                        "coach" -> "Trener"
                        else -> model.me?.user?.role
                    },
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
    Text("Wersja ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    Button(
        onClick = { model.checkAndInstall() },
        enabled = !model.updating,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = Pill,
    ) { Text(if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację", fontWeight = FontWeight.Bold) }
    model.updateMessage?.let { message ->
        Text(
            message,
            color = if (message.contains("nie powiodła") || message.contains("Nie udało")) MaterialTheme.colorScheme.error else successColor(),
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        )
    }
    OutlinedButton(onClick = { model.logout() }, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
        Icon(Icons.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Text("Wyloguj się", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
    }
}

    }
    model.playUpdateOffer?.let { offer ->
        PlayManualUpdateDialog(
            offer = offer,
            localVersion = BuildConfig.VERSION_NAME,
            onDismiss = { model.dismissPlayUpdate() },
        )
    }
}

// ---------------------------------------------------------------------------
// ---------------------------------------------------------------------------
// Panel klubu: trenerzy, grupy i zawodnicy klubu, role klubowe.
// Zakres egzekwuje backend: trener widzi tylko swoich zawodników i grupy,
// admin klubu cały klub i może tworzyć konta trenerskie oraz zapraszać.
// ---------------------------------------------------------------------------

@Composable
private fun ClubPage(model: TrainerViewModel) {
    val detail = model.clubDetail
    var coachName by remember { mutableStateOf("") }
    var coachLogin by remember { mutableStateOf("") }
    var coachIsAdmin by remember { mutableStateOf(false) }
    var inviteLogin by remember { mutableStateOf("") }
    var removeCoach by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.clubs.size > 1) {
            Card {
                Text("Kontekst klubu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                model.clubs.forEach { club ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().clickable { model.selectClub(club.id) }
                            .padding(vertical = 6.dp),
                    ) {
                        Icon(
                            if (club.id == detail?.club?.id) Icons.Filled.Check
                            else Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(club.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                Clubs.roleLabel(club.myRole),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        if (detail == null) {
            EmptyState(
                Icons.Filled.Groups,
                "Brak klubu",
                "Twoje konto nie należy jeszcze do żadnego klubu. Admin klubu albo superadmin może dopisać Cię do klubu.",
            )
            return@Column
        }

        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(detail.club.name, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    val place = listOf(detail.club.city, detail.club.address)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (place.isNotBlank()) {
                        Text(place, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
                Badge(
                    Clubs.roleLabel(detail.club.myRole),
                    if (detail.canManage) successColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                Clubs.scopeHint(detail.club.myRole, detail.canManage),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Trenerzy", detail.counts.coaches, Modifier.weight(1f))
                StatCard("Zawodnicy", detail.counts.athletes, Modifier.weight(1f))
                StatCard("Grupy", detail.counts.groups, Modifier.weight(1f))
            }
        }

        model.clubTempPassword?.let { note ->
            Card {
                Text(note, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Przekaż je właścicielowi konta; przy pierwszym logowaniu ustawi własne hasło.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        SectionTitle("Trenerzy klubu")
        if (detail.coaches.isEmpty()) {
            Text("Brak trenerów w klubie.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.coaches.forEach { coach ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(coach.displayName, size = 44)
                    Column(Modifier.weight(1f)) {
                        Text(coach.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "@${coach.login} · ${coach.athleteCount} zawodników · ${coach.groupCount} grup" +
                                if (coach.blocked) " · konto zablokowane" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Badge(
                        Clubs.roleLabel(coach.clubRole),
                        if (coach.clubRole == "club_admin") successColor()
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (detail.canManage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                model.changeClubRole(
                                    coach.userId,
                                    if (coach.clubRole == "club_admin") "coach" else "club_admin",
                                )
                            },
                            enabled = !model.busy,
                        ) {
                            Text(
                                if (coach.clubRole == "club_admin") "Zmień na trenera"
                                else "Mianuj adminem klubu",
                            )
                        }
                        OutlinedButton(
                            onClick = { removeCoach = coach.userId to coach.displayName },
                            enabled = !model.busy,
                        ) {
                            Text("Usuń z klubu")
                        }
                    }
                }
            }
        }

        SectionTitle("Grupy")
        if (detail.groups.isEmpty()) {
            Text("Brak grup w tym widoku.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.groups.forEach { group ->
            Card {
                Text(group.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Trener: ${group.coachName} · ${group.athleteCount} zawodników",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        SectionTitle("Zawodnicy")
        if (detail.athletes.isEmpty()) {
            Text("Brak zawodników w tym widoku.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        detail.athletes.forEach { athlete ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(athlete.displayName, size = 40)
                    Column(Modifier.weight(1f)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Trener: ${athlete.coachName}" +
                                (athlete.groupName?.let { " · $it" } ?: " · bez grupy") +
                                (athlete.weightCategory?.let { " · kat. $it" } ?: ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        if (detail.canManage) {
            SectionTitle("Nowe konto trenerskie")
            Card {
                OutlinedTextField(
                    value = coachName,
                    onValueChange = { coachName = it },
                    label = { Text("Imię i nazwisko trenera") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = coachLogin,
                    onValueChange = { coachLogin = it },
                    label = { Text("Login") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = coachIsAdmin, onCheckedChange = { coachIsAdmin = it })
                    Text("Admin klubu (widzi cały klub)", fontSize = 14.sp)
                }
                Button(
                    onClick = {
                        model.createClubCoach(
                            coachLogin,
                            coachName,
                            if (coachIsAdmin) "club_admin" else "coach",
                        )
                        coachName = ""
                        coachLogin = ""
                        coachIsAdmin = false
                    },
                    enabled = !model.busy && coachName.trim().length >= 2 && coachLogin.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Utwórz konto trenera")
                }
            }

            SectionTitle("Zaproszenie istniejącego konta")
            Card {
                OutlinedTextField(
                    value = inviteLogin,
                    onValueChange = { inviteLogin = it },
                    label = { Text("Login istniejącego konta trenera") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        model.inviteClubMember(inviteLogin, "coach")
                        inviteLogin = ""
                    },
                    enabled = !model.busy && inviteLogin.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Dopisz trenera do klubu")
                }
            }
        }
    }

    removeCoach?.let { (userId, name) ->
        AlertDialog(
            onDismissRequest = { removeCoach = null },
            title = { Text("Usunąć z klubu?") },
            text = {
                Text(
                    "Konto $name straci przynależność do tego klubu. Konto i dziennik zostają. " +
                        "Trenera z zawodnikami w klubie najpierw trzeba odciążyć.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    model.removeClubMember(userId)
                    removeCoach = null
                }) { Text("Usuń z klubu") }
            },
            dismissButton = {
                TextButton(onClick = { removeCoach = null }) { Text("Anuluj") }
            },
        )
    }
}

// Grupy: tworzenie, zmiana nazwy, skład i usuwanie (zawodnicy zostają).
// ---------------------------------------------------------------------------

@Composable
private fun GroupsContent(model: TrainerViewModel) {
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GroupLite?>(null) }
    var renameText by remember { mutableStateOf("") }
    var membersTarget by remember { mutableStateOf<GroupLite?>(null) }
    var deleteTarget by remember { mutableStateOf<GroupLite?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.groups.isEmpty()) {
            EmptyState(
                Icons.Filled.Groups,
                "Brak grup",
                "Utwórz pierwszą grupę, np. według kategorii wagowej albo poziomu, i przypisz do niej zawodników.",
            )
        }
        model.groups.forEach { group ->
            val members = model.athletes.filter { it.userId in group.athleteIds.orEmpty() }
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(group.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            when (group.athleteCount) {
                                0 -> "Brak zawodników"
                                1 -> "1 zawodnik"
                                else -> "${group.athleteCount} zawodników"
                            } + if (members.isNotEmpty()) {
                                " · " + members.joinToString { it.displayName }
                            } else {
                                ""
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    IconButton(onClick = {
                        renameTarget = group
                        renameText = group.name
                    }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Zmień nazwę grupy ${group.name}")
                    }
                    IconButton(onClick = { deleteTarget = group }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Usuń grupę ${group.name}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { membersTarget = group },
                    enabled = !model.busy,
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                ) { Text("Przypisz zawodników", fontWeight = FontWeight.Bold) }
            }
        }
        Card {
            Text("Nowa grupa", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            OutlinedTextField(
                newName,
                { newName = it },
                label = { Text("Nazwa grupy") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    model.createGroup(newName)
                    newName = ""
                },
                enabled = !model.busy && newName.trim().length >= 2,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) { Text("Utwórz grupę", fontWeight = FontWeight.Bold) }
        }
    }
    renameTarget?.let { group ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Nazwa grupy") },
            text = {
                OutlinedTextField(
                    renameText,
                    { renameText = it },
                    label = { Text("Nazwa") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.renameGroup(group.id, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.trim().length >= 2,
                ) { Text("Zapisz") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Anuluj") }
            },
        )
    }
    membersTarget?.let { group ->
        var selected by remember(group.id) {
            mutableStateOf(group.athleteIds.orEmpty().toSet())
        }
        AlertDialog(
            onDismissRequest = { membersTarget = null },
            title = { Text("Skład grupy „${group.name}”") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (model.athletes.isEmpty()) {
                        Text(
                            "Brak zawodników do przypisania.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    model.athletes.forEach { athlete ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (athlete.userId in selected) {
                                        selected - athlete.userId
                                    } else {
                                        selected + athlete.userId
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = athlete.userId in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) {
                                        selected + athlete.userId
                                    } else {
                                        selected - athlete.userId
                                    }
                                },
                            )
                            Column {
                                Text(athlete.displayName, fontWeight = FontWeight.Medium)
                                athlete.groupName?.takeIf { it != group.name }?.let { other ->
                                    Text(
                                        "obecnie: $other",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "Odznaczeni zawodnicy zostaną wypisani z grupy — ich konta i dzienniki zostają bez zmian.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    model.setGroupMembers(group.id, selected.toList())
                    membersTarget = null
                }) { Text("Zapisz skład") }
            },
            dismissButton = {
                TextButton(onClick = { membersTarget = null }) { Text("Anuluj") }
            },
        )
    }
    deleteTarget?.let { group ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Usunąć grupę „${group.name}”?") },
            text = {
                Text(
                    "Zawodnicy (${group.athleteCount}) nie zostaną usunięci — stracą tylko przypisanie do tej grupy. Planów i dzienników to nie rusza.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteGroup(group.id)
                    deleteTarget = null
                }) {
                    Text("Usuń grupę", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Anuluj") }
            },
        )
    }
}
