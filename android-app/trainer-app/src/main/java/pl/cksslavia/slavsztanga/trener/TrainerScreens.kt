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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.AnnouncementBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.ReminderBody
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.ui.EventsScreen
import pl.cksslavia.slavsztanga.ui.InboxScreen
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.update.AppUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class TrainerViewModel @Inject constructor(
    private val api: TrainerApi,
    private val shared: SlavApi,
    private val push: PushRegistrar,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
    val session: SessionStore,
) : ViewModel() {
    var dashboard by mutableStateOf<DashboardOut?>(null)
    var alerts by mutableStateOf<List<AlertRow>>(emptyList())
    var athletes by mutableStateOf<List<AthleteRow>>(emptyList())
    var plans by mutableStateOf<List<PlanRow>>(emptyList())
    var attendance by mutableStateOf<List<AttendanceRow>>(emptyList())
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var requests by mutableStateOf<List<NotificationRow>>(emptyList())
    var me by mutableStateOf<MeView?>(null)
    var loading by mutableStateOf(true)
    var refreshing by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)

    /** Toasty per ekran: komunikat znika sam, nie wisi na wszystkich zakładkach. */
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts = _toasts.asSharedFlow()

    init {
        registerPush()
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
                athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                plans = runCatching { api.plans().filter { !it.archived } }.getOrDefault(emptyList())
                attendance = runCatching { api.attendance().marks }.getOrDefault(emptyList())
                ranking = runCatching { shared.ranking().rows }.getOrDefault(emptyList())
                requests = runCatching {
                    shared.notifications().notifications.filter {
                        it.kind in setOf("plan_request", "presence", "wellbeing", "question")
                    }
                }.getOrDefault(emptyList())
                me = runCatching { shared.me() }.getOrNull()
            } catch (e: Exception) {
                toast(ApiErrors.message(e, "Nie udało się wczytać danych trenera."))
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

    fun assignPlan(planId: String, athleteIds: List<String>, date: String) =
        act("Plan przypisany — zawodnicy dostali powiadomienie.") {
            api.assign(planId, AssignBody(date, athleteIds))
            null
        }

    fun mark(athleteId: String, present: Boolean, excused: Boolean = false) {
        val today = LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()
        act("Obecność zapisana.") {
            api.markAttendance(AttendanceMarkBody(today, listOf(AttendanceMark(athleteId, present, excused = excused))))
            null
        }
    }

    fun reminder(athleteId: String?, body: String) =
        act("Przypomnienie wysłane.") {
            ApiErrors.pushNote(shared.reminder(ReminderBody(athleteId = athleteId, body = body)))
        }

    fun announcement(title: String, body: String) =
        act("Ogłoszenie wysłane do zawodników.") {
            ApiErrors.pushNote(shared.announcement(AnnouncementBody(title = title, body = body)))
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
            session.clear()
        }
    }

    fun checkAndInstall() {
        if (updating) return
        viewModelScope.launch {
            updating = true
            updateMessage = null
            try {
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

private data class Tab(val id: String, val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainerHome(model: TrainerViewModel = hiltViewModel()) {
    var tab by remember { mutableStateOf("day") }
    var inbox by remember { mutableStateOf(false) }
    val deepLink by DeepLinkBus.pending.collectAsState()
    LaunchedEffect(deepLink) {
        when (DeepLinkBus.consume()) {
            DeepLinkTarget.INBOX -> inbox = true
            DeepLinkTarget.TODAY -> { inbox = false; tab = "day" }
            DeepLinkTarget.PLANS -> { inbox = false; tab = "plans" }
            DeepLinkTarget.EVENTS -> { inbox = false; tab = "events" }
            DeepLinkTarget.ATTENDANCE, DeepLinkTarget.RECORDS,
            DeepLinkTarget.ACHIEVEMENTS, DeepLinkTarget.MORE -> { inbox = false; tab = "more" }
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
        InboxScreen(onBack = { inbox = false; model.refresh() })
        return
    }
    if (tab == "events") {
        EventsScreen(
            trainer = true,
            onBack = { tab = "day" },
            bottomBar = {
                NavigationBar {
                    listOf(
                        Tab("day", "Dzień", Icons.Filled.CalendarMonth),
                        Tab("athletes", "Zawodnicy", Icons.Filled.People),
                        Tab("plans", "Plany", Icons.Filled.FitnessCenter),
                        Tab("events", "Zawody", Icons.Filled.EmojiEvents),
                        Tab("more", "Więcej", Icons.Filled.Leaderboard),
                    ).forEach { item ->
                        NavigationBarItem(
                            selected = tab == item.id,
                            onClick = { tab = item.id },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                        )
                    }
                }
            },
        )
        return
    }
    val tabs = listOf(
        Tab("day", "Dzień", Icons.Filled.CalendarMonth),
        Tab("athletes", "Zawodnicy", Icons.Filled.People),
        Tab("plans", "Plany", Icons.Filled.FitnessCenter),
        Tab("events", "Zawody", Icons.Filled.EmojiEvents),
        Tab("more", "Więcej", Icons.Filled.Leaderboard),
    )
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
                    IconButton(onClick = { inbox = true }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Powiadomienia i prośby")
                    }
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
            NavigationBar {
                tabs.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item.id,
                        onClick = { tab = item.id },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = model.refreshing,
            onRefresh = { model.refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                if (model.loading && model.dashboard == null) {
                    items(4) { SkeletonCard() }
                } else {
                    when (tab) {
                        "day" -> dayTab(model, openInbox = { inbox = true }, openPlans = { tab = "plans" })
                        "athletes" -> athletesTab(model)
                        "plans" -> plansTab(model)
                        else -> moreTab(model)
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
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
        shape = RoundedCornerShape(16.dp),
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
        shape = RoundedCornerShape(16.dp),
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
    "no_plan" -> Color(0xFFF9A825)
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
    if (model.alerts.isNotEmpty()) {
        item { SectionTitle("Alerty") }
        items(model.alerts) { alert ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = Color(0xFFF9A825))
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
        shape = RoundedCornerShape(16.dp),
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
                                    mark?.excused == true -> Color(0xFF42A5F5)
                                    mark?.present == false -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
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
                    Text("Obecność dziś", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    AttendanceActions(model, athlete.userId)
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
// Plany
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.plansTab(model: TrainerViewModel) {
    item { PlansContent(model) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlansContent(model: TrainerViewModel) {
    var selectedPlan by remember { mutableStateOf<PlanRow?>(null) }
    var detail by remember { mutableStateOf<PlanDetail?>(null) }
    var selectedAthletes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var date by remember { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Warsaw"))) }
    var showPicker by remember { mutableStateOf(false) }
    LaunchedEffect(selectedPlan?.id) {
        detail = selectedPlan?.let { model.planDetail(it.id) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Plany", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
        Text(
            "Wybierz plan, datę i zawodników. Pełna edycja planu jest w wersji webowej.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        if (model.plans.isEmpty()) {
            EmptyState(
                Icons.Filled.FitnessCenter,
                "Brak planów",
                "Utwórz pierwszy plan w wersji webowej, a potem przypiszesz go tutaj.",
            )
        }
        model.plans.forEach { plan ->
            val selected = selectedPlan?.id == plan.id
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                ),
                modifier = Modifier.fillMaxWidth().clickable { selectedPlan = plan },
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Filled.Check, contentDescription = "Wybrany", tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "${plan.itemCount} ćwiczeń${if (plan.notes.isNotBlank()) " · ${plan.notes}" else ""}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    if (selected) {
                        if (detail == null) {
                            Text("Wczytuję podgląd ćwiczeń…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        detail?.items?.forEachIndexed { index, item ->
                            Text(
                                "${index + 1}. ${item.exerciseName} — ${item.sets}×${item.reps}" +
                                    when (item.loadType) {
                                        "percent" -> " · ${item.loadValue.toInt()}%${item.sourceName?.let { " $it" } ?: ""}"
                                        "kg" -> " · ${kg(item.loadValue)}"
                                        else -> ""
                                    } +
                                    if (item.restSeconds > 0) " · przerwa ${item.restSeconds}s" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
        Card {
            Text("Przypisz plan", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            OutlinedButton(onClick = { showPicker = true }, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(polishDate(date), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text("Zawodnicy (${selectedAthletes.size} wybranych)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (model.athletes.isEmpty()) {
                Text("Brak zawodników do przypisania.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            model.athletes.forEach { athlete ->
                val checked = athlete.userId in selectedAthletes
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable {
                            selectedAthletes = if (checked) selectedAthletes - athlete.userId else selectedAthletes + athlete.userId
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            selectedAthletes = if (checked) selectedAthletes - athlete.userId else selectedAthletes + athlete.userId
                        },
                    )
                    Avatar(athlete.displayName, size = 36)
                    Column(Modifier.weight(1f)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        athlete.weightCategory?.let {
                            Text("kat. $it kg", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                    if (checked) Badge("Wybrany", successColor())
                }
            }
            val ready = selectedPlan != null && selectedAthletes.isNotEmpty()
            Text(
                when {
                    selectedPlan == null -> "Najpierw wybierz plan z listy powyżej."
                    selectedAthletes.isEmpty() -> "Zaznacz co najmniej jednego zawodnika."
                    else -> "„${selectedPlan?.name}” na ${polishDate(date)} dla ${selectedAthletes.size} zawodników."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Button(
                onClick = {
                    selectedPlan?.let { plan ->
                        model.assignPlan(plan.id, selectedAthletes.toList(), date.toString())
                    }
                },
                enabled = !model.busy && ready,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = Pill,
            ) { Text("Przypisz i powiadom zawodników", fontWeight = FontWeight.Bold) }
        }
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showPicker = false
                }) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Anuluj") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

// ---------------------------------------------------------------------------
// Więcej: ranking, ogłoszenie, obecność, profil/aplikacja
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.moreTab(model: TrainerViewModel) {
    item { MoreContent(model) }
}

@Composable
private fun MoreContent(model: TrainerViewModel) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var confirmAnnouncement by remember { mutableStateOf(false) }
    val ranked = model.ranking.filter { it.sinclair != null }
    val unranked = model.ranking.filter { it.sinclair == null }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ranking Sinclair", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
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

        SectionTitle("Ogłoszenie do zawodników")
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

        SectionTitle("Obecność dziś")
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
                            row.excused == true -> Color(0xFF42A5F5)
                            row.present == false -> MaterialTheme.colorScheme.error
                            else -> Color(0xFFF9A825)
                        },
                    )
                }
                AttendanceActions(model, row.athleteId)
            }
        }

        SectionTitle("Profil i aplikacja")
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
                    color = if (message.contains("nie powiodła")) MaterialTheme.colorScheme.error else successColor(),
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
