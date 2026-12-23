package pl.cksslavia.slavsztanga.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cksslavia.slavsztanga.BuildConfig
import kotlinx.coroutines.delay
import pl.cksslavia.slavsztanga.platform.installedVersionCode
import pl.cksslavia.slavsztanga.update.readClientHealth
import pl.cksslavia.slavsztanga.data.AttendanceMark
import pl.cksslavia.slavsztanga.data.BodyWeightEntry
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.data.ConfirmBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.LoginBody
import pl.cksslavia.slavsztanga.data.Medal
import pl.cksslavia.slavsztanga.data.MeView
import pl.cksslavia.slavsztanga.data.ProgressRecord
import pl.cksslavia.slavsztanga.data.ProgressSession
import pl.cksslavia.slavsztanga.data.NewLog
import pl.cksslavia.slavsztanga.data.NewSet
import pl.cksslavia.slavsztanga.data.PasswordBody
import pl.cksslavia.slavsztanga.data.PrCandidate
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.RecordsView
import pl.cksslavia.slavsztanga.data.ScheduleItem
import pl.cksslavia.slavsztanga.data.ScheduleOut
import pl.cksslavia.slavsztanga.widget.WidgetCache
import pl.cksslavia.slavsztanga.data.ScheduleSession
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SinclairPoint
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.data.WeightBody
import pl.cksslavia.slavsztanga.data.ExerciseLite
import pl.cksslavia.slavsztanga.data.OwnSessionBody
import pl.cksslavia.slavsztanga.data.MyProgram
import pl.cksslavia.slavsztanga.data.OwnSessionItem
import pl.cksslavia.slavsztanga.data.WorkoutLog
import pl.cksslavia.slavsztanga.util.Sessions
import pl.cksslavia.slavsztanga.data.OfflineStore
import pl.cksslavia.slavsztanga.ui.OfflineBanner
import com.google.gson.reflect.TypeToken
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.util.adjustKg
import pl.cksslavia.slavsztanga.util.normalizeLoginInput
import pl.cksslavia.slavsztanga.util.normalizePasswordInput
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import pl.cksslavia.slavsztanga.util.WeekLoad
import pl.cksslavia.slavsztanga.util.totalTrend
import pl.cksslavia.slavsztanga.util.weeklyLoad
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.athleteRouteFor
import pl.cksslavia.slavsztanga.push.athleteTabFor
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import javax.inject.Inject

private fun liftLabel(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk" -> "Podrzut"
    "total" -> "Dwubój"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    else -> lift
}

private fun kgText(value: Double?): String {
    if (value == null) return "—"
    return if (value % 1.0 == 0.0) "${value.toInt()} kg"
    else String.format(Locale("pl"), "%.1f kg", value)
}

private fun decimalText(value: Double?, digits: Int = 2): String =
    value?.let { String.format(Locale("pl"), "%.${digits}f", it) } ?: "—"

private fun polishDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(raw).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("pl")))
    }.getOrDefault(raw)
}

private fun shortPolishDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(raw).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("pl")))
    }.getOrDefault(raw)
}

@Composable
private fun InfoChip(text: String, emphasized: Boolean = false) {
    Surface(
        shape = Pill,
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}


@Composable
private fun AnimatedIntText(value: Int, fontSize: TextUnit = 34.sp, color: Color = Color.Unspecified) {
    val reducedMotion = rememberReducedMotion()
    val animated = remember(value) { Animatable(0f) }
    LaunchedEffect(value, reducedMotion) {
        if (reducedMotion) animated.snapTo(value.toFloat())
        else animated.animateTo(value.toFloat(), tween(800, easing = FastOutSlowInEasing))
    }
    Text("${animated.value.toInt()}", fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = color)
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.14f), contentColor = color) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Badge miejsca/godziny sesji (Etap A) + status potwierdzenia. */
@Composable
private fun SessionBadge(session: ScheduleSession) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        InfoChip(
            Sessions.badge(session.locationType, session.locationName, session.startsAtTime),
            emphasized = true,
        )
        InfoChip(Sessions.sessionTypeLabel(session.sessionType))
        Sessions.confirmationLabel(session.confirmationStatus)?.let { label ->
            StatusBadge(label, warningColor())
        }
    }
}

private fun attendanceLabel(mark: AttendanceMark): String = when {
    mark.present && mark.late -> "Spóźnienie"
    mark.present -> "Obecny"
    mark.excused -> "Usprawiedliwiony"
    else -> "Nieobecny"
}

@Composable
private fun attendanceColor(mark: AttendanceMark): Color = when {
    mark.present && !mark.late -> successColor()
    mark.present && mark.late -> warningColor()
    mark.excused -> infoColor()
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun ShortcutCard(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp).size(22.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

/**
 * Licznik kg odliczający od 0 do wartości rekordu (raz, przy pojawieniu
 * się wartości). Przy wyłączonych animacjach systemowych pokazuje od razu
 * wartość końcową. Brak rekordu = „—" bez animacji.
 */
@Composable
private fun AnimatedKgText(
    value: Double?,
    fontSize: TextUnit = 22.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = Color.Unspecified,
) {
    if (value == null) {
        Text("—", fontSize = fontSize, fontWeight = fontWeight, color = color)
        return
    }
    val reducedMotion = rememberReducedMotion()
    val animated = remember(value) { Animatable(0f) }
    LaunchedEffect(value, reducedMotion) {
        if (reducedMotion) {
            animated.snapTo(value.toFloat())
        } else {
            animated.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing))
        }
    }
    Text(kgText(animated.value.toDouble()), fontSize = fontSize, fontWeight = fontWeight, color = color)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubBar(title: String, onBack: () -> Unit, showBack: Boolean = true) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        navigationIcon = {
            if (showBack) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}

enum class SetOutcome { SUCCESS, FAILED, SKIPPED }

// Powtórzenia i ciężar trzymamy jako tekst, żeby pole dało się wyczyścić
// i wpisać przecinek dziesiętny; parsowanie następuje dopiero przy zapisie.
data class SetDraft(
    val repsText: String,
    val weightText: String,
    val rpe: String = "",
    val outcome: SetOutcome = SetOutcome.SUCCESS,
    val note: String = "",
    /** RIR (powtórzenia w zapasie), opcjonalne, jako tekst jak RPE. */
    val rir: String = "",
)

data class ItemDraft(val item: ScheduleItem, val sets: List<SetDraft>)

enum class ItemSaveState { IDLE, SAVING, SAVED, SAVED_OFFLINE, ERROR }

sealed interface TodayState {
    data object Loading : TodayState
    data class Ready(val session: ScheduleSession, val streak: Int) : TodayState
    data class Empty(val text: String) : TodayState
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val api: SlavApi,
    private val outbox: OutboxDao,
    private val offline: OfflineStore,
    private val gson: Gson,
    private val push: PushRegistrar,
    private val session: SessionStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var state by mutableStateOf<TodayState>(TodayState.Loading)
    var drafts by mutableStateOf<List<ItemDraft>>(emptyList())
    var wellbeing by mutableIntStateOf(3)
    var notes by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    var candidates by mutableStateOf<List<PrCandidate>>(emptyList())
    var pending by mutableIntStateOf(0)
    var conflicts by mutableIntStateOf(0)
    var lastUpdatedAt by mutableStateOf<Long?>(null)
    var fromCache by mutableStateOf(false)
    var weekSessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var refreshing by mutableStateOf(false)
    var logged by mutableStateOf<Set<String>>(emptySet())
    var tomorrow by mutableStateOf<ScheduleSession?>(null)
    var todaySessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var tomorrowSessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var exercises by mutableStateOf<List<ExerciseLite>>(emptyList())
    var myProgram by mutableStateOf<MyProgram?>(null)
    var ownBusy by mutableStateOf(false)
    var streak by mutableIntStateOf(0)
    var nextEventLabel by mutableStateOf<String?>(null)
    var lastLogLabel by mutableStateOf<String?>(null)
    var saveStates by mutableStateOf<Map<String, ItemSaveState>>(emptyMap())
    var saveMessages by mutableStateOf<Map<String, String>>(emptyMap())
    // itemId -> clientId wpisu czekającego w outboxie; ponowny zapis po edycji
    // nadpisuje ten sam wpis zamiast tworzyć duplikat.
    private val outboxClientIds = mutableMapOf<String, String>()
    private var shownAssignmentId: String? = null

    init {
        // Licznik „czeka na wysłanie" żyje na Flow z Room, więc odświeża się
        // też po wysyłce przez SyncWorker w tle.
        viewModelScope.launch {
            // Cache poprzedniego konta nie zostaje na urządzeniu.
            offline.pruneOtherUsersCache()
            offline.pendingFlow().collect { count ->
                pending = count
                if (count > 0) SyncWorker.enqueue(context)
            }
        }
        viewModelScope.launch { offline.conflictFlow().collect { conflicts = it } }
        viewModelScope.launch { offline.lastUpdatedFlow().collect { lastUpdatedAt = it } }
        registerPush()
        refresh()
    }

    /** Rejestracja tokenu FCM z ponawianiem — błąd sieci/auth przy starcie
     *  nie może zostawiać telefonu niezarejestrowanego na zawsze. */
    private fun registerPush() {
        push.start { token ->
            viewModelScope.launch {
                repeat(3) { attempt ->
                    session.savePushToken(token)
                    val ok = runCatching { api.device(DeviceBody(token, app = "athlete")) }.isSuccess
                    if (ok) return@launch
                    delay(3_000L * (attempt + 1))
                }
            }
        }
    }

    fun refresh() {
        registerPush()
        viewModelScope.launch {
            refreshing = true
            val from = LocalDate.now().minusDays(6).toString()
            val to = LocalDate.now().plusDays(7).toString()
            try {
                val plan = api.schedule(from, to)
                offline.write("schedule", plan)
                fromCache = false
                val attendance = runCatching { api.attendance() }.getOrNull()
                if (attendance != null) offline.write("attendance", attendance)
                show(plan, attendance?.streak ?: streak)
                loadShortcuts()
            } catch (_: Exception) {
                // Offline: plan tygodnia i obecność z ostatniego pobrania.
                val cached = offline.read("schedule", ScheduleOut::class.java)
                if (cached == null) {
                    state = TodayState.Empty(
                        "Brak połączenia i brak zapisanych danych. " +
                            "Połącz się z internetem, żeby pobrać plan.",
                    )
                } else {
                    fromCache = true
                    val attendance = offline.read("attendance", AttendanceMe::class.java)
                    show(cached.value, attendance?.value?.streak ?: 0)
                }
            } finally {
                refreshing = false
            }
        }
    }

    /** Skróty informacyjne pod planem: zawody, seria, ostatni trening. */
    private fun loadShortcuts() {
        viewModelScope.launch {
            val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
            runCatching { api.events().events }.getOrNull()?.let { events ->
                val next = events
                    .filter { it.status == "published" && it.startsAt.take(10) >= today.toString() }
                    .minByOrNull { it.startsAt }
                nextEventLabel = next?.let { event ->
                    val days = java.time.temporal.ChronoUnit.DAYS.between(
                        today,
                        LocalDate.parse(event.startsAt.take(10)),
                    )
                    val whenLabel = when (days) {
                        0L -> "dzisiaj"
                        1L -> "jutro"
                        else -> "za $days dni"
                    }
                    "$whenLabel · ${event.name}"
                }
                WidgetCache.saveEvent(context, next?.name, next?.startsAt)
            }
            myProgram = runCatching { api.myProgram().program }.getOrNull()
            runCatching { api.logs() }.getOrNull()?.firstOrNull()?.let { log ->
                lastLogLabel = runCatching {
                    LocalDate.parse(log.date.take(10))
                        .format(DateTimeFormatter.ofPattern("d MMMM", Locale("pl")))
                }.getOrDefault(log.date)
            }
        }
    }

    private fun show(plan: ScheduleOut, streak: Int) {
        this.streak = streak
        // Plan tygodnia (cache obejmuje -6..+7 dni, działa offline).
        weekSessions = plan.sessions.sortedBy { it.date }
        val zone = ZoneId.of("Europe/Warsaw")
        val today = LocalDate.now(zone).toString()
        val next = LocalDate.now(zone).plusDays(1).toString()
        tomorrowSessions = plan.sessions.filter { it.date == next }
        tomorrow = tomorrowSessions.firstOrNull()
        todaySessions = plan.sessions.filter { it.date == today }
        val session = todaySessions.firstOrNull { it.assignmentId == shownAssignmentId }
            ?: todaySessions.firstOrNull()
        WidgetCache.savePlan(
            context,
            session?.planName,
            session?.items?.map { it.exerciseName } ?: emptyList(),
        )
        if (session == null) {
            state = TodayState.Empty(plan.emptyMessage ?: "Brak zajęć")
            drafts = emptyList()
            shownAssignmentId = null
        } else {
            state = TodayState.Ready(session, streak)
            // Odświeżenie tego samego treningu nie kasuje wpisanych serii ani stanu zapisu.
            if (drafts.isNotEmpty() && shownAssignmentId == session.assignmentId) return
            shownAssignmentId = session.assignmentId
            saveStates = emptyMap()
            saveMessages = emptyMap()
            logged = emptySet()
            drafts = session.items.map { item ->
                // Procent bez rekordu źródłowego: puste pole zamiast ciężaru 0,
                // zawodnik wpisuje ciężar ręcznie (wyjaśnienie przy ćwiczeniu).
                val weightText = when {
                    item.resolvedKg != null -> formatKgInput(item.resolvedKg ?: 0.0)
                    item.loadType == "kg" -> formatKgInput(item.loadValue)
                    else -> ""
                }
                ItemDraft(item, List(item.sets) { SetDraft(item.reps.toString(), weightText) })
            }
        }
    }

    /** Wybór sesji dnia (np. rano klub, wieczorem siłownia publiczna). */
    fun selectSession(assignmentId: String) {
        val session = todaySessions.firstOrNull { it.assignmentId == assignmentId } ?: return
        if (shownAssignmentId == assignmentId) return
        shownAssignmentId = assignmentId
        state = TodayState.Ready(session, streak)
        saveStates = emptyMap()
        saveMessages = emptyMap()
        logged = emptySet()
        drafts = session.items.map { item ->
            val weightText = when {
                item.resolvedKg != null -> formatKgInput(item.resolvedKg ?: 0.0)
                item.loadType == "kg" -> formatKgInput(item.loadValue)
                else -> ""
            }
            ItemDraft(item, List(item.sets) { SetDraft(item.reps.toString(), weightText) })
        }
    }

    fun loadExercises() {
        if (exercises.isNotEmpty()) return
        viewModelScope.launch {
            exercises = runCatching { api.exercises() }.getOrDefault(emptyList())
        }
    }

    /** Własny trening zawodnika; pozaklubowy czeka na potwierdzenie trenera. */
    fun addOwnTraining(
        date: String,
        title: String,
        locationType: String,
        locationName: String,
        sessionType: String,
        startsAtTime: String,
        items: List<OwnSessionItem>,
    ) {
        if (ownBusy) return
        if (!Sessions.validTime(startsAtTime)) {
            info = "Niepoprawna godzina sesji — wpisz w formacie HH:MM."
            return
        }
        if (locationType == "other" && locationName.isBlank()) {
            info = "Dla innego miejsca podaj jego nazwę."
            return
        }
        ownBusy = true
        viewModelScope.launch {
            try {
                val result = api.ownSession(
                    OwnSessionBody(
                        date = date,
                        title = title.ifBlank { null },
                        locationType = locationType,
                        locationName = locationName.trim(),
                        sessionType = sessionType,
                        startsAtTime = startsAtTime.ifBlank { null },
                        items = items,
                    ),
                )
                info = when {
                    result.duplicate -> "Taka sesja już istnieje — nie dodano duplikatu."
                    result.confirmationStatus == "pending" ->
                        "Dodano własny trening. Sesja pozaklubowa czeka na potwierdzenie trenera."
                    else -> "Dodano własny trening."
                }
                refresh()
            } catch (_: Exception) {
                info = "Nie udało się dodać własnego treningu."
            } finally {
                ownBusy = false
            }
        }
    }

    fun step(item: Int, set: Int, steps: Int) {
        patchSet(item, set) { row ->
            row.copy(weightText = formatKgInput(adjustKg(parseKg(row.weightText) ?: 0.0, steps)))
        }
    }

    fun addSet(item: Int) {
        drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else {
                val last = draft.sets.lastOrNull()
                draft.copy(
                    sets = draft.sets + SetDraft(
                        last?.repsText ?: draft.item.reps.toString(),
                        last?.weightText ?: "",
                    ),
                )
            }
        }
    }

    fun patchSet(item: Int, set: Int, block: (SetDraft) -> SetDraft) {
        drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else draft.copy(sets = draft.sets.mapIndexed { inner, row -> if (inner == set) block(row) else row })
        }
    }

    private fun setSaveState(itemId: String, state: ItemSaveState, message: String?) {
        saveStates = saveStates + (itemId to state)
        saveMessages = if (message == null) saveMessages - itemId else saveMessages + (itemId to message)
    }

    private fun markEdited(itemId: String) {
        val state = saveStates[itemId] ?: return
        if (state == ItemSaveState.SAVED || state == ItemSaveState.SAVED_OFFLINE || state == ItemSaveState.ERROR) {
            setSaveState(itemId, ItemSaveState.IDLE, null)
        }
    }

    fun saveItem(item: Int) {
        val ready = state as? TodayState.Ready ?: return
        val draft = drafts.getOrNull(item) ?: return
        val itemId = draft.item.itemId
        val current = saveStates[itemId]
        if (current == ItemSaveState.SAVING || current == ItemSaveState.SAVED || current == ItemSaveState.SAVED_OFFLINE) return
        val invalidSet = draft.sets.any { set ->
            if (set.outcome == SetOutcome.SKIPPED) {
                false
            } else {
                val reps = set.repsText.toIntOrNull()
                val weight = parseKg(set.weightText)
                reps == null || reps !in 1..100 || weight == null || weight !in 0.0..500.0
            }
        }
        if (invalidSet) {
            val message = "Nie zapisano: uzupełnij powtórzenia (1–100) i ciężar (0–500 kg) w seriach niepominiętych."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        val invalidRpe = draft.sets.any { set ->
            set.outcome != SetOutcome.SKIPPED && set.rpe.isNotBlank() &&
                (parseKg(set.rpe)?.let { it !in 1.0..10.0 } ?: true)
        }
        if (invalidRpe) {
            val message = "Nie zapisano: RPE ma być liczbą 1–10 (np. 7,5) albo puste."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        val invalidRir = draft.sets.any { set ->
            set.outcome != SetOutcome.SKIPPED && set.rir.isNotBlank() &&
                (parseKg(set.rir)?.let { it !in 0.0..10.0 } ?: true)
        }
        if (invalidRir) {
            val message = "Nie zapisano: RIR ma być liczbą 0–10 albo puste."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        setSaveState(itemId, ItemSaveState.SAVING, null)
        viewModelScope.launch {
            val clientId = outboxClientIds[itemId] ?: UUID.randomUUID().toString()
            val body = NewLog(
                clientId = clientId,
                date = ready.session.date,
                assignmentId = ready.session.assignmentId,
                wellbeing = wellbeing,
                notes = notes,
                sets = draft.sets.mapIndexed { index, set ->
                    val skipped = set.outcome == SetOutcome.SKIPPED
                    NewSet(
                        exerciseId = draft.item.exerciseId,
                        setIndex = index + 1,
                        reps = if (skipped) 0 else set.repsText.toIntOrNull() ?: 0,
                        weightKg = parseKg(set.weightText) ?: 0.0,
                        rpe = if (skipped || set.rpe.isBlank()) null else parseKg(set.rpe),
                        rir = if (skipped || set.rir.isBlank()) null else parseKg(set.rir),
                        skipped = skipped,
                        success = set.outcome == SetOutcome.SUCCESS,
                        notes = set.note,
                    )
                },
            )
            try {
                outbox.insert(OutboxEntity(clientId, gson.toJson(body), session.userId(), createdAt = System.currentTimeMillis()))
                val result = api.createLog(body)
                outbox.delete(clientId)
                outboxClientIds.remove(itemId)
                candidates = result.prCandidates.orEmpty().filter { it.weightKg >= 15.0 }
                val badge = result.achievements.orEmpty().joinToString { it.name }
                val message = badge.ifBlank { "Zapisano." }
                info = message
                logged = logged + itemId
                setSaveState(itemId, ItemSaveState.SAVED, message)
            } catch (_: IOException) {
                outboxClientIds[itemId] = clientId
                SyncWorker.enqueue(context)
                logged = logged + itemId
                val message = "Zapisano offline — wyśle się po odzyskaniu sieci."
                info = message
                setSaveState(itemId, ItemSaveState.SAVED_OFFLINE, message)
            } catch (e: retrofit2.HttpException) {
                // Błąd HTTP nie kasuje outboxa: wpis czeka na wysłanie,
                // a po poprawce danych ponowny zapis nadpisze ten sam clientId.
                outboxClientIds[itemId] = clientId
                SyncWorker.enqueue(context)
                val message = "Serwer odrzucił zapis (${e.code()}). Wpis czeka na wysłanie — popraw dane i zapisz ponownie."
                info = message
                setSaveState(itemId, ItemSaveState.ERROR, message)
            } catch (_: Exception) {
                outboxClientIds[itemId] = clientId
                val message = "Nie udało się zapisać. Wpis został zachowany — spróbuj ponownie."
                info = message
                setSaveState(itemId, ItemSaveState.ERROR, message)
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
        } ?: " · brak rekordu źródłowego"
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
private fun SkeletonBlock(height: Dp = 88.dp) {
    val reducedMotion = rememberReducedMotion()
    val alpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
            label = "skeletonAlpha",
        )
        pulse
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
        modifier = Modifier.fillMaxWidth().height(height),
    ) {}
}

@Composable
private fun SkeletonList() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SkeletonBlock(72.dp)
        SkeletonBlock(88.dp)
        SkeletonBlock(64.dp)
    }
}

private data class Plate(val kg: Double, val color: Color, val heightFraction: Float)

private fun platesPerSide(targetKg: Double, barKg: Double = 20.0): List<Plate> {
    var remaining = ((targetKg - barKg) / 2.0).coerceAtLeast(0.0)
    val catalog = listOf(
        Plate(25.0, Color(0xFFD32F2F), 1.0f),
        Plate(20.0, Color(0xFF1565C0), 0.95f),
        Plate(15.0, Color(0xFFF9A825), 0.88f),
        Plate(10.0, Color(0xFF2E7D32), 0.78f),
        Plate(5.0, Color(0xFFECEFF1), 0.62f),
        Plate(2.5, Color(0xFFD32F2F), 0.5f),
        Plate(1.25, Color(0xFF90A4AE), 0.42f),
        Plate(0.5, Color(0xFFB0BEC5), 0.36f),
    )
    val result = mutableListOf<Plate>()
    for (plate in catalog) {
        while (remaining + 0.001 >= plate.kg && result.size < 8) {
            result += plate
            remaining -= plate.kg
        }
    }
    return result
}

@Composable
private fun BarbellPlates(targetKg: Double?) {
    if (targetKg == null || targetKg <= 0.0) return
    val plates = remember(targetKg) { platesPerSide(targetKg) }
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {}) {
            val centerY = size.height / 2f
            val barHeight = 7f
            drawRect(barColor, topLeft = Offset(0f, centerY - barHeight / 2f), size = Size(size.width, barHeight))
            val plateWidth = 13f
            val gap = 3f
            val totalPlatesWidth = plates.size * (plateWidth + gap)
            var leftX = size.width / 2f - 34f - totalPlatesWidth
            var rightX = size.width / 2f + 34f
            plates.forEach { plate ->
                val h = size.height * plate.heightFraction
                drawRect(plate.color, topLeft = Offset(leftX, centerY - h / 2f), size = Size(plateWidth, h))
                drawRect(plate.color, topLeft = Offset(rightX, centerY - h / 2f), size = Size(plateWidth, h))
                leftX += plateWidth + gap
                rightX += plateWidth + gap
            }
            // Gryf w środku
            drawRect(barColor.copy(alpha = 0.55f), topLeft = Offset(size.width / 2f - 34f, centerY - 11f), size = Size(68f, 22f))
        }
        Text(
            if (plates.isEmpty()) {
                "Sam gryf 20 kg · cel ${kgText(targetKg)}"
            } else {
                "Gryf 20 kg + na stronę: " + plates.joinToString(" + ") {
                    if (it.kg % 1.0 == 0.0) it.kg.toInt().toString() else String.format(Locale("pl"), "%.2f", it.kg).trimEnd('0').trimEnd(',')
                } + " kg · razem ${kgText(targetKg)}"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OutcomeSelector(outcome: SetOutcome, onSelect: (SetOutcome) -> Unit) {
    val options = listOf(
        Triple(SetOutcome.SUCCESS, "Udana", successColor()),
        Triple(SetOutcome.FAILED, "Nieudana", MaterialTheme.colorScheme.primary),
        Triple(SetOutcome.SKIPPED, "Pominięta", MaterialTheme.colorScheme.onSurfaceVariant),
    )
    Surface(shape = Pill, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, label, color) ->
                val selected = outcome == value
                Surface(
                    shape = Pill,
                    color = if (selected) color else Color.Transparent,
                    contentColor = when {
                        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                        value == SetOutcome.SUCCESS -> onSuccessColor()
                        value == SetOutcome.FAILED -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.weight(1f).height(44.dp).clickable { onSelect(value) },
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) {
                            Icon(
                                when (value) {
                                    SetOutcome.SUCCESS -> Icons.Filled.Check
                                    SetOutcome.FAILED -> Icons.Filled.Close
                                    SetOutcome.SKIPPED -> Icons.Filled.Remove
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseLog(
    index: Int,
    model: TodayViewModel,
    onBack: () -> Unit,
    onOpenExercise: (Int) -> Unit = {},
) {
    val draft = model.drafts.getOrNull(index) ?: return
    val item = draft.item
    val context = LocalContext.current
    var restLeft by remember(item.itemId) { mutableIntStateOf(0) }
    var restRunning by remember(item.itemId) { mutableStateOf(false) }
    var expandedNotes by remember(item.itemId) { mutableStateOf<Set<Int>>(emptySet()) }
    // Tryb skupienia: jedna seria na ekranie, chipsy przełączają serię.
    var currentSet by remember(item.itemId) { mutableIntStateOf(0) }
    var restFinished by remember(item.itemId) { mutableStateOf(false) }
    val saveState = model.saveStates[item.itemId] ?: ItemSaveState.IDLE
    LaunchedEffect(restRunning, restLeft) {
        if (!restRunning || restLeft <= 0) return@LaunchedEffect
        delay(1000)
        val next = restLeft - 1
        restLeft = next
        if (next == 0) {
            restRunning = false
            restFinished = true
            signalRest(context)
        }
    }
    // Po zapisaniu ćwiczenia automatycznie proponujemy/startujemy przerwę.
    LaunchedEffect(saveState) {
        if ((saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE) &&
            item.restSeconds > 0 && restLeft == 0
        ) {
            restLeft = item.restSeconds
            restFinished = false
            restRunning = true
        }
    }
    val targetKg = item.resolvedKg
        ?: draft.sets.firstOrNull()?.let { parseKg(it.weightText) }
        ?: if (item.loadType == "kg") item.loadValue else null
    val completedSets = draft.sets.count { it.outcome == SetOutcome.SUCCESS }
    val tonnage = draft.sets.filter { it.outcome != SetOutcome.SKIPPED }.sumOf { set ->
        (set.repsText.toIntOrNull() ?: 0) * (parseKg(set.weightText) ?: 0.0)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Nagłówek ćwiczenia
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.exerciseName, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text(loadLine(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
            StatusBadge(
                "$completedSets/${draft.sets.size} udanych",
                if (completedSets == draft.sets.size && draft.sets.isNotEmpty()) successColor() else MaterialTheme.colorScheme.primary,
            )
        }
        // Nawigacja trybu skupienia: poprzednie / następne ćwiczenie.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { onOpenExercise(index - 1) },
                enabled = index > 0,
                shape = Pill,
                modifier = Modifier.height(44.dp),
            ) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Poprzednie", fontWeight = FontWeight.Medium)
            }
            Text(
                "${index + 1}/${model.drafts.size}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { onOpenExercise(index + 1) },
                enabled = index < model.drafts.size - 1,
                shape = Pill,
                modifier = Modifier.height(44.dp),
            ) {
                Text("Następne ćwiczenie", fontWeight = FontWeight.Medium)
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        item.previous?.let { previous ->
            Text(
                "Poprzedni wynik: ${kgText(previous.weightKg)} × ${previous.reps}" +
                    (previous.rir?.let { " @RIR ${formatKgInput(it)}" } ?: "") +
                    " · ${polishDate(previous.date)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        // Celebracja rekordu od razu po zapisie, na górze trybu skupienia.
        PrCandidates(model)
        val setsProgress by animateFloatAsState(
            targetValue = if (draft.sets.isEmpty()) 0f else completedSets.toFloat() / draft.sets.size.toFloat(),
            animationSpec = tween(500, easing = FastOutSlowInEasing),
            label = "setsProgress",
        )
        LinearProgressIndicator(
            progress = { setsProgress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
            color = successColor(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        // Cel i talerze
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoChip("${item.sets} serie × ${item.reps} powt.")
                    InfoChip(
                        when {
                            item.loadType == "percent" && item.resolvedKg != null ->
                                "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"} = ${kgText(item.resolvedKg)}"
                            item.loadType == "percent" -> "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"}"
                            else -> kgText(item.loadValue)
                        },
                        emphasized = true,
                    )
                    if (item.restSeconds > 0) InfoChip("przerwa ${item.restSeconds}s")
                }
                BarbellPlates(targetKg)
                if (item.notes.isNotBlank()) {
                    Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            }
        }
        if (item.loadType == "percent" && item.resolvedKg == null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Schedule, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Brak rekordu źródłowego", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Procentu nie da się przeliczyć na kg. Wpisz ciężar ręcznie w seriach poniżej — użyj przycisków −/+ 2,5 kg.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        // Chipsy serii: ✓ udana, numer bieżącej, reszta do zrobienia.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            draft.sets.forEachIndexed { setIndex, set ->
                val selected = setIndex == currentSet.coerceIn(0, (draft.sets.size - 1).coerceAtLeast(0))
                Surface(
                    shape = CircleShape,
                    color = when {
                        set.outcome == SetOutcome.SUCCESS && setIndex != currentSet -> successColor()
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        set.outcome == SetOutcome.SUCCESS && setIndex != currentSet -> onSuccessColor()
                        selected -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(44.dp).clickable { currentSet = setIndex },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (set.outcome == SetOutcome.SUCCESS && setIndex != currentSet) {
                            Icon(Icons.Filled.Check, contentDescription = "Seria ${setIndex + 1} udana", modifier = Modifier.size(20.dp))
                        } else {
                            Text("${setIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { model.addSet(index) }, shape = Pill, modifier = Modifier.height(44.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Seria", fontWeight = FontWeight.Medium)
            }
        }
        // Karta bieżącej serii (tryb skupienia)
        draft.sets.forEachIndexed { setIndex, set ->
            if (setIndex != currentSet.coerceIn(0, (draft.sets.size - 1).coerceAtLeast(0))) return@forEachIndexed
            val skipped = set.outcome == SetOutcome.SKIPPED
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    when (set.outcome) {
                        SetOutcome.SUCCESS -> successColor().copy(alpha = 0.55f)
                        SetOutcome.FAILED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        SetOutcome.SKIPPED -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = when (set.outcome) {
                                SetOutcome.SUCCESS -> successColor()
                                SetOutcome.FAILED -> MaterialTheme.colorScheme.primary
                                SetOutcome.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when (set.outcome) {
                                SetOutcome.SUCCESS -> onSuccessColor()
                                SetOutcome.FAILED -> MaterialTheme.colorScheme.onPrimary
                                SetOutcome.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("${setIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Seria ${setIndex + 1}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "Cel: ${item.reps} powt." + (targetKg?.let { " · ${kgText(it)}" } ?: ""),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                            )
                        }
                        StatusBadge(
                            when (set.outcome) {
                                SetOutcome.SUCCESS -> "Udana"
                                SetOutcome.FAILED -> "Nieudana"
                                SetOutcome.SKIPPED -> "Pominięta"
                            },
                            when (set.outcome) {
                                SetOutcome.SUCCESS -> successColor()
                                SetOutcome.FAILED -> MaterialTheme.colorScheme.primary
                                SetOutcome.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    OutcomeSelector(set.outcome) { outcome ->
                        model.patchSet(index, setIndex) { it.copy(outcome = outcome) }
                    }
                    if (!skipped) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                set.repsText,
                                { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(3)
                                    model.patchSet(index, setIndex) { it.copy(repsText = digits) }
                                },
                                label = { Text("Powt.") },
                                modifier = Modifier.weight(0.8f).height(60.dp),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            IconButton(
                                onClick = { model.step(index, setIndex, -1) },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Minus 2,5 kg")
                            }
                            OutlinedTextField(
                                set.weightText,
                                { raw -> model.patchSet(index, setIndex) { it.copy(weightText = sanitizeDecimalInput(raw)) } },
                                label = { Text("kg") },
                                modifier = Modifier.weight(1f).height(60.dp),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            IconButton(
                                onClick = { model.step(index, setIndex, 1) },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Plus 2,5 kg")
                            }
                            OutlinedTextField(
                                set.rir,
                                { raw -> model.patchSet(index, setIndex) { it.copy(rir = sanitizeDecimalInput(raw)) } },
                                label = { Text("RIR") },
                                modifier = Modifier.weight(0.8f).height(60.dp),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Przyciski −/+ zmieniają ciężar o 2,5 kg. RIR = powtórzenia w zapasie.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                set.rpe,
                                { raw -> model.patchSet(index, setIndex) { it.copy(rpe = sanitizeDecimalInput(raw)) } },
                                label = { Text("RPE") },
                                modifier = Modifier.width(96.dp).height(56.dp),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                        }
                    }
                    val noteExpanded = setIndex in expandedNotes || set.note.isNotBlank()
                    if (noteExpanded) {
                        OutlinedTextField(
                            set.note,
                            { raw -> model.patchSet(index, setIndex) { it.copy(note = raw) } },
                            label = { Text("Notatka do serii (opcjonalna)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                        )
                    } else {
                        Text(
                            "+ Dodaj notatkę",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            modifier = Modifier.clickable { expandedNotes = expandedNotes + setIndex }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
        // Timer przerwy: duży okrąg odliczania, zielony stan końca
        // i przejście do następnej serii / ćwiczenia.
        if (item.restSeconds > 0) {
            val nextExerciseName = model.drafts.getOrNull(index + 1)?.item?.exerciseName
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (restFinished) successColor() else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val restProgress by animateFloatAsState(
                            targetValue = when {
                                restFinished -> 1f
                                item.restSeconds == 0 -> 0f
                                restLeft == 0 -> 0f
                                else -> 1f - restLeft.toFloat() / item.restSeconds.toFloat()
                            },
                            animationSpec = tween(950, easing = LinearEasing),
                            label = "restCircle",
                        )
                        CircularProgressIndicator(
                            progress = { restProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(190.dp),
                            color = if (restFinished) successColor() else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeWidth = 12.dp,
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (restFinished) "KONIEC PRZERWY" else "PRZERWA",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (restFinished) successColor()
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val shown = if (restFinished) 0 else if (restLeft > 0) restLeft else item.restSeconds
                            Text(
                                "%02d:%02d".format(shown / 60, shown % 60),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 44.sp,
                                color = if (restFinished) successColor()
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "planowana ${item.restSeconds}s · wibracja i dźwięk na końcu",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    if (restFinished) {
                        Button(
                            onClick = {
                                restFinished = false
                                restLeft = 0
                                if (currentSet < draft.sets.size - 1) {
                                    currentSet += 1
                                } else if (index < model.drafts.size - 1) {
                                    onOpenExercise(index + 1)
                                }
                            },
                            shape = Pill,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = successColor(),
                                contentColor = onSuccessColor(),
                            ),
                        ) {
                            Text(
                                if (currentSet < draft.sets.size - 1) {
                                    "Rozpocznij następną serię"
                                } else {
                                    "Rozpocznij następne ćwiczenie"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (restLeft == 0) restLeft = item.restSeconds
                                    restRunning = !restRunning
                                },
                                shape = Pill,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(
                                    if (restRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null, modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    when {
                                        restRunning -> " Pauza"
                                        restLeft > 0 && restLeft < item.restSeconds -> " Wznów"
                                        else -> " Start przerwy"
                                    },
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    restRunning = false
                                    restLeft = 0
                                    restFinished = false
                                },
                                shape = Pill,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                                Text(" Reset", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    if (nextExerciseName != null) {
                        Text(
                            "Następne: $nextExerciseName",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        // Podsumowanie + zapis
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("$completedSets/${draft.sets.size}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("zaliczone serie", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(kgText(tonnage), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("tonaż ćwiczenia", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when (saveState) {
                            ItemSaveState.SAVED -> "Zapisano"
                            ItemSaveState.SAVED_OFFLINE -> "Offline"
                            ItemSaveState.SAVING -> "Zapisuję…"
                            ItemSaveState.ERROR -> "Błąd"
                            ItemSaveState.IDLE -> "Niezapisane"
                        },
                        fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                        color = when (saveState) {
                            ItemSaveState.SAVED -> successColor()
                            ItemSaveState.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    Text("stan zapisu", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
        val saving = saveState == ItemSaveState.SAVING
        val saved = saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE
        Button(
            onClick = { model.saveItem(index) },
            enabled = !saving && !saved,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = Pill,
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Text(" Zapisywanie…", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            } else {
                Text(
                    when (saveState) {
                        ItemSaveState.SAVED -> "Zapisano"
                        ItemSaveState.SAVED_OFFLINE -> "Zapisano offline"
                        ItemSaveState.ERROR -> "Zapisz ponownie"
                        else -> "Zapisz wykonanie"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        val saveMessage = model.saveMessages[item.itemId]
        AnimatedVisibility(
            visible = saveMessage != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(150)),
        ) {
            Text(
                saveMessage.orEmpty(),
                color = when (saveState) {
                    ItemSaveState.ERROR -> MaterialTheme.colorScheme.error
                    ItemSaveState.SAVED -> successColor()
                    else -> MaterialTheme.colorScheme.primary
                },
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            )
        }
        if (saved) {
            Text(
                "Żeby zmienić dane, edytuj serie powyżej — przycisk zapisu znów się włączy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(" Zakończ ćwiczenie", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            OutlinedButton(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                Text("Wróć do planu", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private data class ConfettiParticle(
    val xFraction: Float,
    val delay: Float,
    val speed: Float,
    val sizePx: Float,
    val colorIndex: Int,
    val swayPhase: Float,
    val circle: Boolean,
)

/**
 * Celebracja nowego PR: medal wyskakujący na sprężynie, lekka konfetti
 * rysowana na Canvas (bez zależności) i licznik kg. Przy reduced-motion
 * tylko statyczna karta z medalem i wartością końcową.
 */
@Composable
private fun PrCelebration(candidate: PrCandidate, onConfirm: () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    val medalScale = remember(candidate.logSetId) { Animatable(if (reducedMotion) 1f else 0.5f) }
    val confetti = remember(candidate.logSetId) { Animatable(0f) }
    LaunchedEffect(candidate.logSetId, reducedMotion) {
        if (reducedMotion) {
            medalScale.snapTo(1f)
        } else {
            medalScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 220f))
        }
    }
    LaunchedEffect(candidate.logSetId, reducedMotion) {
        if (!reducedMotion) {
            confetti.animateTo(1f, tween(1700, easing = LinearEasing))
        }
    }
    val particles = remember(candidate.logSetId) {
        List(42) { index ->
            val random = Random(candidate.logSetId.hashCode() + index * 31)
            ConfettiParticle(
                xFraction = random.nextFloat(),
                delay = random.nextFloat() * 0.25f,
                speed = 0.85f + random.nextFloat() * 0.4f,
                sizePx = 7f + random.nextFloat() * 8f,
                colorIndex = random.nextInt(5),
                swayPhase = random.nextFloat() * 2f,
                circle = random.nextBoolean(),
            )
        }
    }
    val confettiColors = listOf(
        Color(0xFFD32F2F),
        Color(0xFFF9A825),
        Color(0xFF2E7D32),
        Color(0xFF1565C0),
        Color(0xFF6A1B9A),
    )
    Box(Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp).scale(medalScale.value),
                )
                Text(
                    "Nowy rekord życiowy!",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                )
                Text(
                    liftLabel(candidate.lift),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 15.sp,
                )
                AnimatedKgText(
                    candidate.weightKg,
                    fontSize = 34.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                candidate.previousKg?.takeIf { it > 0.0 && candidate.weightKg > it }?.let { previous ->
                    Text(
                        "Poprzednio ${kgText(previous)} · +${kgText(candidate.weightKg - previous).removeSuffix(" kg")} kg",
                        color = successColor(),
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                }
                Button(
                    onClick = onConfirm,
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Text("Potwierdź rekord", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (!reducedMotion && confetti.value < 1f) {
            Canvas(
                Modifier.matchParentSize().clearAndSetSemantics {},
            ) {
                val progress = confetti.value
                particles.forEach { particle ->
                    val local = ((progress - particle.delay) / (1f - particle.delay)).coerceIn(0f, 1f)
                    if (local <= 0f) return@forEach
                    val x = particle.xFraction * size.width +
                        (sin((local * 4f + particle.swayPhase) * PI) * 14.0).toFloat()
                    val y = -24f + local * (size.height + 48f) * particle.speed
                    val color = confettiColors[particle.colorIndex]
                        .copy(alpha = (1f - local * local).coerceIn(0f, 1f))
                    if (particle.circle) {
                        drawCircle(color, radius = particle.sizePx / 2f, center = Offset(x, y))
                    } else {
                        drawRect(
                            color,
                            topLeft = Offset(x - particle.sizePx / 2f, y - particle.sizePx / 4f),
                            size = Size(particle.sizePx, particle.sizePx / 2f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrCandidates(model: TodayViewModel) {
    model.candidates.forEach { candidate ->
        PrCelebration(candidate) { model.confirm(candidate) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onRecords: () -> Unit,
    onAttendance: () -> Unit,
    onProfile: () -> Unit,
    onProgress: () -> Unit = onProfile,
    onAchievements: () -> Unit = onProfile,
    onInbox: () -> Unit = onProfile,
    onEvents: () -> Unit = onProfile,
    onReadiness: () -> Unit = onProfile,
    onHistory: () -> Unit = onProfile,
    model: TodayViewModel = hiltViewModel(),
    inboxModel: InboxViewModel = hiltViewModel(),
) {
    val zone = ZoneId.of("Europe/Warsaw")
    val warsawNow = ZonedDateTime.now(zone)
    val dateLabel = remember {
        LocalDate.now(zone).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("pl")))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pl")) else it.toString() }
    }
    var openExercise by remember { mutableIntStateOf(-1) }
    val reducedMotion = rememberReducedMotion()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("SlavSztanga", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp) },
                actions = {
                    NotificationBell(onClick = onInbox, audience = "athlete")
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
        PullToRefreshBox(
            isRefreshing = model.refreshing,
            onRefresh = { model.refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedContent(
                targetState = openExercise,
                transitionSpec = {
                    when {
                        reducedMotion -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        targetState >= 0 ->
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 5 }) togetherWith
                                (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 8 })
                        else ->
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { -it / 5 }) togetherWith
                                (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 8 })
                    }
                },
                label = "exerciseDetail",
            ) { target ->
            if (target >= 0 && model.state is TodayState.Ready) {
                ExerciseLog(
                    target,
                    model,
                    onBack = { openExercise = -1 },
                    onOpenExercise = { openExercise = it },
                )
            } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt)
            // Nagłówek dnia + status synchronizacji
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dateLabel, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (model.pending > 0) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            "Czeka na wysłanie: ${model.pending} — wyśle się po odzyskaniu sieci",
                            color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        )
                    } else {
                        Icon(Icons.Filled.CloudDone, contentDescription = null, tint = successColor(), modifier = Modifier.size(18.dp))
                        Text("Zsynchronizowano", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    val streak = (model.state as? TodayState.Ready)?.streak ?: 0
                    if (streak > 0) {
                        InfoChip("Seria: $streak", emphasized = true)
                    }
                }
            }
            model.info?.let { message ->
                val failed = message.startsWith("Nie")
                Text(message, color = if (failed) MaterialTheme.colorScheme.error else successColor(), fontWeight = FontWeight.Medium)
            }
            // Plan zawsze pierwszy — gotowość i program dopiero po planie.
            SectionTitle("Dziś")
            when (val state = model.state) {
                TodayState.Loading -> {
                    SkeletonBlock(140.dp)
                    SkeletonBlock(88.dp)
                    SkeletonBlock(64.dp)
                }
                is TodayState.Empty -> Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Jedna karta stanu dnia: brak planu dziś + co z jutrem,
                    // bez powtarzania tego samego w osobnej sekcji „Jutro".
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                Icon(
                                    Icons.Filled.FitnessCenter, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(14.dp).size(30.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Brak zajęć dziś", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                                Text(
                                    when {
                                        state.text.isNotBlank() && state.text != "Brak zajęć" -> state.text
                                        warsawNow.hour < 18 ->
                                            "Dzień regeneracji. Plan na jutro zobaczysz dziś o 18:00."
                                        model.tomorrow != null ->
                                            "Dzień regeneracji. Jutro czeka: ${model.tomorrow?.planName}."
                                        else -> "Dzień regeneracji. Jutro też nie ma zaplanowanego treningu."
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                        if (warsawNow.hour >= 18 && model.tomorrow != null) {
                            val next = model.tomorrow!!
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("JUTRO", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                    Text(next.planName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    SessionBadge(next)
                                    Text(
                                        next.items.take(4).joinToString(" · ") { it.exerciseName } +
                                            if (next.items.size > 4) " +${next.items.size - 4}" else "",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                        inboxModel.info?.let {
                            Text(it, color = successColor(), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { model.refresh() },
                                shape = Pill,
                                modifier = Modifier.weight(1f).height(46.dp),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(" Odśwież", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { inboxModel.requestPlan() },
                                enabled = !inboxModel.busy,
                                shape = Pill,
                                modifier = Modifier.weight(1f).height(46.dp),
                            ) { Text("Poproś o plan", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                is TodayState.Ready -> {
                    val total = model.drafts.size
                    val doneCount = model.drafts.count { it.item.itemId in model.logged }
                    // Karta aktywnego planu/programu: postęp i szybki start
                    // pierwszego niezrobionego ćwiczenia (plan nadal pierwszy).
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (model.myProgram != null) "AKTYWNY PROGRAM" else "AKTYWNY PLAN",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                model.myProgram?.name ?: state.session.planName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                buildString {
                                    model.myProgram?.let { program ->
                                        append("Tydzień ${program.currentWeek} z ${program.weeks} · ")
                                    }
                                    append(state.session.planName)
                                },
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                fontSize = 14.sp,
                            )
                            val activeProgress by animateFloatAsState(
                                targetValue = if (total == 0) 0f else doneCount.toFloat() / total.toFloat(),
                                animationSpec = tween(600, easing = FastOutSlowInEasing),
                                label = "activePlanProgress",
                            )
                            LinearProgressIndicator(
                                progress = { activeProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$doneCount/$total",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "ukończone ćwiczenia",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${(total - doneCount).coerceAtLeast(0)}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        "pozostało",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                                model.myProgram?.let { program ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "${program.currentWeek}/${program.weeks}",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 18.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            "tydzień programu",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val firstOpen = model.drafts.indexOfFirst {
                                        it.item.itemId !in model.logged
                                    }
                                    openExercise = if (firstOpen >= 0) firstOpen else 0
                                },
                                enabled = total > 0,
                                shape = Pill,
                                modifier = Modifier.fillMaxWidth().height(54.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                                Text(
                                    if (doneCount == 0) " Trenuj" else " Kontynuuj trening",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (model.todaySessions.size > 1) {
                                Text(
                                    "Sesje na dziś (${model.todaySessions.size}) — wybierz wykonywaną",
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                model.todaySessions.forEach { row ->
                                    val active = row.assignmentId == state.session.assignmentId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                            .clickable { model.selectSession(row.assignmentId) },
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(row.planName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            SessionBadge(row)
                                        }
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(state.session.planName, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    if (total > 0 && doneCount == total) "Ukończony" else "$doneCount/$total zalogowane",
                                    if (total > 0 && doneCount == total) successColor() else MaterialTheme.colorScheme.primary,
                                )
                            }
                            SessionBadge(state.session)
                            val progress by animateFloatAsState(
                                targetValue = if (total == 0) 0f else doneCount.toFloat() / total.toFloat(),
                                animationSpec = tween(600, easing = FastOutSlowInEasing),
                                label = "planProgress",
                            )
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                                color = if (total > 0 && doneCount == total) successColor() else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                            if (state.session.planNotes.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Notatka do planu", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                        Text(state.session.planNotes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                    }
                                }
                            }
                            val hasWarmup = model.drafts.any { it.item.section == "warmup" }
                            model.drafts.forEachIndexed { itemIndex, draft ->
                                if (hasWarmup) {
                                    val section = draft.item.section
                                    val previousSection = model.drafts.getOrNull(itemIndex - 1)?.item?.section
                                    if (itemIndex == 0 || section != previousSection) {
                                        Text(
                                            if (section == "warmup") "ROZGRZEWKA" else "TRENING GŁÓWNY",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                if (itemIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                val item = draft.item
                                val done = item.itemId in model.logged
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (done) successColor() else MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = if (done) onSuccessColor() else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (done) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = "Zalogowano", modifier = Modifier.size(20.dp))
                                            } else {
                                                Text("${itemIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                            }
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(item.exerciseName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            InfoChip("${item.sets} × ${item.reps}")
                                            InfoChip(
                                                when {
                                                    item.loadType == "percent" && item.resolvedKg != null ->
                                                        "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"} = ${kgText(item.resolvedKg)}"
                                                    item.loadType == "percent" ->
                                                        "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"}"
                                                    else -> kgText(item.loadValue)
                                                },
                                                emphasized = true,
                                            )
                                            if (item.restSeconds > 0) InfoChip("przerwa ${item.restSeconds}s")
                                        }
                                        if (item.loadType == "percent" && item.resolvedKg == null) {
                                            Text(
                                                "Brak rekordu źródłowego — wpisz ciężar ręcznie przy logowaniu.",
                                                color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                            )
                                        }
                                        if (item.notes.isNotBlank()) {
                                            Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                        }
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
                    PrCandidates(model)
                }
            }
            ReadinessCard(compact = true)
            model.myProgram?.let { program -> MyProgramCard(program) }
            // Jutro tylko przy planie na dziś — przy braku zajęć jutro jest
            // częścią karty stanu dnia powyżej (bez duplikatu komunikatu).
            if (model.state is TodayState.Ready) {
            SectionTitle("Jutro")
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val next = model.tomorrow
                    when {
                        warsawNow.hour < 18 -> Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.Schedule, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp).size(24.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Plan na jutro pojawi się dziś o 18:00", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    "Wróć wieczorem, żeby zobaczyć jutrzejszy trening.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                )
                            }
                        }
                        next == null -> Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.EventAvailable, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp).size(24.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Brak zajęć", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text(
                                    "Jutro nie ma zaplanowanego treningu.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                )
                            }
                        }
                        else -> {
                            Text(next.planName, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            SessionBadge(next)
                            if (next.planNotes.isNotBlank()) {
                                Text(next.planNotes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                            next.items.forEachIndexed { index, item ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${index + 1}",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(20.dp),
                                        textAlign = TextAlign.Center,
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            WeekPlanCard(model.weekSessions)
            OwnTrainingCard(model)
            // Skróty informacyjne (nie duplikują dolnej nawigacji)
            SectionTitle("Na skróty")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    Icons.Filled.EmojiEvents, "Najbliższe zawody",
                    model.nextEventLabel ?: "Brak zaplanowanych",
                    Modifier.weight(1f), onEvents,
                )
                ShortcutCard(
                    Icons.Filled.EventAvailable, "Seria obecności",
                    if (model.streak > 0) "${model.streak} treningów z rzędu" else "Zacznij serię na treningu",
                    Modifier.weight(1f), onAttendance,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    Icons.Filled.History, "Ostatni trening",
                    model.lastLogLabel ?: "Brak wpisów w dzienniku",
                    Modifier.weight(1f), onHistory,
                )
                ShortcutCard(
                    Icons.Filled.HealthAndSafety, "Gotowość",
                    "Check-in, wykres formy i talerze",
                    Modifier.weight(1f), onReadiness,
                )
            }
            CoachContactCard()
            Spacer(Modifier.height(8.dp))
            }
            }
            }
        }
        }
    }
}

/** Plan tygodnia z cache: najbliższe sesje, czytelne także offline. */
@Composable
private fun WeekPlanCard(sessions: List<ScheduleSession>) {
    val zone = ZoneId.of("Europe/Warsaw")
    val today = LocalDate.now(zone)
    val upcoming = sessions.filter {
        runCatching { LocalDate.parse(it.date) }.getOrNull()
            ?.let { date -> !date.isBefore(today) && date.isBefore(today.plusDays(7)) } == true
    }
    if (upcoming.isEmpty()) return
    SectionTitle("Plan tygodnia")
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            upcoming.forEachIndexed { index, session ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            polishDate(session.date),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(session.planName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            session.items.take(3).joinToString(" · ") { it.exerciseName } +
                                if (session.items.size > 3) " +${session.items.size - 3}" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    SessionBadge(session)
                }
            }
        }
    }
}

/** Karta bieżącego programu: blok, tydzień, cel, odliczanie do sprawdzianu. */
@Composable
private fun MyProgramCard(program: MyProgram) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "PROGRAM TRENINGOWY",
                        fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(program.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        "Tydzień ${program.currentWeek} z ${program.weeks}" +
                            (program.block?.let {
                                " · blok: ${it.name} (tyg. ${it.startWeek}–${it.endWeek})"
                            } ?: "") +
                            if (program.weekGoal.isNotBlank()) " · cel: ${program.weekGoal}" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    program.block?.goal?.takeIf { it.isNotBlank() }?.let { goal ->
                        Text(
                            "Cel bloku: $goal",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                    }
                }
                program.daysToTest?.let { days ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "$days",
                                fontWeight = FontWeight.ExtraBold, fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "dni do sprawdzianu",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = {
                    (program.currentWeek.toFloat() / program.weeks.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}

/** Zawodnik: „Dodaj własny trening" — miejsce, godzina i ćwiczenia ze słownika. */
@Composable
private fun OwnTrainingCard(model: TodayViewModel) {
    var open by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()) }
    var title by remember { mutableStateOf("") }
    var locationType by remember { mutableStateOf("public_gym") }
    var locationName by remember { mutableStateOf("") }
    var sessionType by remember { mutableStateOf("own") }
    var startsAtTime by remember { mutableStateOf("") }
    var pickedExercise by remember { mutableStateOf<ExerciseLite?>(null) }
    var setsText by remember { mutableStateOf("3") }
    var repsText by remember { mutableStateOf("5") }
    var loadText by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Pair<String, OwnSessionItem>>>(emptyList()) }
    var locationMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var exerciseMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Własny trening", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "Siłownia publiczna, dom albo inne miejsce. Sesję pozaklubową potwierdza trener.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
                OutlinedButton(
                    onClick = {
                        open = !open
                        if (open) model.loadExercises()
                    },
                    shape = Pill,
                ) { Text(if (open) "Ukryj" else "Dodaj własny trening", fontWeight = FontWeight.Bold) }
            }
            if (open) {
                OutlinedTextField(
                    value = date, onValueChange = { date = it },
                    label = { Text("Data (RRRR-MM-DD)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Tytuł (opcjonalnie)") },
                    placeholder = { Text("np. Dodatkowa siłownia — przysiady") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { locationMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                            Text(Sessions.locationLabel(locationType), fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = locationMenu, onDismissRequest = { locationMenu = false }) {
                            Sessions.locationTypes.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(Sessions.locationLabel(type)) },
                                    onClick = {
                                        locationType = type
                                        if (sessionType == "club" && type != "club") sessionType = "own"
                                        locationMenu = false
                                    },
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { typeMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                            Text(Sessions.sessionTypeLabel(sessionType), fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                            Sessions.sessionTypes.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(Sessions.sessionTypeLabel(type)) },
                                    onClick = { sessionType = type; typeMenu = false },
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = locationName, onValueChange = { locationName = it },
                        label = { Text(if (locationType == "other") "Nazwa miejsca (wymagana)" else "Nazwa miejsca") },
                        placeholder = { Text("np. FitPark") },
                        singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = startsAtTime, onValueChange = { startsAtTime = it },
                        label = { Text("Godzina") },
                        placeholder = { Text("19:30") },
                        singleLine = true, modifier = Modifier.width(120.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                items.forEachIndexed { index, (name, item) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "$name · ${item.sets} × ${item.reps}" +
                                if (item.loadValue > 0) " · ${kgText(item.loadValue)}" else "",
                            fontSize = 14.sp, modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { items = items.filterIndexed { i, _ -> i != index } },
                            shape = Pill,
                        ) { Text("Usuń") }
                    }
                }
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { exerciseMenu = true }, shape = Pill, modifier = Modifier.fillMaxWidth()) {
                        Text(pickedExercise?.name ?: "Wybierz ćwiczenie ze słownika", fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = exerciseMenu, onDismissRequest = { exerciseMenu = false }) {
                        model.exercises.forEach { exercise ->
                            DropdownMenuItem(
                                text = { Text(exercise.name) },
                                onClick = { pickedExercise = exercise; exerciseMenu = false },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = setsText, onValueChange = { setsText = it },
                        label = { Text("Serie") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = repsText, onValueChange = { repsText = it },
                        label = { Text("Powt.") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = loadText, onValueChange = { loadText = it },
                        label = { Text("kg") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val exercise = pickedExercise ?: return@OutlinedButton
                            items = items + (exercise.name to OwnSessionItem(
                                exerciseId = exercise.id,
                                sets = setsText.toIntOrNull()?.coerceIn(1, 50) ?: 1,
                                reps = repsText.toIntOrNull()?.coerceIn(1, 100) ?: 1,
                                loadValue = parseKg(loadText) ?: 0.0,
                            ))
                        },
                        enabled = pickedExercise != null,
                        shape = Pill, modifier = Modifier.weight(1f).height(46.dp),
                    ) { Text("Dodaj ćwiczenie", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            model.addOwnTraining(
                                date, title, locationType, locationName,
                                sessionType, startsAtTime, items.map { it.second },
                            )
                        },
                        enabled = !model.ownBusy,
                        shape = Pill, modifier = Modifier.weight(1f).height(46.dp),
                    ) { Text(if (model.ownBusy) "Dodawanie…" else "Zapisz trening", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@HiltViewModel
class ListViewModel @Inject constructor(
    private val api: SlavApi,
    private val offline: OfflineStore,
) : ViewModel() {
    var fromCache by mutableStateOf(false)

    /** Pobranie z cache offline: sieć wygrywa, brak sieci = ostatnie dane. */
    private suspend fun <T : Any> cached(
        key: String,
        type: java.lang.reflect.Type,
        fetch: suspend () -> T,
        apply: (T) -> Unit,
    ): Boolean {
        return try {
            val fresh = fetch()
            offline.write(key, fresh)
            fromCache = false
            apply(fresh)
            true
        } catch (_: Exception) {
            val hit = offline.read<T>(key, type)
            if (hit != null) {
                fromCache = true
                apply(hit.value)
                true
            } else {
                false
            }
        }
    }
    var logs by mutableStateOf<List<WorkoutLog>>(emptyList())
    var medals by mutableStateOf<List<Medal>>(emptyList())
    var volumes by mutableStateOf<List<ProgressSession>>(emptyList())
    var progressRecords by mutableStateOf<List<ProgressRecord>>(emptyList())
    var sinclairHistory by mutableStateOf<List<SinclairPoint>>(emptyList())
    var progressAttendance by mutableStateOf<List<AttendanceMark>>(emptyList())
    var records by mutableStateOf<RecordsView?>(null)
    var bodyEntries by mutableStateOf<List<BodyWeightEntry>>(emptyList())
    var bodyTargetKg by mutableStateOf<Double?>(null)
    var bodyTargetInput by mutableStateOf("")
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var body by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    var recordsError by mutableStateOf<String?>(null)
    var savingBody by mutableStateOf(false)
    var deletingBodyDate by mutableStateOf<String?>(null)
    // true tylko do pierwszego wyniku; ekrany pokazują wtedy skeleton
    // zamiast mylącego stanu pustego („Brak wpisów" przed wczytaniem).
    var loading by mutableStateOf(true)

    fun loadLogs() = viewModelScope.launch {
        loading = true
        cached(
            "logs",
            object : TypeToken<List<WorkoutLog>>() {}.type,
            { api.logs() },
        ) { logs = it }
        loading = false
    }

    fun loadRecords() = viewModelScope.launch {
        loading = true
        recordsError = null
        val ok = cached("records", RecordsView::class.java, { api.records() }) { records = it }
        if (!ok) {
            recordsError =
                "Nie udało się wczytać rekordów i brak zapisanych danych offline."
        }
        cached(
            "body_weights",
            pl.cksslavia.slavsztanga.data.BodyWeightList::class.java,
            { api.bodyWeights() },
        ) {
            bodyEntries = it.entries.sortedBy { entry -> entry.recordedOn }
            bodyTargetKg = it.targetWeightKg
            if (bodyTargetInput.isBlank()) {
                bodyTargetInput = it.targetWeightKg?.let { kg -> formatKgInput(kg) } ?: ""
            }
        }
        loading = false
    }

    fun loadRanking() = viewModelScope.launch {
        loading = true
        cached(
            "ranking",
            pl.cksslavia.slavsztanga.data.RankResponse::class.java,
            { api.ranking() },
        ) { ranking = it.rows }
        loading = false
    }

    fun loadMedals() = viewModelScope.launch {
        loading = true
        cached(
            "medals",
            pl.cksslavia.slavsztanga.data.MedalList::class.java,
            { api.achievements() },
        ) { medals = it.achievements }
        loading = false
    }

    fun loadProgress() = viewModelScope.launch {
        loading = true
        cached(
            "progress",
            pl.cksslavia.slavsztanga.data.ProgressView::class.java,
            { api.progress() },
        ) {
            volumes = it.sessions
            progressRecords = it.records.orEmpty()
            sinclairHistory = it.sinclairHistory.orEmpty()
            progressAttendance = it.attendance.orEmpty()
        }
        loading = false
    }

    fun saveBody() {
        if (savingBody) return
        val kg = parseKg(body)
        if (kg == null || kg !in 20.0..300.0) {
            info = "Nie zapisano: wpisz masę ciała w kg (np. 64,5)."
            return
        }
        viewModelScope.launch {
            savingBody = true
            info = null
            runCatching { api.bodyWeight(WeightBody(kg, LocalDate.now().toString())) }
                .onSuccess {
                    info = "Zapisano masę ciała."
                    body = ""
                    loadRecords()
                }
                .onFailure { info = "Nie udało się zapisać masy ciała. Spróbuj ponownie." }
            savingBody = false
        }
    }

    fun saveBodyTarget() {
        val raw = bodyTargetInput.trim()
        val kg = if (raw.isBlank()) null else parseKg(raw)
        if (raw.isNotBlank() && (kg == null || kg !in 20.0..300.0)) {
            info = "Nie zapisano celu: wpisz masę docelową w kg (np. 65) albo wyczyść pole."
            return
        }
        viewModelScope.launch {
            runCatching {
                api.bodyWeightTarget(
                    pl.cksslavia.slavsztanga.data.WeightTargetBody(kg),
                )
            }.onSuccess {
                bodyTargetKg = kg
                info = if (kg == null) "Usunięto cel masy ciała." else "Zapisano cel masy ciała."
            }.onFailure { info = "Nie udało się zapisać celu masy ciała." }
        }
    }

    fun deleteBody(entry: BodyWeightEntry) {
        if (deletingBodyDate != null) return
        viewModelScope.launch {
            deletingBodyDate = entry.recordedOn
            info = null
            runCatching { api.deleteBodyWeight(entry.recordedOn) }
                .onSuccess {
                    info = "Usunięto wpis masy ciała."
                    loadRecords()
                }
                .onFailure { info = "Nie udało się usunąć wpisu masy ciała." }
            deletingBodyDate = null
        }
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadLogs() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Historia", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.loading && model.logs.isEmpty()) {
                SkeletonList()
            } else if (model.logs.isEmpty()) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Brak wpisów", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("Zapisz dzisiejszy trening, a historia pojawi się tutaj.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Wróć do treningu") }
                    }
                }
            }
            model.logs.forEachIndexed { index, log ->
                StaggeredItem(index) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(log.date, fontWeight = FontWeight.Bold)
                        if (log.notes.isNotBlank()) Text(log.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        log.comments.orEmpty().forEach { comment ->
                            Text(
                                "Komentarz trenera (${comment.authorName}): ${comment.body}",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun LiftRecordCard(
    title: String,
    value: Double?,
    achievedOn: String?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = if (value == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            AnimatedKgText(value, fontSize = 30.sp)
            Text(
                if (value == null) "Brak rekordu" else "Rekord z ${polishDate(achievedOn)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun RecordsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.loadRecords() }
    val records = model.records
    val current = records?.current
    val history = records?.history.orEmpty().filterNot { it.archived }
    val latestSnatch = history.filter { it.lift == "snatch" }.maxByOrNull { it.achievedOn }
    val latestCleanAndJerk = history.filter { it.lift == "clean_and_jerk" }.maxByOrNull { it.achievedOn }
    val hasAnyRecord = current?.total != null || history.isNotEmpty()
    val totalTrend = remember(history) {
        var bestSnatch: Double? = null
        var bestCleanAndJerk: Double? = null
        history.sortedBy { it.achievedOn }.mapNotNull { row ->
            when (row.lift) {
                "snatch" -> bestSnatch = maxOf(bestSnatch ?: row.weightKg, row.weightKg)
                "clean_and_jerk" -> bestCleanAndJerk = maxOf(bestCleanAndJerk ?: row.weightKg, row.weightKg)
            }
            val snatch = bestSnatch
            val cleanAndJerk = bestCleanAndJerk
            if (snatch != null && cleanAndJerk != null) snatch + cleanAndJerk else null
        }
    }
    val bodyEntries = model.bodyEntries.sortedBy { it.recordedOn }
    val latestBody = bodyEntries.lastOrNull()
    val previousBody = bodyEntries.dropLast(1).lastOrNull()
    val bodyDelta = if (latestBody != null && previousBody != null) {
        latestBody.weightKg - previousBody.weightKg
    } else {
        null
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Rekordy życiowe", onBack, showBack = false) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (model.loading && records == null) {
                SkeletonBlock(190.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { SkeletonBlock(132.dp) }
                    Box(Modifier.weight(1f)) { SkeletonBlock(132.dp) }
                }
                SkeletonBlock(180.dp)
                SkeletonBlock(220.dp)
            } else {
                model.recordsError?.let { error ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Nie udało się wczytać danych", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            OutlinedButton(onClick = { model.loadRecords() }, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Spróbuj ponownie")
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "DWUBÓJ",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    )
                                    Text("Suma rwania i podrzutu", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                    Icon(
                                        Icons.Filled.EmojiEvents,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(11.dp).size(26.dp),
                                    )
                                }
                            }
                            AnimatedKgText(current?.total, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                InfoChip("Sinclair ${decimalText(current?.sinclair)}", emphasized = current?.sinclair != null)
                                InfoChip("Masa ${kgText(current?.bodyWeightKg ?: latestBody?.weightKg)}")
                            }
                            Text(
                                when {
                                    current?.sinclair != null ->
                                        "Sinclair porównuje dwubój z uwzględnieniem masy ciała i płci — im wyższy, tym lepszy wynik względny."
                                    current?.total == null ->
                                        "Po zapisaniu pierwszych rekordów zobaczysz tutaj sumę dwuboju i wynik Sinclair."
                                    current.bodyWeightKg == null ->
                                        "Dodaj masę ciała poniżej, aby obliczyć wynik Sinclair."
                                    else -> "Uzupełnij płeć w profilu zawodnika, aby obliczyć wynik Sinclair."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                if (!hasAnyRecord) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(14.dp).size(30.dp),
                                )
                            }
                            Text("Brak rekordów", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            Text(
                                "Rekordy pojawią się po zalogowaniu treningu i potwierdzeniu najlepszych podejść.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            )
                            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                                Text("Wróć do treningu")
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiftRecordCard("Rwanie", current?.snatch, latestSnatch?.achievedOn, Modifier.weight(1f))
                    LiftRecordCard("Podrzut", current?.cleanAndJerk, latestCleanAndJerk?.achievedOn, Modifier.weight(1f))
                }

                val otherRecords = listOfNotNull(
                    current?.backSquat?.let { "Przysiad tylny" to it },
                    current?.frontSquat?.let { "Przysiad przedni" to it },
                    current?.deadlift?.let { "Martwy ciąg" to it },
                )
                if (otherRecords.isNotEmpty()) {
                    SectionTitle("Pozostałe rekordy")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            otherRecords.forEachIndexed { index, (label, value) ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(label, fontWeight = FontWeight.Medium)
                                    Text(kgText(value), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                SectionTitle("Trend dwuboju", "Najlepsza suma osiągana na kolejnych etapach historii")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (totalTrend.size >= 2) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Początek ${kgText(totalTrend.first())}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text("Teraz ${kgText(totalTrend.last())}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                            }
                            GradientLineChart(
                                values = totalTrend,
                                chartDescription = "Trend dwuboju od ${kgText(totalTrend.first())} do ${kgText(totalTrend.last())}",
                                scaleFromZero = false,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Wykres pojawi się, gdy historia będzie zawierała co najmniej dwa etapy dwuboju.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }

                SectionTitle("Historia rekordów", if (history.isEmpty()) null else "Ostatnie potwierdzone wyniki")
                if (history.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Historia jest jeszcze pusta.",
                            modifier = Modifier.padding(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            history.take(12).forEachIndexed { index, row ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                        Icon(
                                            Icons.Filled.EmojiEvents,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(8.dp).size(20.dp),
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(liftLabel(row.lift), fontWeight = FontWeight.Bold)
                                        Text(shortPolishDate(row.achievedOn), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                    }
                                    Text(kgText(row.weightKg), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                }
                            }
                        }
                    }
                }

                SectionTitle("Masa ciała", "Aktualna masa wpływa na wynik Sinclair")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Ostatni pomiar", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text(kgText(latestBody?.weightKg ?: current?.bodyWeightKg), fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
                                Text(
                                    latestBody?.let { polishDate(it.recordedOn) } ?: "Brak zapisanej masy",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                            bodyDelta?.let { delta ->
                                InfoChip(
                                    when {
                                        delta > 0 -> "+${decimalText(delta, 1)} kg"
                                        delta < 0 -> "${decimalText(delta, 1)} kg"
                                        else -> "Bez zmiany"
                                    },
                                    emphasized = true,
                                )
                            }
                        }
                        var bodyRange by androidx.compose.runtime.remember {
                            mutableStateOf("all")
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                "all" to "Od początku",
                                "year" to "1 rok",
                                "6m" to "6 mies.",
                                "3m" to "3 mies.",
                                "1m" to "1 mies.",
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = bodyRange == key,
                                    onClick = { bodyRange = key },
                                    label = { Text(label, fontSize = 12.sp) },
                                    shape = Pill,
                                    modifier = Modifier.height(38.dp),
                                )
                            }
                        }
                        val rangedEntries = pl.cksslavia.slavsztanga.util.WeightGoal.filterRange(
                            bodyEntries.mapNotNull { entry ->
                                runCatching { LocalDate.parse(entry.recordedOn) }.getOrNull()
                                    ?.let { it to entry.weightKg }
                            },
                            bodyRange,
                        )
                        if (rangedEntries.size >= 2) {
                            GradientLineChart(
                                values = rangedEntries.map { it.second },
                                chartDescription = "Historia masy ciała od ${kgText(rangedEntries.first().second)} do ${kgText(rangedEntries.last().second)}",
                                scaleFromZero = false,
                                targetValue = model.bodyTargetKg,
                            )
                        }
                        model.bodyTargetKg?.let { target ->
                            val forecast = pl.cksslavia.slavsztanga.util.WeightGoal.forecast(
                                rangedEntries,
                                target,
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        "Cel: ${kgText(target)}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                    )
                                    if (forecast != null) {
                                        Text(
                                            when {
                                                forecast.remainingKg == 0.0 -> "Cel osiągnięty."
                                                forecast.remainingKg > 0 ->
                                                    "Do celu pozostało: +${decimalText(forecast.remainingKg, 1)} kg"
                                                else ->
                                                    "Do celu pozostało: ${decimalText(forecast.remainingKg, 1)} kg"
                                            },
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 14.sp,
                                        )
                                        Text(
                                            forecast.etaDate?.let { eta ->
                                                "Prognoza osiągnięcia celu: ${polishDate(eta.toString())}" +
                                                    " (tempo ${decimalText(forecast.kgPerWeek, 2)} kg/tydz.)"
                                            } ?: "Brak prognozy — trend z wybranego zakresu nie prowadzi do celu.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                model.bodyTargetInput,
                                { model.bodyTargetInput = sanitizeDecimalInput(it) },
                                label = { Text("Cel masy (kg)") },
                                placeholder = { Text("np. 65") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            OutlinedButton(
                                onClick = { model.saveBodyTarget() },
                                shape = Pill,
                                modifier = Modifier.height(50.dp),
                            ) {
                                Text("Zapisz cel", fontWeight = FontWeight.Bold)
                            }
                        }
                        model.info?.let { message ->
                            Text(
                                message,
                                color = if (message.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor(),
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                            )
                        }
                        OutlinedTextField(
                            model.body,
                            { model.body = sanitizeDecimalInput(it) },
                            label = { Text("Nowa masa ciała (kg)") },
                            placeholder = { Text("np. 64,5") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            enabled = !model.savingBody,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { model.saveBody() }),
                        )
                        Button(
                            onClick = { model.saveBody() },
                            enabled = !model.savingBody,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = Pill,
                        ) {
                            if (model.savingBody) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(10.dp))
                                Text("Zapisywanie…")
                            } else {
                                Icon(Icons.Filled.MonitorWeight, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Zapisz masę")
                            }
                        }
                        if (bodyEntries.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                            Text("Ostatnie wpisy", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            bodyEntries.asReversed().take(5).forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(kgText(entry.weightKg), fontWeight = FontWeight.Bold)
                                        Text(shortPolishDate(entry.recordedOn), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                    }
                                    IconButton(
                                        onClick = { model.deleteBody(entry) },
                                        enabled = model.deletingBodyDate == null,
                                        modifier = Modifier.size(44.dp),
                                    ) {
                                        if (model.deletingBodyDate == entry.recordedOn) {
                                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Usuń wpis masy z ${shortPolishDate(entry.recordedOn)}",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun RankingScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRanking() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Ranking", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.loading && model.ranking.isEmpty()) {
                SkeletonList()
            } else if (model.ranking.isEmpty()) {
                Text("Brak rankingu", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Pojawi się, gdy zawodnicy będą mieli rekordy i masę ciała.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            model.ranking.forEachIndexed { index, row ->
                StaggeredItem(index) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${row.rank}. ${row.displayName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Rwanie ${kgText(row.snatch)} · Podrzut ${kgText(row.cleanAndJerk)} · Dwubój ${kgText(row.total)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                        Text(
                            "Sinclair ${row.sinclair?.let { String.format(Locale("pl"), "%.2f", it) } ?: "—"}",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
fun AttendanceScreen(onBack: () -> Unit, model: AttendanceViewModel = hiltViewModel()) {
    val zone = ZoneId.of("Europe/Warsaw")
    val today = remember { LocalDate.now(zone) }
    var monthOffset by remember { mutableIntStateOf(0) }
    val month = remember(monthOffset) { YearMonth.from(today).plusMonths(monthOffset.toLong()) }
    val marksByDate = remember(model.marks) {
        model.marks.mapNotNull { mark -> runCatching { LocalDate.parse(mark.date) to mark }.getOrNull() }.toMap()
    }
    val monthMarks = remember(model.marks, month) {
        model.marks.filter { mark -> runCatching { YearMonth.from(LocalDate.parse(mark.date)) == month }.getOrDefault(false) }
    }
    val presentCount = monthMarks.count { it.present }
    val lateCount = monthMarks.count { it.present && it.late }
    val excusedCount = monthMarks.count { !it.present && it.excused }
    val absentCount = monthMarks.count { !it.present && !it.excused }
    val counted = presentCount + absentCount
    val frequency = if (counted == 0) null else presentCount.toFloat() / counted.toFloat()
    val monthLabel = remember(month) {
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("pl")))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pl")) else it.toString() }
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Moja obecność", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading && model.streak == null) {
                SkeletonBlock(120.dp)
                SkeletonBlock(96.dp)
                SkeletonBlock(280.dp)
                SkeletonBlock(88.dp)
            } else if (model.error != null && model.streak == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.EventAvailable, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp),
                        )
                        Text("Nie udało się wczytać obecności", fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                        Text(model.error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Button(onClick = { model.load() }, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                            Text("Spróbuj ponownie", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else {
                // Hero: seria treningów
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.fillMaxWidth().background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                ),
                            ),
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)) {
                                Icon(
                                    Icons.Filled.Whatshot, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(12.dp).size(32.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AnimatedIntText(model.streak ?: 0, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(
                                        when (model.streak ?: 0) {
                                            1 -> "trening z rzędu"
                                            else -> "treningów z rzędu"
                                        },
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium, fontSize = 15.sp,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                                Text(
                                    when {
                                        (model.streak ?: 0) >= 10 -> "Świetna passa — tak trzymaj!"
                                        (model.streak ?: 0) >= 3 -> "Dobra seria. Kolejny trening ją wydłuży."
                                        (model.streak ?: 0) == 0 -> "Zacznij serię na najbliższym treningu."
                                        else -> "Seria rośnie z każdym treningiem."
                                    },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                // Statystyki miesiąca + pierścień frekwencji
                SectionTitle("Ten miesiąc", monthLabel)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                            val ringProgress by animateFloatAsState(
                                targetValue = frequency ?: 0f,
                                animationSpec = tween(800, easing = FastOutSlowInEasing),
                                label = "frequencyRing",
                            )
                            CircularProgressIndicator(
                                progress = { ringProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.size(96.dp),
                                color = successColor(),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeWidth = 10.dp,
                                strokeCap = StrokeCap.Round,
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    frequency?.let { "${(it * 100).toInt()}%" } ?: "—",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                                )
                                Text("frekwencja", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Obecne", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$presentCount", fontWeight = FontWeight.Bold, color = successColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Spóźnienia", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$lateCount", fontWeight = FontWeight.Bold, color = warningColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Usprawiedliwione", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$excusedCount", fontWeight = FontWeight.Bold, color = infoColor())
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Nieobecne", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                Text("$absentCount", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            if (monthMarks.isEmpty()) {
                                Text(
                                    "Brak wpisów w tym miesiącu.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                // Kalendarz miesiąca
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { monthOffset -= 1 }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Poprzedni miesiąc")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    Icons.Filled.CalendarMonth, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                                )
                                Text(monthLabel, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            }
                            IconButton(
                                onClick = { if (monthOffset < 0) monthOffset += 1 },
                                enabled = monthOffset < 0,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Następny miesiąc")
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { day ->
                                Text(
                                    day,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        val firstDay = month.atDay(1)
                        val leadingBlanks = firstDay.dayOfWeek.value - 1
                        val cells: List<LocalDate?> = List(leadingBlanks) { null } +
                            (1..month.lengthOfMonth()).map { month.atDay(it) }
                        cells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                week.forEach { date ->
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (date != null) {
                                            val mark = marksByDate[date]
                                            val isToday = date == today
                                            Surface(
                                                shape = CircleShape,
                                                color = when {
                                                    mark != null -> attendanceColor(mark).copy(alpha = 0.18f)
                                                    else -> Color.Transparent
                                                },
                                                border = if (isToday) {
                                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                                } else null,
                                                modifier = Modifier.size(38.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            "${date.dayOfMonth}",
                                                            fontSize = 14.sp,
                                                            fontWeight = if (isToday || mark != null) FontWeight.Bold else FontWeight.Normal,
                                                            color = when {
                                                                mark != null -> attendanceColor(mark)
                                                                date.isAfter(today) -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                                else -> MaterialTheme.colorScheme.onSurface
                                                            },
                                                        )
                                                        if (mark != null) {
                                                            Box(
                                                                Modifier.size(5.dp).clip(CircleShape)
                                                                    .background(attendanceColor(mark)),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge("Obecny", successColor())
                            StatusBadge("Spóźnienie", warningColor())
                            StatusBadge("Usprawiedliwiony", infoColor())
                            StatusBadge("Nieobecny", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                // Ostatnie wpisy / pusty stan
                SectionTitle("Ostatnie wpisy")
                if (model.marks.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.EventAvailable, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp).size(30.dp),
                                )
                            }
                            Text("Brak wpisów obecności", fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
                            Text(
                                "Gdy trener oznaczy Twoją obecność na treningu, wpisy, kalendarz i seria pojawią się tutaj.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center,
                            )
                            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                                Text("Wróć do treningu", fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                } else {
                    val recent = model.marks.sortedByDescending { it.date }.take(10)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            recent.forEachIndexed { index, mark ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(polishDate(mark.date), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text(
                                            runCatching {
                                                LocalDate.parse(mark.date)
                                                    .format(DateTimeFormatter.ofPattern("EEEE", Locale("pl")))
                                                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pl")) else it.toString() }
                                            }.getOrDefault(""),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                        )
                                    }
                                    StatusBadge(attendanceLabel(mark), attendanceColor(mark))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@HiltViewModel
class AttendanceViewModel @Inject constructor(
    private val api: SlavApi,
    private val offline: OfflineStore,
) : ViewModel() {
    var streak by mutableStateOf<Int?>(null)
    var marks by mutableStateOf<List<AttendanceMark>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)

    init { load() }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val fresh = api.attendance()
                offline.write("attendance", fresh)
                streak = fresh.streak
                marks = fresh.marks.orEmpty()
            } catch (_: Exception) {
                val hit = offline.read("attendance", AttendanceMe::class.java)
                if (hit != null) {
                    streak = hit.value.streak
                    marks = hit.value.marks.orEmpty()
                } else {
                    error = "Brak połączenia i brak zapisanej obecności offline."
                }
            }
            loading = false
        }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailingText: String? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
                danger -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.outline
                    danger -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.padding(9.dp).size(22.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    danger -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (trailingText != null) {
            Text(trailingText, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ProfileMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    onHistory: () -> Unit,
    onRanking: () -> Unit,
    onAchievements: () -> Unit,
    onProgress: () -> Unit,
    onEvents: () -> Unit = onRanking,
    onReadiness: () -> Unit = onRanking,
    model: ProfileViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { model.load() }
    val me = model.me
    val athlete = me?.athlete
    val displayName = me?.user?.displayName?.takeIf { it.isNotBlank() } ?: athlete?.displayName?.takeIf { it.isNotBlank() } ?: "Zawodnik"
    val initials = displayName.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "Z" }
    val roleLabel = when (me?.user?.role) {
        "superadmin" -> if (me.user.hasAthleteProfile) "Superadmin i zawodnik" else "Superadmin"
        "coach" -> if (me.user.hasAthleteProfile) "Trener i zawodnik" else "Trener"
        "athlete" -> "Zawodnik"
        else -> "Konto zawodnika"
    }
    val visibilityLabel = when (athlete?.planVisibility) {
        "today_only" -> "Plan widoczny tylko na dziś."
        "full_week" -> "Plan widoczny na cały tydzień."
        else -> "Plan na jutro pojawia się po 18:00."
    }
    val attendance = model.attendance
    val marks = attendance?.marks.orEmpty()
    val attendancePercent = if (marks.isEmpty()) null else {
        (marks.count { it.present } * 100.0 / marks.size).toInt()
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Profil", onBack, showBack = false) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (model.loading && me == null) {
                SkeletonBlock(150.dp)
                SkeletonBlock(92.dp)
                SkeletonBlock(250.dp)
                SkeletonBlock(170.dp)
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                    Text(
                                        initials,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 24.sp,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(displayName, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                                    me?.user?.login?.takeIf { it.isNotBlank() }?.let { login ->
                                        Text("@$login", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                                    }
                                    Text(roleLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                athlete?.weightCategory?.takeIf { it.isNotBlank() }?.let { category ->
                                    InfoChip("Kategoria $category kg", emphasized = true)
                                }
                                model.records?.current?.bodyWeightKg?.let { body ->
                                    InfoChip("Masa ${kgText(body)}")
                                }
                                athlete?.groupName?.takeIf { it.isNotBlank() }?.let { group ->
                                    InfoChip(group)
                                }
                            }
                            if (model.loadError != null) {
                                Text(
                                    model.loadError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ProfileMetric("Dwubój", kgText(model.records?.current?.total), Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(46.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)))
                            ProfileMetric("Sinclair", decimalText(model.records?.current?.sinclair), Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(46.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)))
                            ProfileMetric(
                                "Seria",
                                attendance?.streak?.let { "$it" } ?: "—",
                                Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Frekwencja", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            Text(
                                attendancePercent?.let { "$it%" } ?: "Brak danych",
                                fontWeight = FontWeight.Bold,
                                color = if (attendancePercent == null) MaterialTheme.colorScheme.onSurfaceVariant else successColor(),
                            )
                        }
                    }
                }

                SectionTitle("Trening", "Twoje wyniki, historia i rywalizacja")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ProfileMenuRow(Icons.Filled.History, "Historia", "Zapisane treningi i komentarze trenera", onHistory)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.TrendingUp, "Postępy", "Obciążenie, rekordy i trend dwuboju", onProgress)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.EmojiEvents, "Osiągnięcia", "Medale i postępy do kolejnych celów", onAchievements)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.Leaderboard, "Ranking", "Porównanie dwuboju i Sinclair", onRanking)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.EmojiEvents, "Zawody", "Kalendarz, zgłoszenia, wyniki i odliczanie", onEvents)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(Icons.Filled.HealthAndSafety, "Gotowość zawodnika", "Codzienny check-in, wykres formy i kalkulator talerzy", onReadiness)
                    }
                }

                SectionTitle("Konto", "Bezpieczeństwo i aplikacja")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ProfileMenuRow(Icons.Filled.Lock, "Zmień hasło", "Ustaw nowe hasło do konta", onChangePassword)
                        HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ProfileMenuRow(
                            icon = Icons.Filled.Update,
                            title = if (model.updating) "Aktualizacja…" else "Sprawdź aktualizację",
                            subtitle = if (BuildConfig.IS_PLAY_BUILD) {
                                "Sprawdź aktualizację w Google Play"
                            } else {
                                "Pobierz najnowszą wersję aplikacji"
                            },
                            onClick = { model.checkAndInstall() },
                            enabled = !model.updating,
                            trailingText = BuildConfig.VERSION_NAME,
                        )
                    }
                }
                model.updateMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            message,
                            modifier = Modifier.padding(14.dp),
                            color = if (message.contains("nie powiodła") || message.contains("Nie udało")) MaterialTheme.colorScheme.error else successColor(),
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                        )
                    }
                }

                SectionTitle("Wygląd", "Motyw aplikacji na tym telefonie")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Motyw", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        ThemeModeSelector()
                        Text("Akcent aplikacji", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        AccentSelector()
                        Text("Styl interfejsu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        StyleSelector()
                        Text(
                            "Systemowy podąża za ustawieniem telefonu. Motyw i akcent zapisują się na tym urządzeniu i działają od razu.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileMenuRow(
                        icon = Icons.Filled.Logout,
                        title = "Wyloguj się",
                        subtitle = "Zakończ sesję na tym urządzeniu",
                        onClick = { model.logout() },
                        danger = true,
                    )
                }

                Text(
                    "$visibilityLabel Wersja ${BuildConfig.VERSION_NAME}.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(4.dp))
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

@HiltViewModel
class ProfileViewModel @Inject constructor(
    val session: SessionStore,
    private val api: SlavApi,
    private val offline: OfflineStore,
    private val updater: AppUpdater,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var me by mutableStateOf<MeView?>(null)

    /** Wylogowanie wyrejestrowuje token FCM tego konta w tej aplikacji. */
    fun logout() {
        val token = session.pushToken()
        viewModelScope.launch {
            if (token != null) {
                runCatching { api.unregisterDevice(DeviceBody(token, app = "athlete")) }
            }
            // Cache odczytu znika przy wylogowaniu; kolejka zapisu zostaje
            // per konto i wyśle się po ponownym zalogowaniu tego konta.
            offline.clearCacheOnLogout()
            session.clear()
        }
    }
    var records by mutableStateOf<RecordsView?>(null)
    var attendance by mutableStateOf<AttendanceMe?>(null)
    var loading by mutableStateOf(true)
    var loadError by mutableStateOf<String?>(null)
    var updateMessage by mutableStateOf<String?>(null)
    var updating by mutableStateOf(false)
    var playUpdateOffer by mutableStateOf<PlayManualUpdateOffer?>(null)

    fun dismissPlayUpdate() {
        playUpdateOffer = null
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            loadError = null
            try {
                me = api.me().also { offline.write("me", it) }
            } catch (_: Exception) {
                me = offline.read("me", MeView::class.java)?.value
                if (me == null) loadError = "Brak połączenia i brak danych profilu offline."
            }
            records = runCatching { api.records().also { offline.write("records", it) } }
                .getOrElse { offline.read("records", RecordsView::class.java)?.value }
            attendance = runCatching { api.attendance().also { offline.write("attendance", it) } }
                .getOrElse { offline.read("attendance", AttendanceMe::class.java)?.value }
            loading = false
        }
    }

    fun checkAndInstall() {
        viewModelScope.launch {
            updating = true
            updateMessage = null
            playUpdateOffer = null
            try {
                if (BuildConfig.IS_PLAY_BUILD) {
                    val health = withContext(Dispatchers.IO) { readClientHealth(trainerApp = false) }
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

@Composable
fun AchievementsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadMedals() }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Osiągnięcia", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.loading && model.medals.isEmpty()) {
                SkeletonList()
            } else if (model.medals.isEmpty()) {
                Text("Brak medali", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Pojawią się, gdy zapiszesz trening albo rekord.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            model.medals.forEachIndexed { index, medal ->
                val target = if (medal.target <= 0.0) 1.0 else medal.target
                StaggeredItem(index) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = if (medal.earned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(medal.name, fontWeight = FontWeight.Bold)
                        }
                        Text(medal.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        val medalProgress by animateFloatAsState(
                            targetValue = (medal.progress / target).toFloat().coerceIn(0f, 1f),
                            animationSpec = tween(700),
                            label = "medalProgress",
                        )
                        LinearProgressIndicator(
                            progress = { medalProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = if (medal.earned) successColor() else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Text(
                            if (medal.earned) "Zdobyte" else "${kgText(medal.progress)} / ${kgText(target)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
                }
            }
        }
    }
}

private fun volumeLabel(volumeKg: Double): String =
    if (volumeKg >= 1000.0) String.format(Locale("pl"), "%.1f t", volumeKg / 1000.0)
    else "${volumeKg.toInt()} kg"

private fun shortDate(date: LocalDate): String =
    String.format(Locale.US, "%02d.%02d", date.dayOfMonth, date.monthValue)

@Composable
private fun WeeklyBars(weeks: List<WeekLoad>) {
    val reducedMotion = rememberReducedMotion()
    val maxVolume = weeks.maxOfOrNull { it.volumeKg }?.coerceAtLeast(1.0) ?: 1.0
    val description = "Obciążenie tygodniowe: " + weeks.joinToString { week ->
        "${shortDate(week.weekStart)} ${volumeLabel(week.volumeKg)}"
    }
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        weeks.forEachIndexed { index, week ->
            val fraction = (week.volumeKg / maxVolume).toFloat().coerceIn(0.04f, 1f)
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = if (reducedMotion) tween(0) else tween(650, delayMillis = index * 60),
                label = "weekBar",
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    volumeLabel(week.volumeKg),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height((120f * animatedFraction).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                if (index == weeks.lastIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                },
                            ),
                    )
                }
                Text(
                    shortDate(week.weekStart),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun ProgressScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadProgress() }
    val weeks = remember(model.volumes) {
        weeklyLoad(model.volumes.map { it.date to it.volumeKg })
    }
    val trend = remember(model.progressRecords) {
        totalTrend(model.progressRecords.map { Triple(it.lift, it.date, it.kg) })
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Postępy", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading && model.volumes.isEmpty() && model.progressRecords.isEmpty()) {
                SkeletonBlock(200.dp)
                SkeletonBlock(200.dp)
                SkeletonBlock(120.dp)
            } else {
                Text("Obciążenie tygodnia", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (weeks.isEmpty()) {
                            Text(
                                "Brak danych. Zapisz trening, żeby zobaczyć obciążenie tygodnia.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            WeeklyBars(weeks)
                            Text(
                                "Suma objętości (powtórzenia × kg) z ostatnich tygodni z treningami; data = poniedziałek tygodnia.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                Text("Trend dwuboju", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (trend.size < 2) {
                            Text(
                                "Trend pojawi się, gdy historia rekordów będzie miała co najmniej dwa punkty dwuboju (rwanie + podrzut).",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            trend.lastOrNull()?.let { point ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Aktualnie", fontWeight = FontWeight.Medium)
                                    AnimatedKgText(point.totalKg, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Aktualnie", fontWeight = FontWeight.Medium)
                                AnimatedKgText(
                                    trend.last().totalKg,
                                    fontSize = 20.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            GradientLineChart(
                                values = trend.map { it.totalKg },
                                chartDescription = "Trend dwuboju od ${kgText(trend.first().totalKg)} " +
                                    "(${shortDate(trend.first().date)}) do ${kgText(trend.last().totalKg)} " +
                                    "(${shortDate(trend.last().date)})",
                                scaleFromZero = false,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${shortDate(trend.first().date)} · ${kgText(trend.first().totalKg)}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "${shortDate(trend.last().date)} · ${kgText(trend.last().totalKg)}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Text("Forma i Sinclair", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sinclairPoints = model.sinclairHistory.filter { it.sinclair != null }
                        if (sinclairPoints.size < 2) {
                            Text(
                                "Wykres Sinclair pojawi się, gdy historia rekordów dwuboju będzie miała co najmniej dwa punkty i zapisaną masę ciała.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            sinclairPoints.lastOrNull()?.sinclair?.let { value ->
                                ChartHeader("Sinclair", decimalText(value, 1))
                            }
                        } else {
                            ChartHeader("Sinclair", decimalText(sinclairPoints.last().sinclair, 1))
                            GradientLineChart(
                                values = sinclairPoints.map { it.sinclair ?: 0.0 },
                                chartDescription = "Historia wyniku Sinclair od ${decimalText(sinclairPoints.first().sinclair, 1)} " +
                                    "do ${decimalText(sinclairPoints.last().sinclair, 1)}",
                                scaleFromZero = false,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${sinclairPoints.first().date} · ${decimalText(sinclairPoints.first().sinclair, 1)} pkt",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "${sinclairPoints.last().date} · ${decimalText(sinclairPoints.last().sinclair, 1)} pkt",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Text("Heatmapa obecności", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.progressAttendance.isEmpty()) {
                            Text(
                                "Brak oznaczeń obecności — heatmapa pojawi się, gdy trener oznaczy pierwsze treningi.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            AttendanceHeatmap(
                                marks = model.progressAttendance.mapNotNull { mark ->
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
                    }
                }
                Text("Objętość treningów", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.volumes.isEmpty()) {
                            Text(
                                "Brak danych. Zapisz trening, żeby zobaczyć wykres.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            GradientLineChart(
                                values = model.volumes.map { it.volumeKg },
                                chartDescription = "Objętość ostatnich treningów, " +
                                    "ostatnia ${volumeLabel(model.volumes.last().volumeKg)}",
                                scaleFromZero = true,
                            )
                            model.volumes.takeLast(6).forEach { row ->
                                Text("${row.date} · ${volumeLabel(row.volumeKg)}", fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Home(inboxModel: InboxViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val deepLink by DeepLinkBus.pending.collectAsState()
    LaunchedEffect(deepLink) {
        val target = DeepLinkBus.consume() ?: return@LaunchedEffect
        val route = athleteRouteFor(target)
        nav.navigate(route) {
            launchSingleTop = true
            popUpTo("today") { inclusive = route == "today" }
        }
    }
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Licznik nieprzeczytanych na zakładce Powiadomień — odświeżany przy
    // każdej zmianie ekranu (np. po przeczytaniu w skrzynce).
    LaunchedEffect(currentRoute) { inboxModel.load(refresh = true, audience = "athlete") }
    val tabs = listOf(
        BottomTab("today", "Dziś", Icons.Filled.FitnessCenter),
        BottomTab("records", "Rekordy", Icons.Filled.EmojiEvents),
        BottomTab("events", "Zawody", Icons.Filled.CalendarMonth),
        BottomTab("inbox", "Powiadomienia", Icons.Filled.Notifications, inboxModel.unreadCount),
        BottomTab("profile", "Profil", Icons.Filled.Person),
    )
    fun openTab(route: String) {
        if (route == currentRoute) return
        nav.navigate(route) {
            launchSingleTop = true
            popUpTo("today") { saveState = true }
            restoreState = true
        }
    }
    val reducedMotion = rememberReducedMotion()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            SlavBottomBar(
                tabs = tabs,
                selectedId = athleteTabFor(currentRoute),
                onSelect = { openTab(it) },
            )
        },
    ) { padding ->
        NavHost(
            nav,
            startDestination = "today",
            modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()),
            enterTransition = {
                if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 5 }
                }
            },
            exitTransition = {
                if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 8 }
                }
            },
            popEnterTransition = {
                if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(280)) + slideInHorizontally(tween(280)) { -it / 5 }
                }
            },
            popExitTransition = {
                if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 8 }
                }
            },
        ) {
            composable("today") {
                TodayScreen(
                    onRecords = { openTab("records") },
                    onAttendance = { nav.navigate("attendance") { launchSingleTop = true } },
                    onProfile = { openTab("profile") },
                    onProgress = { nav.navigate("progress") { launchSingleTop = true } },
                    onAchievements = { nav.navigate("achievements") { launchSingleTop = true } },
                    onInbox = { openTab("inbox") },
                    onEvents = { openTab("events") },
                    onReadiness = { nav.navigate("readiness") { launchSingleTop = true } },
                    onHistory = { nav.navigate("history") { launchSingleTop = true } },
                )
            }
            composable("readiness") { ReadinessScreen(onBack = { nav.popBackStack() }) }
            composable("inbox") { InboxScreen(onBack = { openTab("today") }, showBack = false, audience = "athlete") }
            composable("events") { EventsScreen(trainer = false) }
            composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
            composable("records") { RecordsScreen(onBack = { openTab("today") }) }
            composable("ranking") { RankingScreen(onBack = { nav.popBackStack() }) }
            composable("profile") {
                ProfileScreen(
                    onBack = { openTab("today") },
                    onChangePassword = { nav.navigate("password") },
                    onHistory = { nav.navigate("history") },
                    onRanking = { nav.navigate("ranking") },
                    onAchievements = { nav.navigate("achievements") },
                    onProgress = { nav.navigate("progress") },
                    onEvents = { openTab("events") },
                    onReadiness = { nav.navigate("readiness") { launchSingleTop = true } },
                )
            }
            composable("password") {
                PasswordScreen(
                    mustChange = false,
                    onDone = { nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("achievements") { AchievementsScreen(onBack = { nav.popBackStack() }) }
            composable("progress") { ProgressScreen(onBack = { nav.popBackStack() }) }
            composable("attendance") { AttendanceScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
