package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    private val storedStyleState = MutableStateFlow(
        prefs.getString(STYLE_KEY, null)?.let { raw ->
            UiStyle.entries.firstOrNull { it.storageValue == raw }
        },
    )
    private val styleState = MutableStateFlow(storedStyleState.value ?: UiStyle.STANDARD)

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

    /**
     * Wybór stylu użytkownika albo null, gdy jeszcze nie wybrał —
     * wtedy domyślny styl może narzucić flaga glass_default.
     */
    val storedStyle = storedStyleState.asStateFlow()

    fun setStyle(style: UiStyle) {
        prefs.edit().putString(STYLE_KEY, style.storageValue).commit()
        styleState.value = style
        storedStyleState.value = style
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

/** Bieżący styl interfejsu (Standardowy domyślnie, Glass tylko z ustawień). */
val LocalUiStyle = staticCompositionLocalOf { UiStyle.STANDARD }

/** Czy aktywny jest testowy Glass UI — do warunkowych tokenów komponentów. */
@Composable
fun isGlassStyle(): Boolean = LocalUiStyle.current == UiStyle.GLASS

/**
 * Cień karty: w Glass UI wyraźna elewacja unosi półprzezroczystą kartę nad
 * gradientem, w Standardowym zostaje dotychczasowa wartość [standard].
 */
@Composable
fun glassCardElevation(standard: Dp = 0.dp): Dp = if (isGlassStyle()) 10.dp else standard

/**
 * Kolor kontenera pasków (górny/dolny): w Glass UI półprzezroczysty, ale
 * gęstszy niż karty, żeby tytuł i etykiety zakładek zostały czytelne nad
 * gradientem; w Standardowym zwykła powierzchnia.
 */
@Composable
fun glassBarContainerColor(): Color {
    val surface = MaterialTheme.colorScheme.surface
    return if (isGlassStyle()) {
        surface.copy(alpha = if (LocalSlavDarkTheme.current) 0.58f else 0.70f)
    } else {
        surface
    }
}

/**
 * Świetlna krawędź paska w Glass UI: jasna linia z akcentem na granicy
 * paska i treści ([top] = krawędź górna dolnego paska, inaczej dolna
 * krawędź nagłówka). W Standardowym bez efektu.
 */
@Composable
fun Modifier.glassBarEdge(top: Boolean): Modifier {
    if (!isGlassStyle()) return this
    val dark = LocalSlavDarkTheme.current
    val accent = MaterialTheme.colorScheme.primary
    val edge = Brush.horizontalGradient(
        listOf(
            accent.copy(alpha = if (dark) 0.55f else 0.45f),
            Color.White.copy(alpha = if (dark) 0.50f else 0.90f),
            accent.copy(alpha = if (dark) 0.55f else 0.45f),
        ),
    )
    return drawBehind {
        val y = if (top) 0.5.dp.toPx() else size.height - 0.5.dp.toPx()
        drawLine(edge, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}

/**
 * Obramowanie karty w Glass UI: świetlny gradient (jasna góra, cichszy
 * dół) zamiast płaskiej linii. Zwraca null w Standardowym — wtedy
 * komponent używa swojego dotychczasowego obramowania.
 */
@Composable
fun glassCardBorder(): BorderStroke? {
    if (!isGlassStyle()) return null
    val dark = LocalSlavDarkTheme.current
    return BorderStroke(
        1.dp,
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.55f else 0.95f),
                Color.White.copy(alpha = if (dark) 0.16f else 0.45f),
            ),
        ),
    )
}

// ---------------------------------------------------------------------------
// Schematy Material 3 — komplet ról, żeby arkusze, dialogi, menu i pola
// nie dziedziczyły domyślnych fioletowych odcieni baseline.
// ---------------------------------------------------------------------------
