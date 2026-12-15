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
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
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
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import pl.cksslavia.slavsztanga.util.WeekLoad
import pl.cksslavia.slavsztanga.util.totalTrend
import pl.cksslavia.slavsztanga.util.weeklyLoad
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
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

/**
 * Czy system ma wyłączone animacje (skala animacji 0 w ustawieniach
 * dostępności / opcjach programisty). Wtedy przechodzimy bez ruchu:
 * przejścia natychmiastowe, skeleton bez pulsowania, brak konfetti.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val resolver = context.contentResolver
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
                Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Delikatne, kaskadowe wejście wiersza listy (maks. 8 kroków opóźnienia). */
@Composable
private fun StaggeredItem(index: Int, content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    var visible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) {
        if (!visible) {
            delay((index.coerceIn(0, 8) * 45).toLong())
            visible = true
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 6 }
        },
    ) { content() }
}

@Composable
private fun successColor(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)

@Composable
fun SlavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkScheme() else lightScheme(),
        typography = Typography(
            headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp),
            titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp),
            titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp),
            bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
            bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
            labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp),
        ),
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}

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

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value,
        onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(5.dp),
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction() }, onNext = { onImeAction() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Ukryj hasło" else "Pokaż hasło",
                )
            }
        },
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
                session.save(result.accessToken, result.refreshToken, result.mustChangePassword, result.user.id)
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
            OutlinedTextField(
                login,
                { login = it },
                label = { Text("Login") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(5.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
            )
            PasswordField(password, { password = it }, label = "Hasło", onImeAction = { if (!model.busy) model.submit(login, password) })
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
    var busy by mutableStateOf(false)
    var done by mutableStateOf(false)

    // current == null tylko przy wymuszonej zmianie hasła tymczasowego.
    fun submit(current: String?, next: String, repeat: String) {
        if (busy) return
        if (next != repeat) {
            error = "Nowe hasła nie są takie same"
            return
        }
        if (next.length !in 10..128 || next.none { it.isLetter() } || next.none { it.isDigit() }) {
            error = "Hasło ma mieć 10–128 znaków, literę i cyfrę"
            return
        }
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.changePassword(PasswordBody(current, next))
                session.save(result.accessToken, result.refreshToken, false, result.user.id)
                done = true
            } catch (_: IOException) {
                error = "Brak połączenia z serwerem"
            } catch (_: Exception) {
                error = if (current == null) {
                    "Nie udało się ustawić hasła. Hasło ma mieć 10–128 znaków, literę i cyfrę."
                } else {
                    "Nie udało się zmienić hasła. Sprawdź obecne hasło; nowe ma mieć 10–128 znaków, literę i cyfrę."
                }
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun PasswordScreen(
    mustChange: Boolean,
    onDone: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    model: PasswordViewModel = hiltViewModel(),
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    LaunchedEffect(model.done) {
        if (model.done) onDone()
    }
    fun submit() = model.submit(if (mustChange) null else current, next, repeat)
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
            }
        }
        Text(if (mustChange) "Ustaw hasło" else "Zmień hasło", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            if (mustChange) {
                "Pierwsze logowanie: ustaw własne hasło. Hasło tymczasowe nie będzie już potrzebne."
            } else {
                "Podaj obecne hasło i ustaw nowe."
            },
            color = MaterialTheme.colorScheme.primary,
            fontSize = 16.sp,
        )
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!mustChange) {
            PasswordField(current, { current = it }, label = "Obecne hasło", imeAction = ImeAction.Next)
        }
        PasswordField(next, { next = it }, label = "Nowe hasło", imeAction = ImeAction.Next)
        PasswordField(repeat, { repeat = it }, label = "Powtórz nowe hasło", onImeAction = { submit() })
        Text(
            "Hasło ma mieć 10–128 znaków, literę i cyfrę.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Button(
            onClick = { submit() },
            enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = Pill,
        ) {
            Text(if (model.busy) "Zapisywanie…" else "Zapisz", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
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
    private val cache: CacheDao,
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
    var logged by mutableStateOf<Set<String>>(emptySet())
    var tomorrow by mutableStateOf<ScheduleSession?>(null)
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
            outbox.countFlow().collect { count ->
                pending = count
                if (count > 0) SyncWorker.enqueue(context)
            }
        }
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
                session.userId()?.let { userId ->
                    cache.write(ScheduleCache(userId = userId, json = gson.toJson(plan)))
                }
                val streak = runCatching { api.attendance() }.getOrDefault(AttendanceMe(0))
                show(plan, streak.streak)
            } catch (_: IOException) {
                val cached = session.userId()
                    ?.let { userId -> cache.read(userId) }
                    ?.let { gson.fromJson(it.json, ScheduleOut::class.java) }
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
                    item.resolvedKg != null -> formatKgInput(item.resolvedKg)
                    item.loadType == "kg" -> formatKgInput(item.loadValue)
                    else -> ""
                }
                ItemDraft(item, List(item.sets) { SetDraft(item.reps.toString(), weightText) })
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
                        draft.item.exerciseId,
                        index + 1,
                        if (skipped) 0 else set.repsText.toIntOrNull() ?: 0,
                        parseKg(set.weightText) ?: 0.0,
                        if (skipped || set.rpe.isBlank()) null else parseKg(set.rpe),
                        skipped,
                        set.outcome == SetOutcome.SUCCESS,
                        set.note,
                    )
                },
            )
            try {
                outbox.insert(OutboxEntity(clientId, gson.toJson(body), session.userId()))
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

@OptIn(ExperimentalMaterial3Api::class)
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
        if (item.loadType == "percent" && item.resolvedKg == null) {
            Text(
                "Procent nie został przeliczony na kg, bo brakuje rekordu źródłowego. Wpisz ciężar ręcznie w każdej serii.",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        if (item.notes.isNotBlank()) {
            Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        draft.sets.forEachIndexed { setIndex, set ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Seria ${setIndex + 1}", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = set.outcome == SetOutcome.SUCCESS,
                            onClick = { model.patchSet(index, setIndex) { it.copy(outcome = SetOutcome.SUCCESS) } },
                            label = { Text("Udana") },
                        )
                        FilterChip(
                            selected = set.outcome == SetOutcome.FAILED,
                            onClick = { model.patchSet(index, setIndex) { it.copy(outcome = SetOutcome.FAILED) } },
                            label = { Text("Nieudana") },
                        )
                        FilterChip(
                            selected = set.outcome == SetOutcome.SKIPPED,
                            onClick = { model.patchSet(index, setIndex) { it.copy(outcome = SetOutcome.SKIPPED) } },
                            label = { Text("Pominięta") },
                        )
                    }
                    OutlinedTextField(
                        set.note,
                        { raw -> model.patchSet(index, setIndex) { it.copy(note = raw) } },
                        label = { Text("Notatka do serii") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(5.dp),
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            set.repsText,
                            { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                model.patchSet(index, setIndex) { it.copy(repsText = digits) }
                            },
                            label = { Text("Powt.") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        OutlinedTextField(
                            set.weightText,
                            { raw -> model.patchSet(index, setIndex) { it.copy(weightText = sanitizeDecimalInput(raw)) } },
                            label = { Text("kg") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        OutlinedTextField(
                            set.rpe,
                            { raw -> model.patchSet(index, setIndex) { it.copy(rpe = sanitizeDecimalInput(raw)) } },
                            label = { Text("RPE") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(5.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
            val restProgress by animateFloatAsState(
                targetValue = restLeft.toFloat() / item.restSeconds.coerceAtLeast(1).toFloat(),
                animationSpec = tween(950, easing = LinearEasing),
                label = "restProgress",
            )
            LinearProgressIndicator(
                progress = { restProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        } else if (item.restSeconds > 0) {
            OutlinedButton(onClick = { restLeft = item.restSeconds }, modifier = Modifier.height(40.dp), shape = Pill) {
                Text("Przerwa ${item.restSeconds}s", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
            }
        }
        val saveState = model.saveStates[item.itemId] ?: ItemSaveState.IDLE
        val saving = saveState == ItemSaveState.SAVING
        val saved = saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE
        Button(
            onClick = { model.saveItem(index) },
            enabled = !saving && !saved,
            modifier = Modifier.fillMaxWidth().height(46.dp),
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
        }
        PrCandidates(model)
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
            shape = RoundedCornerShape(16.dp),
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
    model: TodayViewModel = hiltViewModel(),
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
                ExerciseLog(target, model, onBack = { openExercise = -1 })
            } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    SkeletonBlock(120.dp)
                    SkeletonBlock(88.dp)
                    SkeletonBlock(64.dp)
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
                                val done = draft.item.itemId in model.logged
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
                    PrCandidates(model)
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
    }
}

@HiltViewModel
class ListViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var logs by mutableStateOf<List<WorkoutLog>>(emptyList())
    var medals by mutableStateOf<List<Medal>>(emptyList())
    var volumes by mutableStateOf<List<ProgressSession>>(emptyList())
    var progressRecords by mutableStateOf<List<ProgressRecord>>(emptyList())
    var records by mutableStateOf<RecordsView?>(null)
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var body by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    // true tylko do pierwszego wyniku; ekrany pokazują wtedy skeleton
    // zamiast mylącego stanu pustego („Brak wpisów" przed wczytaniem).
    var loading by mutableStateOf(true)

    fun loadLogs() = viewModelScope.launch {
        loading = true
        runCatching { api.logs() }.onSuccess { logs = it }
        loading = false
    }

    fun loadRecords() = viewModelScope.launch {
        loading = true
        runCatching { api.records() }.onSuccess { records = it }
        loading = false
    }

    fun loadRanking() = viewModelScope.launch {
        loading = true
        runCatching { api.ranking() }.onSuccess { ranking = it.rows }
        loading = false
    }

    fun loadMedals() = viewModelScope.launch {
        loading = true
        runCatching { api.achievements() }.onSuccess { medals = it.achievements }
        loading = false
    }

    fun loadProgress() = viewModelScope.launch {
        loading = true
        runCatching { api.progress() }.onSuccess {
            volumes = it.sessions
            progressRecords = it.records.orEmpty()
        }
        loading = false
    }

    fun saveBody() {
        val kg = parseKg(body)
        if (kg == null || kg !in 20.0..300.0) {
            info = "Nie zapisano: wpisz masę ciała w kg (np. 64,5)."
            return
        }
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
fun RecordsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRecords() }
    val current = model.records?.current
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Rekordy życiowe", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading && model.records == null) {
                SkeletonBlock(150.dp)
                SkeletonBlock(72.dp)
                SkeletonBlock(72.dp)
            } else {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dwubój", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Rwanie", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        AnimatedKgText(current?.snatch, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Podrzut", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        AnimatedKgText(current?.cleanAndJerk, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Suma", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        AnimatedKgText(current?.total, fontSize = 26.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Sinclair  ${current?.sinclair ?: "—"}", color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            }
            model.info?.let { Text(it, color = if (it.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor()) }
            model.records?.history.orEmpty().forEach { row ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(kgText(row.weightKg), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("${liftLabel(row.lift)} · ${row.achievedOn}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
            OutlinedTextField(
                model.body,
                { model.body = sanitizeDecimalInput(it) },
                label = { Text("Masa ciała (kg)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(5.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Button(onClick = { model.saveBody() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Zapisz") }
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
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { SubBar("Moja obecność", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading) {
                SkeletonBlock(84.dp)
                SkeletonBlock(72.dp)
                SkeletonBlock(72.dp)
            } else {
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
}

@HiltViewModel
class AttendanceViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var streak by mutableStateOf<Int?>(null)
    var marks by mutableStateOf<List<AttendanceMark>>(emptyList())
    var loading by mutableStateOf(true)

    init {
        viewModelScope.launch {
            runCatching { api.attendance() }.onSuccess {
                streak = it.streak
                marks = it.marks.orEmpty()
            }
            loading = false
        }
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
            OutlinedButton(onClick = onChangePassword, modifier = Modifier.fillMaxWidth().height(46.dp), shape = Pill) { Text("Zmień hasło") }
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

/**
 * Wspólny mini-wykres liniowy (objętość sesji, trend dwuboju): siatka,
 * wypełnienie pod linią i animowane odsłanianie z lewej do prawej.
 * scaleFromZero dla objętości; trend skaluje się do zakresu danych,
 * inaczej wzrost o kilka kg byłby niewidoczny.
 */
@Composable
private fun MiniLineChart(
    values: List<Double>,
    chartDescription: String,
    scaleFromZero: Boolean,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val reveal = remember(values) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(values, reducedMotion) {
        if (reducedMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
        }
    }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline
    Canvas(
        modifier.fillMaxWidth().height(180.dp)
            .semantics { contentDescription = chartDescription },
    ) {
        if (values.isEmpty()) return@Canvas
        val rawMax = values.max()
        val rawMin = values.min()
        val maxValue: Double
        val minValue: Double
        if (scaleFromZero) {
            minValue = 0.0
            maxValue = (rawMax * 1.05).coerceAtLeast(1.0)
        } else {
            val range = (rawMax - rawMin).coerceAtLeast(2.0)
            minValue = rawMin - range * 0.2
            maxValue = rawMax + range * 0.2
        }
        val span = (maxValue - minValue).coerceAtLeast(1.0)
        fun pointAt(index: Int): Offset {
            val x = if (values.size == 1) {
                size.width / 2f
            } else {
                10f + (size.width - 20f) * index.toFloat() / (values.size - 1).toFloat()
            }
            val fraction = ((values[index] - minValue) / span).toFloat().coerceIn(0f, 1f)
            val y = size.height - 12f - fraction * (size.height - 24f)
            return Offset(x, y)
        }
        // Siatka: dół, środek, góra.
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val y = 12f + fraction * (size.height - 24f)
            drawLine(gridColor.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
        val progress = reveal.value
        val revealedSegments = progress * (values.size - 1).coerceAtLeast(0).toFloat()
        val visiblePoints = mutableListOf<Offset>()
        if (values.size == 1) {
            visiblePoints += pointAt(0)
        } else {
            for (index in 1 until values.size) {
                val segment = (revealedSegments - (index - 1).toFloat()).coerceIn(0f, 1f)
                if (segment <= 0f) break
                val from = pointAt(index - 1)
                val to = pointAt(index)
                val end = Offset(
                    from.x + (to.x - from.x) * segment,
                    from.y + (to.y - from.y) * segment,
                )
                if (visiblePoints.isEmpty()) visiblePoints += from
                visiblePoints += end
                if (segment < 1f) break
            }
            if (visiblePoints.isEmpty()) visiblePoints += pointAt(0)
        }
        if (visiblePoints.size > 1) {
            val fill = Path().apply {
                moveTo(visiblePoints.first().x, size.height)
                visiblePoints.forEach { lineTo(it.x, it.y) }
                lineTo(visiblePoints.last().x, size.height)
                close()
            }
            drawPath(fill, lineColor.copy(alpha = 0.12f))
            for (index in 1 until visiblePoints.size) {
                drawLine(
                    lineColor,
                    visiblePoints[index - 1],
                    visiblePoints[index],
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
            }
        }
        visiblePoints.forEach { point ->
            drawCircle(lineColor, radius = 7f, center = point)
            drawCircle(Color.White, radius = 3f, center = point)
        }
    }
}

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
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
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
                            MiniLineChart(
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
                Text("Objętość treningów", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.volumes.isEmpty()) {
                            Text(
                                "Brak danych. Zapisz trening, żeby zobaczyć wykres.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            MiniLineChart(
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
fun Home() {
    val nav = rememberNavController()
    val reducedMotion = rememberReducedMotion()
    NavHost(
        nav,
        startDestination = "today",
        modifier = Modifier.fillMaxSize(),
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
                onChangePassword = { nav.navigate("password") },
                onHistory = { nav.navigate("history") },
                onRanking = { nav.navigate("ranking") },
                onAchievements = { nav.navigate("achievements") },
                onProgress = { nav.navigate("progress") },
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

