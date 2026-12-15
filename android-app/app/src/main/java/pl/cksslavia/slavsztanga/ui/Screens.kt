package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import pl.cksslavia.slavsztanga.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.BuildConfig
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.data.ConfirmBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.LoginBody
import pl.cksslavia.slavsztanga.data.NewLog
import pl.cksslavia.slavsztanga.data.NewSet
import pl.cksslavia.slavsztanga.data.PasswordBody
import pl.cksslavia.slavsztanga.data.PrCandidate
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.RecordsView
import pl.cksslavia.slavsztanga.data.ScheduleItem
import pl.cksslavia.slavsztanga.data.ScheduleOut
import pl.cksslavia.slavsztanga.data.ScheduleSession
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.data.WeightBody
import pl.cksslavia.slavsztanga.data.WorkoutLog
import pl.cksslavia.slavsztanga.data.db.CacheDao
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.data.db.ScheduleCache
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.util.adjustKg
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

private val Ink = Color(0xFF0C0D10)
private val Paper = Color(0xFFF3EFE6)
private val Accent = Color(0xFFE23B2F)

@Composable
fun SlavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            background = Ink,
            surface = Color(0xFF17191F),
            onBackground = Paper,
            onSurface = Paper,
        ),
        content = content,
    )
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: SlavApi,
    private val session: SessionStore,
) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    fun submit(login: String, password: String) {
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.login(LoginBody(login.trim(), password))
                session.save(result.accessToken, result.refreshToken, result.mustChangePassword)
            } catch (e: retrofit2.HttpException) {
                error = when (e.code()) {
                    401, 403 -> "Błędny login lub hasło"
                    else -> "Nie udało się zalogować (${e.code()})"
                }
            } catch (_: java.io.IOException) {
                error = "Brak połączenia z serwerem"
            } catch (_: Exception) {
                error = "Nie udało się zalogować"
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun LoginScreen(model: LoginViewModel = hiltViewModel()) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher),
            contentDescription = null,
            modifier = Modifier
                .size(88.dp)
                .clip(RoundedCornerShape(percent = 22)),
        )
        Text("SlavSztanga", style = MaterialTheme.typography.headlineLarge)
        Text("CKS Slavia Ruda Śląska")
        model.error?.let { Text(it, color = Accent) }
        OutlinedTextField(login, { login = it }, label = { Text("Login") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text("Hasło") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.submit(login, password) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Zaloguj się")
        }
    }
}

@HiltViewModel
class PasswordViewModel @Inject constructor(
    private val api: SlavApi,
    private val session: SessionStore,
) : ViewModel() {
    var error by mutableStateOf<String?>(null)

    fun submit(current: String, next: String) {
        viewModelScope.launch {
            try {
                val result = api.changePassword(PasswordBody(current, next))
                session.save(result.accessToken, result.refreshToken, false)
            } catch (_: Exception) {
                error = "Hasło ma mieć 10–128 znaków, literę i cyfrę"
            }
        }
    }
}

@Composable
fun PasswordScreen(model: PasswordViewModel = hiltViewModel()) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Zmień hasło", style = MaterialTheme.typography.headlineMedium)
        model.error?.let { Text(it, color = Accent) }
        OutlinedTextField(current, { current = it }, label = { Text("Obecne hasło") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(next, { next = it }, label = { Text("Nowe hasło") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.submit(current, next) }, modifier = Modifier.fillMaxWidth()) { Text("Zapisz") }
    }
}

data class SetDraft(val reps: Int, val weight: Double)
data class ItemDraft(val item: ScheduleItem, val sets: List<SetDraft>, val skipped: Boolean)

sealed interface TodayState {
    data object Loading : TodayState
    data class Ready(val session: ScheduleSession, val streak: Int) : TodayState
    data class Empty(val text: String) : TodayState
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val api: SlavApi,
    private val outbox: OutboxDao,
    private val cache: CacheDao,
    private val gson: Gson,
    private val push: PushRegistrar,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var state by mutableStateOf<TodayState>(TodayState.Loading)
    var drafts by mutableStateOf<List<ItemDraft>>(emptyList())
    var wellbeing by mutableIntStateOf(3)
    var notes by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    var candidates by mutableStateOf<List<PrCandidate>>(emptyList())

    init {
        push.start { token ->
            viewModelScope.launch { runCatching { api.device(DeviceBody(token)) }.getOrNull() }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val from = LocalDate.now().minusDays(6).toString()
            val to = LocalDate.now().plusDays(7).toString()
            try {
                val plan = api.schedule(from, to)
                cache.write(ScheduleCache(json = gson.toJson(plan)))
                val streak = runCatching { api.attendance() }.getOrDefault(AttendanceMe(0))
                show(plan, streak.streak)
            } catch (_: IOException) {
                val cached = cache.read()?.let { gson.fromJson(it.json, ScheduleOut::class.java) }
                if (cached == null) state = TodayState.Empty("Nie udało się wczytać planu.")
                else show(cached, 0)
            } catch (_: Exception) {
                state = TodayState.Empty("Nie udało się wczytać planu.")
            }
        }
    }

    private fun show(plan: ScheduleOut, streak: Int) {
        val session = plan.sessions.firstOrNull()
        if (session == null) {
            state = TodayState.Empty(plan.emptyMessage ?: "Brak zajęć")
            drafts = emptyList()
        } else {
            state = TodayState.Ready(session, streak)
            drafts = session.items.map { item ->
                val kg = item.resolvedKg ?: if (item.loadType == "kg") item.loadValue else 0.0
                ItemDraft(item, List(item.sets) { SetDraft(item.reps, kg) }, false)
            }
        }
    }

    fun step(item: Int, set: Int, steps: Int) {
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else draft.copy(sets = draft.sets.mapIndexed { inner, row ->
                if (inner == set) row.copy(weight = adjustKg(row.weight, steps)) else row
            })
        }
    }

    fun skip(item: Int) {
        drafts = drafts.mapIndexed { index, draft ->
            if (index == item) draft.copy(skipped = !draft.skipped) else draft
        }
    }

    fun save() {
        val ready = state as? TodayState.Ready ?: return
        viewModelScope.launch {
            val clientId = UUID.randomUUID().toString()
            val body = NewLog(
                clientId = clientId,
                date = ready.session.date,
                assignmentId = ready.session.assignmentId,
                wellbeing = wellbeing,
                notes = notes,
                sets = drafts.flatMapIndexed { _, draft ->
                    draft.sets.mapIndexed { index, set ->
                        NewSet(draft.item.exerciseId, index + 1, if (draft.skipped) 0 else set.reps, set.weight, null, draft.skipped)
                    }
                },
            )
            outbox.insert(OutboxEntity(clientId, gson.toJson(body)))
            try {
                val result = api.createLog(body)
                outbox.delete(clientId)
                candidates = result.prCandidates.orEmpty()
                val badge = result.achievements.orEmpty().joinToString { it.name }
                info = badge.ifBlank { "Zapisane" }
            } catch (_: IOException) {
                WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
                info = "Zapisane"
            } catch (_: Exception) {
                outbox.delete(clientId)
                info = "Nie udało się zapisać"
            }
        }
    }

    fun confirm(candidate: PrCandidate) {
        viewModelScope.launch {
            runCatching { api.confirm(ConfirmBody(candidate.logSetId)) }.getOrNull()
            candidates = candidates.filter { it.logSetId != candidate.logSetId }
        }
    }
}

@Composable
fun TodayScreen(model: TodayViewModel = hiltViewModel()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Dziś", style = MaterialTheme.typography.headlineLarge)
        model.info?.let { Text(it) }
        when (val state = model.state) {
            TodayState.Loading -> Text("Wczytywanie…")
            is TodayState.Empty -> Text(state.text, style = MaterialTheme.typography.headlineSmall)
            is TodayState.Ready -> {
                Text("Seria: ${state.streak}")
                Text(state.session.planName, style = MaterialTheme.typography.titleLarge)
                model.drafts.forEachIndexed { itemIndex, draft ->
                    Text(draft.item.exerciseName, style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { model.skip(itemIndex) }) {
                        Text(if (draft.skipped) "Przywróć" else "Pomiń ćwiczenie")
                    }
                    draft.sets.forEachIndexed { setIndex, set ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { model.step(itemIndex, setIndex, -1) }, colors = ButtonDefaults.buttonColors()) {
                                Text("−2,5")
                            }
                            Text("${set.weight}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
                            Button(onClick = { model.step(itemIndex, setIndex, 1) }) { Text("+2,5") }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..5).forEach { value ->
                        Button(onClick = { model.wellbeing = value }) { Text("$value") }
                    }
                }
                OutlinedTextField(model.notes, { model.notes = it }, label = { Text("Notatka") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { model.save() }, modifier = Modifier.fillMaxWidth()) { Text("Zapisz") }
                model.candidates.forEach { candidate ->
                    Button(onClick = { model.confirm(candidate) }) {
                        Text("To mój rekord: ${candidate.weightKg} kg")
                    }
                }
            }
        }
    }
}

@HiltViewModel
class ListViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var logs by mutableStateOf<List<WorkoutLog>>(emptyList())
    var records by mutableStateOf<RecordsView?>(null)
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var body by mutableStateOf("")
    var info by mutableStateOf<String?>(null)

    fun loadLogs() = viewModelScope.launch { runCatching { api.logs() }.onSuccess { logs = it } }
    fun loadRecords() = viewModelScope.launch { runCatching { api.records() }.onSuccess { records = it } }
    fun loadRanking() = viewModelScope.launch { runCatching { api.ranking() }.onSuccess { ranking = it.rows } }

    fun saveBody() {
        val kg = body.replace(',', '.').toDoubleOrNull() ?: return
        viewModelScope.launch {
            runCatching { api.bodyWeight(WeightBody(kg, LocalDate.now().toString())) }
                .onSuccess { info = "Zapisane"; loadRecords() }
                .onFailure { info = "Nie udało się zapisać" }
        }
    }
}

@Composable
fun HistoryScreen(model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadLogs() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Historia", style = MaterialTheme.typography.headlineLarge)
        if (model.logs.isEmpty()) Text("Brak danych")
        model.logs.forEach { Text("${it.date}  ${it.notes}") }
    }
}

@Composable
fun RecordsScreen(model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRecords() }
    val current = model.records?.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rekordy", style = MaterialTheme.typography.headlineLarge)
        Text("Rwanie ${current?.snatch ?: "—"}")
        Text("Podrzut ${current?.cleanAndJerk ?: "—"}")
        Text("Dwubój ${current?.total ?: "—"}")
        Text("Sinclair ${current?.sinclair ?: "—"}")
        Text("Masa ${current?.bodyWeightKg ?: "—"}")
        model.info?.let { Text(it) }
        OutlinedTextField(model.body, { model.body = it }, label = { Text("Masa ciała") })
        Button(onClick = { model.saveBody() }) { Text("Zapisz") }
    }
}

@Composable
fun RankingScreen(model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRanking() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ranking", style = MaterialTheme.typography.headlineLarge)
        model.ranking.forEach { Text("${it.rank}. ${it.displayName}  ${it.sinclair ?: "—"}") }
    }
}

@Composable
fun ProfileScreen(model: ProfileViewModel = hiltViewModel()) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profil", style = MaterialTheme.typography.headlineLarge)
        Text("Wersja ${BuildConfig.VERSION_NAME}")
        model.updateMessage?.let { Text(it) }
        Button(
            onClick = { model.checkAndInstall() },
            enabled = !model.updating,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację")
        }
        Button(onClick = { model.session.clear() }, modifier = Modifier.fillMaxWidth()) {
            Text("Wyloguj")
        }
    }
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    val session: SessionStore,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)

    fun checkAndInstall() {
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

@Composable
fun Home() {
    val nav = rememberNavController()
    val tabs = listOf("today" to "Dziś", "history" to "Historia", "records" to "Rekordy", "ranking" to "Ranking", "profile" to "Profil")
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar {
                val current = nav.currentBackStackEntryAsState().value?.destination?.route
                tabs.forEach { (route, label) ->
                    NavigationBarItem(
                        selected = current == route,
                        onClick = { nav.navigate(route) { launchSingleTop = true } },
                        icon = { Text(label) },
                        label = null,
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "today", modifier = Modifier.padding(padding)) {
            composable("today") { TodayScreen() }
            composable("history") { HistoryScreen() }
            composable("records") { RecordsScreen() }
            composable("ranking") { RankingScreen() }
            composable("profile") { ProfileScreen() }
        }
    }
}

