package pl.cksslavia.slavsztanga.ui

import android.app.Activity
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

// ---------------------------------------------------------------------------
// Design system 2.0 (wspólny dla aplikacji zawodnika i trenera).
// Akcent mobilny to czerwień Slavii; limonka należy wyłącznie do weba.
// ---------------------------------------------------------------------------

/** Tokeny wyglądu 2.0: kolory marki/statusów, promienie i ruch. */
object SlavTokens {
    val BrandRed = Color(0xFFD32F2F)
    val BrandRedBright = Color(0xFFFF4B3E)
    val BrandRedDeep = Color(0xFF9E1B1B)
    val DarkBackground = Color(0xFF0B0F14)
    val DarkSecondaryText = Color(0xFF9AA7B4)
    val Warning = Color(0xFFFFB224)
    val Success = Color(0xFF2DD4BF)
    val EventCompetition = Color(0xFFFF4B3E)
    val EventCamp = Color(0xFFA78BFA)
    val EventMedical = Color(0xFF4DA3FF)

    val CardRadius = 20.dp
    val CardRadiusLarge = 26.dp
    val SheetRadius = 30.dp
    val ScreenPadding = 16.dp
    val CardPadding = 16.dp
    val SectionSpacing = 14.dp
}

/** Krzywa ruchu 2.0: cubic-bezier(.22, 1, .36, 1). */
val SlavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

const val SLAV_MOTION_FAST_MS = 250
const val SLAV_MOTION_MEDIUM_MS = 350
const val SLAV_MOTION_SLOW_MS = 450

val Pill = RoundedCornerShape(50)

// ---------------------------------------------------------------------------
// Wybór motywu: logika czysta (testowalna) + zapis wyboru.
// ---------------------------------------------------------------------------

/** Motyw wybrany przez użytkownika; SYSTEM podąża za ustawieniem telefonu. */
enum class ThemeMode(val storageValue: String, val label: String) {
    DARK("dark", "Ciemny"),
    LIGHT("light", "Jasny"),
    SYSTEM("system", "Systemowy");

    companion object {
        /** Odczyt zapisanego wyboru; brak/nieznana wartość = brak wyboru. */
        fun fromStorage(value: String?): ThemeMode? =
            entries.firstOrNull { it.storageValue == value }
    }
}

/** Czy przy danym wyborze i motywie systemowym pokazać wersję ciemną. */
fun resolveDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> systemDark
}

/**
 * Motyw przy pierwszym uruchomieniu (brak zapisanego wyboru):
 * trener startuje ciemny, zawodnik podąża za systemem.
 */
fun defaultThemeMode(trainerApp: Boolean): ThemeMode =
    if (trainerApp) ThemeMode.DARK else ThemeMode.SYSTEM

/**
 * Akcent aplikacji wybierany w profilu/ustawieniach (propozycja 1):
 * czerwień Slavii (domyślna), limonka albo niebieski. Tokeny osobno dla
 * jasnego i ciemnego motywu, z kontrastem tekstu na akcencie.
 */
enum class AccentColor(
    val storageValue: String,
    val label: String,
    val swatch: Color,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val lightInversePrimary: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
    val darkInversePrimary: Color,
) {
    RED(
        "czerwien", "Czerwień", Color(0xFFD32F2F),
        Color(0xFFD32F2F), Color(0xFFFFFFFF), Color(0xFFFFDAD6), Color(0xFF5F1410), Color(0xFFFF8A7A),
        Color(0xFFFF4B3E), Color(0xFFFFFFFF), Color(0xFF5A1A12), Color(0xFFFFD9D2), Color(0xFFC62828),
    ),
    LIME(
        "limonka", "Limonka", Color(0xFF84CC16),
        Color(0xFF4D7C0F), Color(0xFFFFFFFF), Color(0xFFECFCCB), Color(0xFF365314), Color(0xFFBEF264),
        Color(0xFFD4F542), Color(0xFF263500), Color(0xFF3F6212), Color(0xFFECFCCB), Color(0xFF4D7C0F),
    ),
    BLUE(
        "niebieski", "Niebieski", Color(0xFF2196F3),
        Color(0xFF1565C0), Color(0xFFFFFFFF), Color(0xFFDCEBFD), Color(0xFF0B3556), Color(0xFF90CAF9),
        Color(0xFF4DA3FF), Color(0xFF06263F), Color(0xFF14456E), Color(0xFFD6E9FF), Color(0xFF1565C0),
    );

    companion object {
        /** Odczyt zapisanego akcentu; brak/nieznana wartość = czerwień. */
        fun fromStorage(value: String?): AccentColor =
            entries.firstOrNull { it.storageValue == value } ?: RED
    }
}

/**
 * Styl interfejsu: standardowy 2.0 albo testowy Glass UI (projekt
 * z przestrzeni SlavSztanga Glass UI, 19.12.2026) — półprzezroczyste
 * powierzchnie na gradiencie w kolorze akcentu, jaśniejsze obramowania.
 * Wybierany w ustawieniach wyglądu obok akcentu, per urządzenie.
 */
enum class UiStyle(val storageValue: String, val label: String) {
    STANDARD("standard", "Standardowy"),
    GLASS("glass", "Glass UI (test)");

    companion object {
        fun fromStorage(value: String?): UiStyle =
            entries.firstOrNull { it.storageValue == value } ?: STANDARD
    }
}

/**
 * Zapisany wybór motywu. Osobny plik preferencji niż sesja, żeby
 * wylogowanie (SessionStore.clear) nie kasowało wyglądu.
 */
@Singleton
class ThemeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("slavsztanga_wyglad", Context.MODE_PRIVATE)
    private val storedState = MutableStateFlow(ThemeMode.fromStorage(prefs.getString(KEY, null)))
    private val accentState = MutableStateFlow(AccentColor.fromStorage(prefs.getString(ACCENT_KEY, null)))
    private val styleState = MutableStateFlow(UiStyle.fromStorage(prefs.getString(STYLE_KEY, null)))

    /** Zapisany wybór albo null, gdy użytkownik jeszcze nic nie wybrał. */
    val storedMode = storedState.asStateFlow()

    fun setMode(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.storageValue).commit()
        storedState.value = mode
    }

    /** Zapisany akcent (domyślnie czerwień); zapis per urządzenie. */
    val accent = accentState.asStateFlow()

    fun setAccent(accent: AccentColor) {
        prefs.edit().putString(ACCENT_KEY, accent.storageValue).commit()
        accentState.value = accent
    }

    /** Zapisany styl interfejsu (domyślnie standardowy). */
    val style = styleState.asStateFlow()

    fun setStyle(style: UiStyle) {
        prefs.edit().putString(STYLE_KEY, style.storageValue).commit()
        styleState.value = style
    }

    private companion object {
        const val KEY = "motyw"
        const val ACCENT_KEY = "akcent"
        const val STYLE_KEY = "styl"
    }
}

/** Bieżący motyw i zmiana wyboru — dostępne w całej aplikacji pod SlavTheme. */
data class ThemeController(
    val mode: ThemeMode,
    val onSelect: (ThemeMode) -> Unit,
    val accent: AccentColor = AccentColor.RED,
    val onAccentSelect: (AccentColor) -> Unit = {},
    val style: UiStyle = UiStyle.STANDARD,
    val onStyleSelect: (UiStyle) -> Unit = {},
)

val LocalThemeController = staticCompositionLocalOf<ThemeController?> { null }

/** Czy aplikacja pokazuje teraz ciemny motyw (niezależnie od systemu). */
val LocalSlavDarkTheme = compositionLocalOf { false }

// ---------------------------------------------------------------------------
// Schematy Material 3 — komplet ról, żeby arkusze, dialogi, menu i pola
// nie dziedziczyły domyślnych fioletowych odcieni baseline.
// ---------------------------------------------------------------------------

fun slavLightScheme(accent: AccentColor = AccentColor.RED) = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = accent.lightOnPrimary,
    primaryContainer = accent.lightContainer,
    onPrimaryContainer = accent.lightOnContainer,
    secondary = Color(0xFF475467),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E9EF),
    onSecondaryContainer = Color(0xFF24303D),
    tertiary = Color(0xFF0D7A6F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC7F0E8),
    onTertiaryContainer = Color(0xFF063B35),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5F1410),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF475467),
    outline = Color(0xFFD9DEE6),
    outlineVariant = Color(0xFFE3E8EE),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF1D2939),
    inverseOnSurface = Color(0xFFF2F4F7),
    inversePrimary = accent.lightInversePrimary,
    surfaceDim = Color(0xFFE8EBEF),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4F7),
    surfaceContainer = Color(0xFFECEFF3),
    surfaceContainerHigh = Color(0xFFE6EAF0),
    surfaceContainerHighest = Color(0xFFDFE5EB),
)

fun slavDarkScheme(accent: AccentColor = AccentColor.RED) = darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = accent.darkOnPrimary,
    primaryContainer = accent.darkContainer,
    onPrimaryContainer = accent.darkOnContainer,
    secondary = SlavTokens.DarkSecondaryText,
    onSecondary = SlavTokens.DarkBackground,
    secondaryContainer = Color(0xFF24303D),
    onSecondaryContainer = Color(0xFFD7E0E8),
    tertiary = SlavTokens.Success,
    onTertiary = Color(0xFF04211C),
    tertiaryContainer = Color(0xFF0B3D36),
    onTertiaryContainer = Color(0xFF99E9DC),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF5F1410),
    errorContainer = Color(0xFF6E1B16),
    onErrorContainer = Color(0xFFFFDAD4),
    background = SlavTokens.DarkBackground,
    onBackground = Color(0xFFF2F5F8),
    surface = Color(0xFF121A23),
    onSurface = Color(0xFFF2F5F8),
    surfaceVariant = Color(0xFF1C2733),
    onSurfaceVariant = SlavTokens.DarkSecondaryText,
    outline = Color(0xFF3A4A59),
    outlineVariant = Color(0xFF22303D),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE8EEF3),
    inverseOnSurface = Color(0xFF14202B),
    inversePrimary = accent.darkInversePrimary,
    surfaceDim = SlavTokens.DarkBackground,
    surfaceBright = Color(0xFF24313F),
    surfaceContainerLowest = Color(0xFF070B0F),
    surfaceContainerLow = Color(0xFF0F161F),
    surfaceContainer = Color(0xFF141E28),
    surfaceContainerHigh = Color(0xFF1A2531),
    surfaceContainerHighest = Color(0xFF212F3D),
)

// ---------------------------------------------------------------------------
// Kolory semantyczne zależne od motywu APLIKACJI (nie systemu) — np. trener
// ciemny na jasnym telefonie ma jasne statusy na ciemnym tle.
// ---------------------------------------------------------------------------

/** Sukces/forma: turkus 2.0 w ciemnym, ciemniejszy odcień w jasnym. */
@Composable
fun successColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.Success else Color(0xFF0D7A6F)

/** Tekst/ikona na tle successColor(). */
@Composable
fun onSuccessColor(): Color =
    if (LocalSlavDarkTheme.current) Color(0xFF04211C) else Color(0xFFFFFFFF)

/** Ostrzeżenie (spóźnienie, brak planu): bursztyn 2.0 / ciemny bursztyn. */
@Composable
fun warningColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.Warning else Color(0xFF9A6200)

/** Informacja (usprawiedliwiony, pytanie, badania): błękit 2.0 / ciemniejszy. */
@Composable
fun infoColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.EventMedical else Color(0xFF1565C0)

/** Fiolet zgrupowania/ogłoszenia: token 2.0 / ciemniejszy w jasnym. */
@Composable
fun campColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.EventCamp else Color(0xFF6D4AC8)

// ---------------------------------------------------------------------------
// Motyw aplikacji + przełącznik.
// ---------------------------------------------------------------------------

/**
 * Motyw SlavSztangi 2.0. [mode] to bieżący wybór (zapisany albo domyślny
 * dla aplikacji), [onModeChange] zapisuje nowy wybór — zmiana działa od
 * razu, bez restartu. Paski systemowe dopasowują się do motywu.
 */
@Composable
fun SlavTheme(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    accent: AccentColor = AccentColor.RED,
    onAccentChange: (AccentColor) -> Unit = {},
    style: UiStyle = UiStyle.STANDARD,
    onStyleChange: (UiStyle) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dark = resolveDarkTheme(mode, isSystemInDarkTheme())
    val baseScheme = if (dark) slavDarkScheme(accent) else slavLightScheme(accent)
    // Glass UI (test): powierzchnie półprzezroczyste, jaśniejsze obramowania,
    // tło gradientowe w kolorze akcentu pod treścią.
    val scheme = if (style == UiStyle.GLASS) {
        baseScheme.copy(
            surface = baseScheme.surface.copy(alpha = if (dark) 0.55f else 0.62f),
            surfaceVariant = baseScheme.surfaceVariant.copy(alpha = if (dark) 0.45f else 0.55f),
            surfaceContainer = baseScheme.surfaceContainer.copy(alpha = 0.6f),
            surfaceContainerHigh = baseScheme.surfaceContainerHigh.copy(alpha = 0.7f),
            outline = baseScheme.outline.copy(alpha = 0.85f),
            outlineVariant = baseScheme.outlineVariant.copy(alpha = 0.7f),
        )
    } else {
        baseScheme
    }

    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = scheme.background.toArgb()
        window.navigationBarColor = scheme.background.toArgb()
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    CompositionLocalProvider(
        LocalSlavDarkTheme provides dark,
        LocalThemeController provides ThemeController(mode, onModeChange, accent, onAccentChange, style, onStyleChange),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp),
                titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp),
                titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp),
                bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
                bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
                labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp),
            ),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(10.dp),
                small = RoundedCornerShape(14.dp),
                medium = RoundedCornerShape(SlavTokens.CardRadius),
                large = RoundedCornerShape(SlavTokens.CardRadiusLarge),
                extraLarge = RoundedCornerShape(SlavTokens.SheetRadius),
            ),
        ) {
            // Surface ustawia tło i LocalContentColor z motywu — bez tego gołe
            // Texty dziedziczą czerń i znikają w ciemnym motywie.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (style == UiStyle.GLASS) {
                            Brush.verticalGradient(
                                listOf(
                                    accent.swatch.copy(alpha = if (dark) 0.38f else 0.22f),
                                    baseScheme.background,
                                    accent.swatch.copy(alpha = if (dark) 0.18f else 0.10f),
                                ),
                            )
                        } else {
                            Brush.verticalGradient(listOf(baseScheme.background, baseScheme.background))
                        },
                    ),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    content = content,
                )
            }
        }
    }
}

private data class ThemeOption(val mode: ThemeMode, val icon: ImageVector)

private val THEME_OPTIONS = listOf(
    ThemeOption(ThemeMode.DARK, Icons.Filled.DarkMode),
    ThemeOption(ThemeMode.LIGHT, Icons.Filled.LightMode),
    ThemeOption(ThemeMode.SYSTEM, Icons.Filled.SettingsBrightness),
)

/**
 * Przełącznik motywu Ciemny/Jasny/Systemowy (wspólny dla obu aplikacji).
 * Zmiana działa od razu i zapisuje się przez ThemeController ze SlavTheme.
 */
@Composable
fun ThemeModeSelector(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(Pill)
            .background(colors.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        THEME_OPTIONS.forEach { option ->
            val selected = controller?.mode == option.mode
            val container by animateColorAsState(
                targetValue = if (selected) colors.primaryContainer else Color.Transparent,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "themeOptionContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "themeOptionContent",
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(Pill)
                    .background(container)
                    .selectable(selected = selected, role = Role.RadioButton) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller?.onSelect(option.mode)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(option.icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
                    Text(
                        option.mode.label,
                        color = content,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Wybór akcentu aplikacji: Czerwień / Limonka / Niebieski (wspólny dla
 * obu aplikacji). Zmiana działa od razu i zapisuje się przez
 * ThemeController ze SlavTheme (per urządzenie).
 */
@Composable
fun AccentSelector(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AccentColor.entries.forEach { accent ->
            val selected = controller?.accent == accent
            val container by animateColorAsState(
                targetValue = if (selected) colors.primaryContainer else colors.surfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "accentOptionContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "accentOptionContent",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(container)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) accent.swatch else colors.outline.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .selectable(selected = selected, role = Role.RadioButton) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller?.onAccentSelect(accent)
                        }
                    }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    accent.label,
                    color = content,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Wybór stylu interfejsu: Standardowy / Glass UI (test), wspólny dla obu
 * aplikacji, w ustawieniach wyglądu obok akcentu. Zmiana działa od razu.
 */
@Composable
fun StyleSelector(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        UiStyle.entries.forEach { style ->
            val selected = controller?.style == style
            val container by animateColorAsState(
                targetValue = if (selected) colors.primaryContainer else colors.surfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "styleOptionContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "styleOptionContent",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(container)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) colors.primary else colors.outline.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .selectable(selected = selected, role = Role.RadioButton) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller?.onStyleSelect(style)
                        }
                    }
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    style.label,
                    color = content,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
                Text(
                    if (style == UiStyle.GLASS) {
                        "Półprzezroczyste karty na gradiencie"
                    } else {
                        "Wygląd 2.0"
                    },
                    color = content.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    maxLines = 2,
                )
            }
        }
    }
}
