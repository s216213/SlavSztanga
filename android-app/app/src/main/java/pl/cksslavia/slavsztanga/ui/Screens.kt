package pl.cksslavia.slavsztanga.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.BuildConfig
import kotlinx.coroutines.delay
import pl.cksslavia.slavsztanga.data.AttendanceMark
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.data.ConfirmBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.LoginBody
import pl.cksslavia.slavsztanga.data.Medal
import pl.cksslavia.slavsztanga.data.ProgressSession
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

private val Pill = RoundedCornerShape(50)

private fun lightScheme() = lightColorScheme(
    background = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFECEEF2),
    onSurface = Color(0xFF101828),
    onSurfaceVariant = Color(0xFF475467),
    outline = Color(0xFFD9DEE6),
    primary = Color(0xFFD32F2F),
    onPrimary = Color(0xFFFFFFFF),
    error = Color(0xFFB3261E),
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF5F1410),
)

private fun darkScheme() = darkColorScheme(
    background = Color(0xFF101828),
    surface = Color(0xFF1D2939),
    surfaceVariant = Color(0xFF29364A),
    onSurface = Color(0xFFF2F4F7),
    onSurfaceVariant = Color(0xFFC3CAD4),
    outline = Color(0xFF344054),
    primary = Color(0xFFEF5350),
    onPrimary = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    primaryContainer = Color(0xFF7A1F1F),
    onPrimaryContainer = Color(0xFFFFD9D4),
)

@Composable
private fun successColor(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)

@Composable
fun SlavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkScheme() else lightScheme(),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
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
                    429 -> "Za dużo prób logowania z tej sieci. Odczekaj minutę."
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
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("SlavSztanga", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Aplikacja zawodnika", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("Zaloguj się kontem założonym przez trenera.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            OutlinedTextField(login, { login = it }, label = { Text("Login") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(5.dp))
            OutlinedTextField(password, { password = it }, label = { Text("Hasło") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(5.dp))
            Button(
                onClick = { model.submit(login, password) },
                enabled = !model.busy,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = Pill,
            ) {
                Text("Zaloguj się", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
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
        Text("Zmień hasło", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Ustaw nowe hasło przy pierwszym logowaniu.", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(current, { current = it }, label = { Text("Obecne hasło") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(next, { next = it }, label = { Text("Nowe hasło") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.submit(current, next) }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) {
            Text("Zapisz", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

data class SetDraft(val reps: Int, val weight: Double, val rpe: String = "", val done: Boolean = false)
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
    var pending by mutableIntStateOf(0)
    var logged by mutableStateOf<Set<String>>(emptySet())
    var tomorrow by mutableStateOf<ScheduleSession?>(null)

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
                pending = outbox.all().size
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
        val zone = ZoneId.of("Europe/Warsaw")
        val today = LocalDate.now(zone).toString()
        val next = LocalDate.now(zone).plusDays(1).toString()
        tomorrow = plan.sessions.firstOrNull { it.date == next }
        val session = plan.sessions.firstOrNull { it.date == today }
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

    fun addSet(item: Int) {
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else {
                val last = draft.sets.lastOrNull()
                draft.copy(sets = draft.sets + SetDraft(last?.reps ?: draft.item.reps, last?.weight ?: 0.0))
            }
        }
    }

    fun patchSet(item: Int, set: Int, block: (SetDraft) -> SetDraft) {
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else draft.copy(sets = draft.sets.mapIndexed { inner, row -> if (inner == set) block(row) else row })
        }
    }

    fun saveItem(item: Int) {
        val ready = state as? TodayState.Ready ?: return
        val draft = drafts.getOrNull(item) ?: return
        viewModelScope.launch {
            val clientId = UUID.randomUUID().toString()
            val body = NewLog(
                clientId = clientId,
                date = ready.session.date,
                assignmentId = ready.session.assignmentId,
                wellbeing = wellbeing,
                notes = notes,
                sets = draft.sets.mapIndexed { index, set ->
                    NewSet(
                        draft.item.exerciseId,
                        index + 1,
                        if (draft.skipped) 0 else set.reps,
                        set.weight,
                        set.rpe.replace(',', '.').toDoubleOrNull(),
                        draft.skipped,
                        set.done && !draft.skipped,
                    )
                },
            )
            outbox.insert(OutboxEntity(clientId, gson.toJson(body)))
            try {
                val result = api.createLog(body)
                outbox.delete(clientId)
                candidates = result.prCandidates.orEmpty()
                val badge = result.achievements.orEmpty().joinToString { it.name }
                info = badge.ifBlank { "Zapisano." }
                logged = logged + draft.item.exerciseId
                pending = outbox.all().size
            } catch (_: IOException) {
                WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
                pending = outbox.all().size
                logged = logged + draft.item.exerciseId
                info = "Zapisano offline."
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

private fun loadLine(item: ScheduleItem): String {
    val load = if (item.loadType == "percent") {
        val base = item.sourceName?.let { "${item.loadValue.toInt()}% $it" } ?: "${item.loadValue.toInt()}% 1RM"
        val kg = item.resolvedKg?.let { value ->
            val text = if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)
            " = $text kg"
        }.orEmpty()
        base + kg
    } else {
        "${item.loadValue} kg"
    }
    val rest = if (item.restSeconds > 0) " · przerwa ${item.restSeconds}s" else ""
    return "${item.sets} × ${item.reps} · $load$rest"
}

private fun signalRest(context: Context) {
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    if (vibrator != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(400)
        }
    }
    val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
    tone.release()
}

@Composable
private fun SkeletonBlock() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().height(88.dp),
    ) {}
}

@Composable
private fun ExerciseLog(index: Int, model: TodayViewModel, onBack: () -> Unit) {
    val draft = model.drafts.getOrNull(index) ?: return
    val item = draft.item
    val context = LocalContext.current
    var restLeft by remember { mutableIntStateOf(0) }
    LaunchedEffect(restLeft) {
        if (restLeft <= 0) return@LaunchedEffect
        delay(1000)
        val next = restLeft - 1
        restLeft = next
        if (next == 0) signalRest(context)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
            }
            Text(item.exerciseName, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Text(loadLine(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        if (item.notes.isNotBlank()) {
            Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        draft.sets.forEachIndexed { setIndex, set ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = set.done,
                            onCheckedChange = { checked -> model.patchSet(index, setIndex) { it.copy(done = checked) } },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                        )
                        Text("Seria ${setIndex + 1}", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            set.reps.toString(),
                            { raw -> raw.toIntOrNull()?.let { value -> model.patchSet(index, setIndex) { it.copy(reps = value) } } },
                            label = { Text("Powt.") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                        )
                        OutlinedTextField(
                            set.weight.toString(),
                            { raw -> raw.replace(',', '.').toDoubleOrNull()?.let { value -> model.patchSet(index, setIndex) { it.copy(weight = value) } } },
                            label = { Text("kg") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                        )
                        OutlinedTextField(
                            set.rpe,
                            { raw -> model.patchSet(index, setIndex) { it.copy(rpe = raw) } },
                            label = { Text("RPE") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = { model.addSet(index) }, modifier = Modifier.height(40.dp), shape = Pill) {
            Text("+ Dodaj serię", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        if (restLeft > 0) {
            Text("Przerwa ${restLeft}s", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        } else if (item.restSeconds > 0) {
            OutlinedButton(onClick = { restLeft = item.restSeconds }, modifier = Modifier.height(40.dp), shape = Pill) {
                Text("Przerwa ${item.restSeconds}s", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
            }
        }
        Button(onClick = { model.saveItem(index) }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) {
            Text("Zapisz wykonanie", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onRecords: () -> Unit,
    onAttendance: () -> Unit,
    onProfile: () -> Unit,
    model: TodayViewModel = hiltViewModel(),
) {
    val zone = ZoneId.of("Europe/Warsaw")
    val warsawNow = ZonedDateTime.now(zone)
    val dateLabel = remember {
        LocalDate.now(zone).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("pl")))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pl")) else it.toString() }
    }
    var openExercise by remember { mutableIntStateOf(-1) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Mój trening", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                actions = {
                    IconButton(onClick = onRecords, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = "Rekordy")
                    }
                    IconButton(onClick = onAttendance, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.EventAvailable, contentDescription = "Obecność")
                    }
                    IconButton(onClick = onProfile, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Person, contentDescription = "Profil")
                    }
                    IconButton(onClick = { model.refresh() }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Odśwież")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (openExercise >= 0 && model.state is TodayState.Ready) {
                ExerciseLog(openExercise, model, onBack = { openExercise = -1 })
            } else {
            Text(dateLabel, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            if (model.pending > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Czeka na wysłanie: ${model.pending} log", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                }
            }
            model.info?.let { message ->
                val failed = message.startsWith("Nie")
                Text(message, color = if (failed) MaterialTheme.colorScheme.error else successColor(), fontWeight = FontWeight.Medium)
            }
            Text("Dziś", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            when (val state = model.state) {
                TodayState.Loading -> {
                    SkeletonBlock()
                    SkeletonBlock()
                }
                is TodayState.Empty -> Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Brak zajęć", fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text(
                            if (state.text.isBlank() || state.text == "Brak zajęć") "Na dziś nie ma planu." else state.text,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
                is TodayState.Ready -> {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(state.session.planName, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            if (state.session.planNotes.isNotBlank()) {
                                Text(state.session.planNotes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                            model.drafts.forEachIndexed { itemIndex, draft ->
                                if (itemIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                val done = draft.item.exerciseId in model.logged
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(draft.item.exerciseName, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                        Text(loadLine(draft.item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { openExercise = itemIndex },
                                        shape = Pill,
                                        modifier = Modifier.height(40.dp),
                                        border = BorderStroke(1.dp, if (done) successColor() else MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text(
                                            if (done) "Zalogowano" else "Loguj",
                                            color = if (done) successColor() else MaterialTheme.colorScheme.primary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    model.candidates.forEach { candidate ->
                        Text("Nowy rekord życiowy!", color = successColor(), fontWeight = FontWeight.Bold)
                        Button(onClick = { model.confirm(candidate) }, shape = Pill) {
                            Text("To mój rekord: ${candidate.weightKg} kg")
                        }
                    }
                }
            }
            if (warsawNow.hour >= 18) {
                val next = model.tomorrow
                Text("Jutro", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (next == null) {
                            Text("Brak zajęć", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        } else {
                            Text(next.planName, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            next.items.forEach { item ->
                                Text(item.exerciseName, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                                Text(loadLine(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@HiltViewModel
class ListViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var logs by mutableStateOf<List<WorkoutLog>>(emptyList())
    var medals by mutableStateOf<List<Medal>>(emptyList())
    var volumes by mutableStateOf<List<ProgressSession>>(emptyList())
    var records by mutableStateOf<RecordsView?>(null)
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var body by mutableStateOf("")
    var info by mutableStateOf<String?>(null)

    fun loadLogs() = viewModelScope.launch { runCatching { api.logs() }.onSuccess { logs = it } }
    fun loadRecords() = viewModelScope.launch { runCatching { api.records() }.onSuccess { records = it } }
    fun loadRanking() = viewModelScope.launch { runCatching { api.ranking() }.onSuccess { ranking = it.rows } }
    fun loadMedals() = viewModelScope.launch { runCatching { api.achievements() }.onSuccess { medals = it.achievements } }
    fun loadProgress() = viewModelScope.launch { runCatching { api.progress() }.onSuccess { volumes = it.sessions } }

    fun saveBody() {
        val kg = body.replace(',', '.').toDoubleOrNull() ?: return
        viewModelScope.launch {
            runCatching { api.bodyWeight(WeightBody(kg, LocalDate.now().toString())) }
                .onSuccess { info = "Zapisano."; loadRecords() }
                .onFailure { info = "Nie udało się zapisać" }
        }
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadLogs() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Historia", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.logs.isEmpty()) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Brak wpisów", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("Zapisz dzisiejszy trening, a historia pojawi się tutaj.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Wróć do treningu") }
                    }
                }
            }
            model.logs.forEach { log ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(log.date, fontWeight = FontWeight.Bold)
                        if (log.notes.isNotBlank()) Text(log.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun RecordsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRecords() }
    val current = model.records?.current
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Rekordy życiowe", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dwubój", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Rwanie  ${current?.snatch ?: "—"}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Podrzut  ${current?.cleanAndJerk ?: "—"}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Suma  ${current?.total ?: "—"}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Sinclair  ${current?.sinclair ?: "—"}", color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            model.info?.let { Text(it, color = if (it.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor()) }
            model.records?.history.orEmpty().forEach { row ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${row.weightKg} kg", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("${row.lift} · ${row.achievedOn}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
            OutlinedTextField(model.body, { model.body = it }, label = { Text("Masa ciała") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(5.dp))
            Button(onClick = { model.saveBody() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Zapisz") }
        }
    }
}

@Composable
fun RankingScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRanking() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Ranking", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            model.ranking.forEach { row ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text("${row.rank}. ${row.displayName}  ${row.sinclair ?: "—"}", modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

@Composable
fun AttendanceScreen(onBack: () -> Unit, model: AttendanceViewModel = hiltViewModel()) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Moja obecność", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Seria", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("${model.streak ?: "—"}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = successColor())
                }
            }
            if (model.marks.isEmpty() && model.streak != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text("Brak wpisów", modifier = Modifier.padding(24.dp), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                }
            }
            model.marks.forEach { mark ->
                val label = when {
                    mark.present && mark.late -> "Spóźnienie"
                    mark.present -> "Obecny"
                    mark.excused -> "Usprawiedliwiony"
                    else -> "Nieobecny"
                }
                val color = when {
                    mark.present && !mark.late -> successColor()
                    mark.excused && !mark.present -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.primary
                }
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(mark.date, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(label, color = color, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@HiltViewModel
class AttendanceViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var streak by mutableStateOf<Int?>(null)
    var marks by mutableStateOf<List<AttendanceMark>>(emptyList())

    init {
        viewModelScope.launch {
            runCatching { api.attendance() }.onSuccess {
                streak = it.streak
                marks = it.marks.orEmpty()
            }
        }
    }
}

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onHistory: () -> Unit,
    onRanking: () -> Unit,
    onAchievements: () -> Unit,
    onProgress: () -> Unit,
    model: ProfileViewModel = hiltViewModel(),
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Profil", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Konto zawodnika", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "Plan na jutro pojawia się po 18:00. Wersja ${BuildConfig.VERSION_NAME}.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Historia") }
            OutlinedButton(onClick = onRanking, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Ranking") }
            OutlinedButton(onClick = onAchievements, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Osiągnięcia") }
            OutlinedButton(onClick = onProgress, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Postępy") }
            model.updateMessage?.let { Text(it, color = if (it.contains("nie powiodła")) MaterialTheme.colorScheme.error else successColor()) }
            OutlinedButton(
                onClick = { model.checkAndInstall() },
                enabled = !model.updating,
                modifier = Modifier.fillMaxWidth().height(40.dp),
                shape = Pill,
            ) {
                Text(if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację")
            }
            Button(onClick = { model.session.clear() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) {
                Text("Wyloguj się", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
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
fun AchievementsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadMedals() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Osiągnięcia", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.medals.isEmpty()) {
                Text("Brak medali", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Pojawią się, gdy zapiszesz trening albo rekord.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            model.medals.forEach { medal ->
                val target = if (medal.target <= 0.0) 1.0 else medal.target
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (medal.earned) "Medal · ${medal.name}" else medal.name, fontWeight = FontWeight.Bold)
                        Text(medal.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        LinearProgressIndicator(
                            progress = { (medal.progress / target).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProgressScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadProgress() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Postępy", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Objętość treningów", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (model.volumes.isEmpty()) {
                Text("Brak danych. Zapisz trening, żeby zobaczyć wykres.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val max = model.volumes.maxOf { it.volumeKg }.coerceAtLeast(1.0)
                Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                    val step = size.width / model.volumes.size.coerceAtLeast(1)
                    val points = model.volumes.mapIndexed { index, row ->
                        androidx.compose.ui.geometry.Offset(
                            step * index + step / 2f,
                            size.height - (row.volumeKg / max).toFloat() * (size.height - 8f),
                        )
                    }
                    for (index in 1 until points.size) {
                        drawLine(androidx.compose.ui.graphics.Color(0xFFD32F2F), points[index - 1], points[index], strokeWidth = 6f)
                    }
                }
                model.volumes.takeLast(6).forEach { row ->
                    Text("${row.date} · ${row.volumeKg.toInt()} kg", fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
fun Home() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "today", modifier = Modifier.fillMaxSize()) {
        composable("today") {
            TodayScreen(
                onRecords = { nav.navigate("records") { launchSingleTop = true } },
                onAttendance = { nav.navigate("attendance") { launchSingleTop = true } },
                onProfile = { nav.navigate("profile") { launchSingleTop = true } },
            )
        }
        composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
        composable("records") { RecordsScreen(onBack = { nav.popBackStack() }) }
        composable("ranking") { RankingScreen(onBack = { nav.popBackStack() }) }
        composable("profile") {
            ProfileScreen(
                onBack = { nav.popBackStack() },
                onHistory = { nav.navigate("history") },
                onRanking = { nav.navigate("ranking") },
                onAchievements = { nav.navigate("achievements") },
                onProgress = { nav.navigate("progress") },
            )
        }
        composable("achievements") { AchievementsScreen(onBack = { nav.popBackStack() }) }
        composable("progress") { ProgressScreen(onBack = { nav.popBackStack() }) }
        composable("attendance") { AttendanceScreen(onBack = { nav.popBackStack() }) }
    }
}

