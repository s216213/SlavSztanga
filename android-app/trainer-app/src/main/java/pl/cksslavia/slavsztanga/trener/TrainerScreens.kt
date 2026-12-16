package pl.cksslavia.slavsztanga.trener

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.data.AnnouncementBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.ReminderBody
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.ui.AuthErrorBanner
import pl.cksslavia.slavsztanga.ui.InboxScreen
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import java.time.LocalDate
import java.time.ZoneId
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
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var info by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)

    init {
        registerPush()
        refresh()
    }

    private fun registerPush() {
        push.start { token ->
            viewModelScope.launch {
                repeat(3) { attempt ->
                    if (runCatching { shared.device(DeviceBody(token)) }.isSuccess) return@launch
                    kotlinx.coroutines.delay(3_000L * (attempt + 1))
                }
            }
        }
    }

    fun refresh() {
        registerPush()
        viewModelScope.launch {
            loading = true
            try {
                dashboard = api.dashboard()
                alerts = runCatching { api.alerts().alerts }.getOrDefault(emptyList())
                athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                plans = runCatching { api.plans().filter { !it.archived } }.getOrDefault(emptyList())
                attendance = runCatching { api.attendance().marks }.getOrDefault(emptyList())
                ranking = runCatching { shared.ranking().rows }.getOrDefault(emptyList())
                error = null
            } catch (_: Exception) {
                error = "Nie udało się wczytać danych trenera."
            } finally {
                loading = false
            }
        }
    }

    private fun act(ok: String, block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            info = null
            error = null
            try {
                block()
                info = ok
                refresh()
            } catch (e: retrofit2.HttpException) {
                error = if (e.code() == 422) "Nie udało się — sprawdź dane albo limit wysyłek." else "Błąd serwera (${e.code()})."
            } catch (_: Exception) {
                error = "Brak połączenia z serwerem."
            } finally {
                busy = false
            }
        }
    }

    fun assignPlan(planId: String, athleteId: String, date: String) =
        act("Plan przypisany — zawodnik dostał powiadomienie.") { api.assign(planId, AssignBody(date, listOf(athleteId))) }

    fun mark(athleteId: String, present: Boolean, excused: Boolean = false) {
        val today = LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()
        act("Obecność zapisana.") {
            api.markAttendance(AttendanceMarkBody(today, listOf(AttendanceMark(athleteId, present, excused = excused))))
        }
    }

    fun reminder(athleteId: String?, body: String) =
        act("Przypomnienie wysłane.") { shared.reminder(ReminderBody(athleteId = athleteId, body = body)) }

    fun announcement(title: String, body: String) =
        act("Ogłoszenie wysłane do zawodników.") { shared.announcement(AnnouncementBody(title = title, body = body)) }

    fun logout() = session.clear()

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
    if (inbox) {
        InboxScreen(onBack = { inbox = false })
        return
    }
    val tabs = listOf(
        Tab("day", "Dzień", Icons.Filled.CalendarMonth),
        Tab("athletes", "Zawodnicy", Icons.Filled.People),
        Tab("plans", "Plany", Icons.Filled.FitnessCenter),
        Tab("more", "Więcej", Icons.Filled.Leaderboard),
    )
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SlavSztanga Trener", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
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
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            model.error?.let { AuthErrorBanner(it) }
            model.info?.let { Text(it, color = successColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            if (model.loading && model.dashboard == null) {
                Text("Ładowanie…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (tab) {
                "day" -> DayTab(model)
                "athletes" -> AthletesTab(model)
                "plans" -> PlansTab(model)
                else -> MoreTab(model)
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

private fun statusLabel(status: String): String = when (status) {
    "finished" -> "Skończył"
    "in_progress" -> "W trakcie"
    "absent" -> "Nieobecny"
    "not_started" -> "Nie zaczął"
    else -> status
}

@Composable
private fun DayTab(model: TrainerViewModel) {
    val dash = model.dashboard
    Text("Dzień trenera", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
    if (dash != null) {
        Card {
            Text(
                "Zawodników: ${dash.summary.total} · w trakcie: ${dash.summary.inProgress} · skończyło: ${dash.summary.finished} · nieobecni: ${dash.summary.absent}",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        dash.athletes.forEach { athlete ->
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            when {
                                !athlete.hasPlan -> "Brak planu na dziś"
                                else -> "${athlete.exerciseCount} ćwiczeń · serie ${athlete.setsDone}/${athlete.setsPlanned} · ${athlete.volumeKg.toInt()} kg"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Text(
                        statusLabel(athlete.status),
                        color = if (athlete.status == "finished") successColor() else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
                if (!athlete.hasPlan) {
                    Text("Prośby o plan znajdziesz w powiadomieniach (dzwonek u góry).", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        }
    }
    if (model.alerts.isNotEmpty()) {
        Text("Alerty", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        model.alerts.forEach { alert ->
            Card {
                Text(alert.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(alert.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun AthletesTab(model: TrainerViewModel) {
    var selected by remember { mutableStateOf<AthleteRow?>(null) }
    var reminder by remember { mutableStateOf("") }
    Text("Zawodnicy", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
    model.athletes.forEach { athlete ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().clickable { selected = athlete },
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    listOfNotNull(athlete.login, athlete.weightCategory?.let { "$it kg" }, athlete.groupName).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
    selected?.let { athlete ->
        Card {
            Text("Karta: ${athlete.displayName}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text("Obecność dziś", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { model.mark(athlete.userId, true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f)) {
                    Text("Obecny", color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = { model.mark(athlete.userId, false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f)) {
                    Text("Nieobecny", color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = { model.mark(athlete.userId, false, excused = true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f)) {
                    Text("Uspraw.", color = MaterialTheme.colorScheme.primary)
                }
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

@Composable
private fun PlansTab(model: TrainerViewModel) {
    var selectedPlan by remember { mutableStateOf<PlanRow?>(null) }
    var selectedAthlete by remember { mutableStateOf<AthleteRow?>(null) }
    var date by remember { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()) }
    Text("Plany", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
    Text("Wybierz plan i zawodnika, potem przypisz na datę. Pełna edycja planu jest w wersji webowej.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    model.plans.forEach { plan ->
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selectedPlan?.id == plan.id) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().clickable { selectedPlan = plan },
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("${plan.itemCount} ćwiczeń${if (plan.notes.isNotBlank()) " · ${plan.notes}" else ""}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
    Card {
        Text("Przypisz plan", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        OutlinedTextField(date, { date = it }, label = { Text("Data (RRRR-MM-DD)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true)
        model.athletes.forEach { athlete ->
            OutlinedButton(
                onClick = { selectedAthlete = athlete },
                shape = Pill,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, if (selectedAthlete?.userId == athlete.userId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            ) {
                Text(athlete.displayName, color = MaterialTheme.colorScheme.primary)
            }
        }
        Button(
            onClick = {
                val plan = selectedPlan
                val athlete = selectedAthlete
                if (plan != null && athlete != null) model.assignPlan(plan.id, athlete.userId, date.trim())
            },
            enabled = !model.busy && selectedPlan != null && selectedAthlete != null,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Pill,
        ) { Text("Przypisz i powiadom zawodnika", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun MoreTab(model: TrainerViewModel) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Text("Ranking Sinclair", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
    if (model.ranking.isEmpty()) {
        Text("Brak wyników w rankingu.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
    model.ranking.forEach { row ->
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${row.rank}. ${row.displayName}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(row.sinclair?.let { "%.1f".format(it) } ?: "—", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
            }
            Text(
                "Rwanie ${row.snatch?.toInt() ?: "—"} · Podrzut ${row.cleanAndJerk?.toInt() ?: "—"} · Dwubój ${row.total?.toInt() ?: "—"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
    Text("Ogłoszenie do zawodników", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
    Card {
        OutlinedTextField(title, { title = it }, label = { Text("Tytuł") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true)
        OutlinedTextField(body, { body = it }, label = { Text("Treść") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), minLines = 3)
        Button(
            onClick = {
                if (title.isNotBlank() && body.isNotBlank()) {
                    model.announcement(title.trim(), body.trim())
                    title = ""
                    body = ""
                }
            },
            enabled = !model.busy && title.isNotBlank() && body.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Pill,
        ) { Text("Wyślij ogłoszenie", fontWeight = FontWeight.Bold) }
    }
    Text("Obecność dziś", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
    model.attendance.forEach { row ->
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(
                    when {
                        row.present == true -> "Obecny"
                        row.excused == true -> "Usprawiedliwiony"
                        row.present == false -> "Nieobecny"
                        else -> "Brak oznaczenia"
                    },
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
        }
    }
    Text("Aplikacja", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
    Card {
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
    }
}
