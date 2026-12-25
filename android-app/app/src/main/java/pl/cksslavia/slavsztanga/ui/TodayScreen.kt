package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.delay
import pl.cksslavia.slavsztanga.data.PrCandidate
import pl.cksslavia.slavsztanga.ui.OfflineBanner
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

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
internal fun PrCandidates(model: TodayViewModel) {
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
    onHistory: () -> Unit = onProfile,
    onPlates: () -> Unit = onProfile,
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
                modifier = Modifier.glassBarEdge(top = false),
                title = { Text("SlavSztanga", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp) },
                actions = {
                    NotificationBell(onClick = onInbox, audience = "athlete")
                    IconButton(onClick = { model.refresh() }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Odśwież")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = glassBarContainerColor(),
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
            OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt, athlete = true)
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
            // Plan zawsze pierwszy — program dopiero po planie.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onHistory, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Historia", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(onClick = onAttendance, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Obecność", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(onClick = onPlates, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Talerze", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            SectionTitle("Trening jednodniowy · dziś", "Plan na dziś jest pierwszy — loguj serie prosto z listy")
            TodayPlanSection(model, inboxModel, warsawNow) { openExercise = it }
            model.myProgram?.let { program -> MyProgramCard(program) }
            // Jutro tylko przy planie na dziś — przy braku zajęć jutro jest
            // częścią karty stanu dnia powyżej (bez duplikatu komunikatu).
            if (model.state is TodayState.Ready) {
            SectionTitle("Trening jednodniowy · jutro")
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                shadowElevation = glassCardElevation(),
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
            AthleteTrainingScheduleCard(model.trainingSchedule)
            // Minimalizm: jeden główny przycisk Trenuj na ekranie,
            // skróty i kontakt z trenerem w arkuszu „Więcej na dziś".
            val flags = LocalFeatureFlags.current
            var moreSheet by remember { mutableStateOf(false) }
            val closeMore = { moreSheet = false }
            val shortcuts: @Composable () -> Unit = {
            // Skróty informacyjne (nie duplikują dolnej nawigacji)
            SectionTitle("Na skróty")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    Icons.Filled.EmojiEvents, "Najbliższe zawody",
                    model.nextEventLabel ?: "Brak zaplanowanych",
                    Modifier.weight(1f), { closeMore(); onEvents() },
                )
                ShortcutCard(
                    Icons.Filled.EventAvailable, "Seria obecności",
                    if (model.streak > 0) "${model.streak} treningów z rzędu" else "Zacznij serię na treningu",
                    Modifier.weight(1f), { closeMore(); onAttendance() },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    Icons.Filled.FitnessCenter, "Moje rekordy",
                    model.recordsLabel ?: "Rwanie, podrzut i dwubój",
                    Modifier.weight(1f), { closeMore(); onRecords() },
                )
                ShortcutCard(
                    Icons.Filled.Leaderboard, "Osiągnięcia",
                    "Medale i najbliższe cele",
                    Modifier.weight(1f), { closeMore(); onAchievements() },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShortcutCard(
                    Icons.Filled.History, "Ostatni trening",
                    model.lastLogLabel ?: "Brak wpisów w dzienniku",
                    Modifier.weight(1f), { closeMore(); onHistory() },
                )
            }
            CoachContactCard()
            }
            if (flags.newLook && flags.modals) {
                OutlinedButton(
                    onClick = { moreSheet = true },
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Więcej na dziś", fontWeight = FontWeight.Bold) }
                if (moreSheet) {
                    MinimalSheet(title = "Więcej na dziś", onDismiss = { moreSheet = false }) {
                        shortcuts()
                    }
                }
            } else {
                shortcuts()
            }
            Spacer(Modifier.height(8.dp))
            }
            }
            }
        }
        }
    }
}
