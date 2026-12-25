package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer

/**
 * Design system 2.0 (:shared): One UI x M3 Expressive, nazwy tokenów
 * wspólne z webem (`--ss-*`), wartości mobilne własne (czerwień +
 * Roboto). Motyw jasny/ciemny/systemowy: [SlavTheme]/[ThemeMode].
 */
object SsTokens {
    /** Wspólne nazwy tokenów Compose <-> CSS custom properties weba. */
    val names: Map<String, String> = linkedMapOf(
        "colorPrimary" to "--ss-color-primary",
        "colorOnPrimary" to "--ss-color-on-primary",
        "colorBackground" to "--ss-color-background",
        "colorSurface" to "--ss-color-surface",
        "colorSurfaceVariant" to "--ss-color-surface-variant",
        "colorOnSurface" to "--ss-color-on-surface",
        "colorOnSurfaceVariant" to "--ss-color-on-surface-variant",
        "colorOutline" to "--ss-color-outline",
        "colorSuccess" to "--ss-color-success",
        "colorWarning" to "--ss-color-warning",
        "colorError" to "--ss-color-error",
        "radiusCard" to "--ss-radius-card",
        "radiusCardLarge" to "--ss-radius-card-large",
        "radiusSheet" to "--ss-radius-sheet",
        "radiusPill" to "--ss-radius-pill",
        "spaceScreen" to "--ss-space-screen",
        "spaceCard" to "--ss-space-card",
        "spaceSection" to "--ss-space-section",
        "motionFast" to "--ss-motion-fast",
        "motionMedium" to "--ss-motion-medium",
        "motionSlow" to "--ss-motion-slow",
    )

    val radiusCard: Dp = SlavTokens.CardRadius
    val radiusCardLarge: Dp = SlavTokens.CardRadiusLarge
    val radiusSheet: Dp = SlavTokens.SheetRadius
    val spaceScreen: Dp = SlavTokens.ScreenPadding
    val spaceCard: Dp = SlavTokens.CardPadding
    val spaceSection: Dp = SlavTokens.SectionSpacing
    val minTouchTarget: Dp = 48.dp
    const val motionFastMs: Int = SLAV_MOTION_FAST_MS
    const val motionMediumMs: Int = SLAV_MOTION_MEDIUM_MS
    const val motionSlowMs: Int = SLAV_MOTION_SLOW_MS
}

/** Dynamiczna czcionka: nagłówki rosną wolniej niż treść (bez ucinania). */
object SsTypeScale {
    fun headline(baseSp: Float, fontScale: Float): Float =
        baseSp * (1f + (fontScale.coerceIn(0.85f, 2f) - 1f) * 0.55f)

    fun body(baseSp: Float, fontScale: Float): Float =
        baseSp * fontScale.coerceIn(0.85f, 2f)

    fun isLarge(fontScale: Float): Boolean = fontScale >= 1.3f
}

/** Rozmiar nagłówka z bieżącą skalą czcionki systemu. */
@Composable
fun ssHeadlineSize(baseSp: Float = 24f): TextUnit =
    SsTypeScale.headline(baseSp, LocalDensity.current.fontScale).sp

/** Normalizacja wyszukiwania: małe litery, polskie ogonki zdjęte. */
fun ssNormalizeSearch(value: String): String {
    val mapped = value.lowercase()
        .replace('ł', 'l')
        .replace('đ', 'd')
    return Normalizer.normalize(mapped, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .trim()
}

/** Czy [text] pasuje do zapytania (bez ogonków, wszystkie słowa). */
fun ssMatchesSearch(query: String, text: String): Boolean {
    val normalizedQuery = ssNormalizeSearch(query)
    if (normalizedQuery.isEmpty()) return true
    val haystack = ssNormalizeSearch(text)
    return normalizedQuery.split(Regex("\\s+")).all { it in haystack }
}

/** Wyszukiwarka 2.0: jeden styl, czyszczenie jednym dotknięciem. */
@Composable
fun SsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Wyczyść wyszukiwanie")
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = SsTokens.minTouchTarget),
    )
}

/** Pusty stan 2.0 (jedna akcja) — alias wspólnego komponentu. */
@Composable
fun SsEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) = MinimalEmptyState(icon, title, body, actionLabel, onAction)

/** Szkielet ładowania: miękki shimmer, przy reduced-motion statyczny. */
@Composable
fun SsSkeleton(modifier: Modifier = Modifier, height: Dp = 18.dp) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val reduced = rememberReducedMotion()
    val brush = if (reduced) {
        Brush.linearGradient(listOf(base, base))
    } else {
        val transition = rememberInfiniteTransition(label = "ssSkeleton")
        val shift by transition.animateFloat(
            initialValue = -400f,
            targetValue = 800f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ssSkeletonShift",
        )
        Brush.linearGradient(
            colors = listOf(base, base.copy(alpha = 0.45f), base),
            start = Offset(shift, 0f),
            end = Offset(shift + 400f, 0f),
        )
    }
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(brush)
            .semantics { contentDescription = "Ładowanie" },
    )
}

/** Karta-szkielet listy (tytuł + dwie linie) na czas ładowania. */
@Composable
fun SsSkeletonCard(modifier: Modifier = Modifier) {
    GlassAccentCard(modifier = modifier) {
        SsSkeleton(Modifier.fillMaxWidth(0.55f), height = 20.dp)
        SsSkeleton(Modifier.fillMaxWidth(), height = 14.dp)
        SsSkeleton(Modifier.fillMaxWidth(0.75f), height = 14.dp)
    }
}

/** Szybka akcja długiego przytrzymania (propozycja 14). */
data class SsQuickAction(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Długie przytrzymanie = szybkie akcje: menu kontekstowe z haptyką.
 * Zwykłe kliknięcie działa jak dotąd; menu jest dodatkiem, więc
 * funkcja nigdy nie zależy wyłącznie od gestu (dostępność).
 * Flaga `quick_actions=false` zostawia samo kliknięcie.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SsQuickActionsBox(
    actions: List<SsQuickAction>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val enabled = LocalFeatureFlags.current.quickActions && actions.isNotEmpty()
    Box(modifier) {
        Box(
            Modifier.combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = if (enabled) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        open = true
                    }
                } else {
                    null
                },
            ),
        ) { content() }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        ) {
            actions.forEach { action ->
                val actionIcon = action.icon
                DropdownMenuItem(
                    text = {
                        Text(
                            action.label,
                            color = if (action.destructive) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    leadingIcon = if (actionIcon != null) {
                        { Icon(actionIcon, contentDescription = null, modifier = Modifier.size(20.dp)) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        action.onClick()
                    },
                )
            }
        }
    }
}

/** Krok onboardingu pierwszego uruchomienia. */
data class SsOnboardingStep(val title: String, val body: String)

/** Domyślne kroki: zawodnik i trener mają własny zestaw. */
fun ssOnboardingSteps(trainerApp: Boolean): List<SsOnboardingStep> =
    if (trainerApp) {
        listOf(
            SsOnboardingStep(
                "Dzień pod kontrolą",
                "Na ekranie Dzień oznaczasz obecność, przypisujesz plany i widzisz, kto już raportował trening.",
            ),
            SsOnboardingStep(
                "Plany i programy",
                "Szablony tygodni i programy 1–12 tygodni układają obciążenia w procentach rekordu albo kilogramach.",
            ),
            SsOnboardingStep(
                "Zawody bez chaosu",
                "Widoczność zawodów, wyjazd T-7..T-1, ważenia 14/7/1 i plan startu w jednym miejscu.",
            ),
        )
    } else {
        listOf(
            SsOnboardingStep(
                "Plan na dziś",
                "Trening dnia jest zawsze pierwszy. Plan na jutro odblokowuje się wieczorem, chyba że trener ustawi inaczej.",
            ),
            SsOnboardingStep(
                "Raportuj serie",
                "Wpisz ciężar i powtórzenia, zaznacz pominięcia — trener widzi raport od razu, także po synchronizacji offline.",
            ),
            SsOnboardingStep(
                "Rekordy i zawody",
                "Zgłaszaj rekordy do akceptacji trenera i pilnuj ważenia oraz godziny wyjazdu na zawody.",
            ),
        )
    }

/** Zapis ukończenia onboardingu per aplikacja/urządzenie. */
object SsOnboardingStore {
    private const val PREFS = "slavsztanga_onboarding"

    fun isDone(context: Context, trainerApp: Boolean): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(key(trainerApp), false)

    fun markDone(context: Context, trainerApp: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(key(trainerApp), true).apply()
    }

    private fun key(trainerApp: Boolean): String =
        if (trainerApp) "trener_done" else "zawodnik_done"
}

/** Onboarding w arkuszu: pomiń / dalej / gotowe, kropki postępu. */
@Composable
fun SsOnboardingSheet(
    trainerApp: Boolean,
    onDone: () -> Unit,
) {
    val steps = remember(trainerApp) { ssOnboardingSteps(trainerApp) }
    var index by remember { mutableStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    MinimalSheet(title = "Witaj w SlavSztandze", onDismiss = onDone) {
        Text(
            step.title,
            fontWeight = FontWeight.ExtraBold,
            fontSize = ssHeadlineSize(22f),
        )
        Text(
            step.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.indices.forEach { dot ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (dot == index) 10.dp else 7.dp)
                        .clip(CircleShape)
                        .background(
                            if (dot == index) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onDone,
                shape = Pill,
                modifier = Modifier.weight(1f).heightIn(min = SsTokens.minTouchTarget),
            ) { Text("Pomiń") }
            Button(
                onClick = {
                    if (index >= steps.lastIndex) onDone() else index += 1
                },
                shape = Pill,
                modifier = Modifier.weight(1f).heightIn(min = SsTokens.minTouchTarget),
            ) {
                Text(
                    if (index >= steps.lastIndex) "Zaczynamy" else "Dalej",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Jedna próba w trybie zawodów (bez talerzy — tylko ciężar i status). */
data class SsCompetitionAttempt(
    val liftLabel: String,
    val attemptNo: Int,
    val weightKg: Double,
    val declared: Boolean = false,
)

/** Tryb zawodów bez talerzy: duże ciężary prób, zero grafiki talerzy. */
@Composable
fun SsCompetitionMode(
    attempts: List<SsCompetitionAttempt>,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (attempts.isEmpty()) {
            Text(
                "Brak zapisanych prób na te zawody.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            return@Column
        }
        attempts.groupBy { it.liftLabel }.forEach { (lift, rows) ->
            Text(lift, fontWeight = FontWeight.ExtraBold, fontSize = ssHeadlineSize(18f))
            rows.sortedBy { it.attemptNo }.forEach { attempt ->
                Surface(
                    shape = RoundedCornerShape(SsTokens.radiusCard),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Próba ${attempt.attemptNo}" +
                                    if (attempt.declared) " · deklarowana" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "${stage2KgLabel(attempt.weightKg)} kg",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = ssHeadlineSize(30f),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (attempt.declared) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Próba deklarowana",
                                tint = successColor(),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(8.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Tryb zawodów: same próby, bez talerzy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

/** Kolor tokenu --ss-color-success w bieżącym motywie aplikacji. */
@Composable
fun ssSuccessColor(): Color = successColor()
