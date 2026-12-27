package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
// Design system premium (wspólny dla aplikacji zawodnika i trenera):
// Material 3 Expressive x One UI — jeden styl, bez wariantów. Duże, miękkie
// kształty, warstwy tonalne zamiast ciężkich cieni, spokojny rytm 4 dp,
// cele dotykowe min. 48 dp i treść bez upychania.
// Akcent mobilny to czerwień Slavii; limonka należy wyłącznie do weba.
// ---------------------------------------------------------------------------

/** Tokeny wyglądu premium: kolory marki/statusów, promienie, odstępy i ruch. */
object SlavTokens {
    val BrandRed = Color(0xFFD92323)
    val BrandRedBright = Color(0xFFFF4B3E)
    val BrandRedDeep = Color(0xFF9E1B1B)
    val DarkBackground = Color(0xFF0B0F14)
    val DarkSecondaryText = Color(0xFFA7B3C2)
    val Warning = Color(0xFFFFB224)
    val Success = Color(0xFF2DD4BF)
    val EventCompetition = Color(0xFFFF4B3E)
    val EventCamp = Color(0xFFA78BFA)
    val EventMedical = Color(0xFF4DA3FF)

    // Kształty: karta 24, duża karta/hero 28, arkusz 28, kontrolka 16.
    val CardRadius = 24.dp
    val CardRadiusLarge = 28.dp
    val SheetRadius = 28.dp
    val ControlRadius = 16.dp
    val ChipRadius = 12.dp

    // Rytm 4 dp; ekran oddycha (20), karta ma zapas (20), sekcje 16.
    val ScreenPadding = 20.dp
    val CardPadding = 20.dp
    val SectionSpacing = 16.dp
    val ItemSpacing = 12.dp
    val TightSpacing = 8.dp

    /** Minimalny cel dotykowy (Material / WCAG) dla każdej kontrolki. */
    val MinTouchTarget = 48.dp

    /** Delikatna elewacja karty premium — warstwę robi kolor, nie cień. */
    val CardElevation = 1.dp
    val BarElevation = 2.dp
}

/** Krzywa ruchu: cubic-bezier(.22, 1, .36, 1) — szybki start, miękki finisz. */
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
 * Akcent aplikacji wybierany w profilu/ustawieniach:
 * czerwień Slavii (domyślna), limonka albo niebieski. Tokeny osobno dla
 * jasnego i ciemnego motywu; w ciemnym akcent jest jaśniejszym tonem
 * z ciemnym tekstem na nim (kontrast WCAG AA), w jasnym pełnym kolorem
 * z białym tekstem.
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
        "czerwien", "Czerwień", Color(0xFFD92323),
        Color(0xFFD92323), Color(0xFFFFFFFF), Color(0xFFFFDAD6), Color(0xFF5F1410), Color(0xFFFF8A7A),
        Color(0xFFFF7A6B), Color(0xFF4A100A), Color(0xFF6E1F16), Color(0xFFFFD9D2), Color(0xFFC62828),
    ),
    LIME(
        "limonka", "Limonka", Color(0xFF84CC16),
        Color(0xFF4D7C0F), Color(0xFFFFFFFF), Color(0xFFECFCCB), Color(0xFF365314), Color(0xFFBEF264),
        Color(0xFFD4F542), Color(0xFF263500), Color(0xFF3F6212), Color(0xFFECFCCB), Color(0xFF4D7C0F),
    ),
    BLUE(
        "niebieski", "Niebieski", Color(0xFF2196F3),
        Color(0xFF1565C0), Color(0xFFFFFFFF), Color(0xFFDCEBFD), Color(0xFF0B3556), Color(0xFF90CAF9),
        Color(0xFF7FB8FF), Color(0xFF06263F), Color(0xFF14456E), Color(0xFFD6E9FF), Color(0xFF1565C0),
    );

    companion object {
        /** Odczyt zapisanego akcentu; brak/nieznana wartość = czerwień. */
        fun fromStorage(value: String?): AccentColor =
            entries.firstOrNull { it.storageValue == value } ?: RED
    }
}

/**
 * Zapisany wybór motywu. Osobny plik preferencji niż sesja, żeby
 * wylogowanie (SessionStore.clear) nie kasowało wyglądu.
 */
@Singleton
class ThemeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("slavsztanga_wyglad", Context.MODE_PRIVATE)

    init {
        // Jednorazowe sprzątanie zapisu dawnego wyboru stylu interfejsu.
        if (prefs.contains(LEGACY_STYLE_KEY)) {
            prefs.edit().remove(LEGACY_STYLE_KEY).apply()
        }
    }
    private val storedState = MutableStateFlow(ThemeMode.fromStorage(prefs.getString(KEY, null)))
    private val accentState = MutableStateFlow(AccentColor.fromStorage(prefs.getString(ACCENT_KEY, null)))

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

    private companion object {
        const val KEY = "motyw"
        const val ACCENT_KEY = "akcent"
        const val LEGACY_STYLE_KEY = "styl"
    }
}

/** Bieżący motyw i zmiana wyboru — dostępne w całej aplikacji pod SlavTheme. */
data class ThemeController(
    val mode: ThemeMode,
    val onSelect: (ThemeMode) -> Unit,
    val accent: AccentColor = AccentColor.RED,
    val onAccentSelect: (AccentColor) -> Unit = {},
)

val LocalThemeController = staticCompositionLocalOf<ThemeController?> { null }

/** Czy aplikacja pokazuje teraz ciemny motyw (niezależnie od systemu). */
val LocalSlavDarkTheme = compositionLocalOf { false }

// ---------------------------------------------------------------------------
// Tokeny komponentów premium: jedna recepta karty i paska dla obu aplikacji.
// ---------------------------------------------------------------------------

/**
 * Elewacja karty premium: subtelny 1 dp (albo wyższa wartość [standard]
 * wywołującego) — głębię robi warstwa tonalna i obramowanie, nie cień.
 */
@Composable
fun premiumCardElevation(standard: Dp = SlavTokens.CardElevation): Dp =
    maxOf(standard, SlavTokens.CardElevation)

/**
 * Obramowanie karty premium: włosowa linia outlineVariant — czytelna
 * granica na jasnym i ciemnym tle bez ciężkiej ramki.
 */
@Composable
fun premiumCardBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

/**
 * Kolor kontenera pasków (górny/dolny): warstwa tonalna nad tłem
 * (One UI), w pełni nieprzezroczysta — treść pod paskiem nie przebija.
 */
@Composable
fun premiumBarContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainer

/**
 * Włosowa krawędź paska na granicy paska i treści
 * ([top] = krawędź górna dolnego paska, inaczej dolna krawędź nagłówka).
 */
@Composable
fun Modifier.premiumBarEdge(top: Boolean): Modifier {
    val edge = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val y = if (top) 0.5.dp.toPx() else size.height - 0.5.dp.toPx()
        drawLine(edge, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
    }
}
