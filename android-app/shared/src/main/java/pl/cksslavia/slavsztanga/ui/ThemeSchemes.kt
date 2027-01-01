package pl.cksslavia.slavsztanga.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ---------------------------------------------------------------------------
// Schematy Material 3 premium — komplet ról (w tym fixed i surfaceContainer*),
// żeby arkusze, dialogi, menu, pola i wskaźniki nie dziedziczyły domyślnych
// fioletowych odcieni baseline. Jasny: chłodna biel na jasnoszarym tle One UI.
// Ciemny: głęboki grafitowo-atramentowy, karty o ton jaśniejsze od tła.
// ---------------------------------------------------------------------------

fun slavLightScheme(accent: AccentColor = AccentColor.RED) = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = accent.lightOnPrimary,
    primaryContainer = accent.lightContainer,
    onPrimaryContainer = accent.lightOnContainer,
    inversePrimary = accent.lightInversePrimary,
    secondary = Color(0xFF475467),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF24303D),
    tertiary = Color(0xFF0D7A6F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC7F0E8),
    onTertiaryContainer = Color(0xFF063B35),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF5F1410),
    background = Color(0xFFF5F4F1),
    onBackground = Color(0xFF161513),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161513),
    surfaceVariant = Color(0xFFECEAE4),
    onSurfaceVariant = Color(0xFF5C5852),
    surfaceTint = accent.lightPrimary,
    outline = Color(0xFFCFC9BC),
    outlineVariant = Color(0xFFE3DFD6),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF181614),
    inverseOnSurface = Color(0xFFF3F0EA),
    surfaceDim = Color(0xFFECEAE4),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F7F4),
    surfaceContainer = Color(0xFFF5F4F1),
    surfaceContainerHigh = Color(0xFFECEAE4),
    surfaceContainerHighest = Color(0xFFE3DFD6),
)

fun slavDarkScheme(accent: AccentColor = AccentColor.RED) = darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = accent.darkOnPrimary,
    primaryContainer = accent.darkContainer,
    onPrimaryContainer = accent.darkOnContainer,
    inversePrimary = accent.darkInversePrimary,
    secondary = Color(0xFFB8C4D2),
    onSecondary = Color(0xFF14202B),
    secondaryContainer = Color(0xFF2A3644),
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
    onBackground = Color(0xFFF3F0EA),
    surface = Color(0xFF181614),
    onSurface = Color(0xFFF3F0EA),
    surfaceVariant = Color(0xFF221F1C),
    onSurfaceVariant = SlavTokens.DarkSecondaryText,
    surfaceTint = accent.darkPrimary,
    outline = Color(0xFF3D3832),
    outlineVariant = Color(0xFF2C2824),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFF3F0EA),
    inverseOnSurface = Color(0xFF161513),
    surfaceDim = SlavTokens.DarkBackground,
    surfaceBright = Color(0xFF221F1C),
    surfaceContainerLowest = Color(0xFF0E0D0C),
    surfaceContainerLow = Color(0xFF141210),
    surfaceContainer = Color(0xFF181614),
    surfaceContainerHigh = Color(0xFF221F1C),
    surfaceContainerHighest = Color(0xFF2C2824),
)

// ---------------------------------------------------------------------------
// Kolory semantyczne zależne od motywu APLIKACJI (nie systemu) — np. trener
// ciemny na jasnym telefonie ma jasne statusy na ciemnym tle.
// ---------------------------------------------------------------------------

/** Sukces/forma: turkus w ciemnym, ciemniejszy odcień w jasnym. */
@Composable
fun successColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.Success else Color(0xFF0D7A6F)

/** Tekst/ikona na tle successColor(). */
@Composable
fun onSuccessColor(): Color =
    if (LocalSlavDarkTheme.current) Color(0xFF04211C) else Color(0xFFFFFFFF)

/** Ostrzeżenie (spóźnienie, brak planu): bursztyn / ciemny bursztyn. */
@Composable
fun warningColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.Warning else Color(0xFF9A6200)

/** Informacja (usprawiedliwiony, pytanie, badania): błękit / ciemniejszy. */
@Composable
fun infoColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.EventMedical else Color(0xFF1565C0)

/** Fiolet zgrupowania/ogłoszenia: token / ciemniejszy w jasnym. */
@Composable
fun campColor(): Color =
    if (LocalSlavDarkTheme.current) SlavTokens.EventCamp else Color(0xFF6D4AC8)

// ---------------------------------------------------------------------------
// Typografia i kształty premium.
// ---------------------------------------------------------------------------

/**
 * Pełna skala typografii (M3 Expressive): mocne, zwarte nagłówki
 * z ujemnym trackingiem, czytelny tekst 16/14 i wyraźne etykiety.
 * Font systemowy (Roboto / Samsung One) — zero kosztu i pełne polskie znaki.
 */
private fun slavTypography(): Typography {
    fun style(weight: FontWeight, size: Double, line: Double, tracking: Double = 0.0) = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = tracking.sp,
    )
    return Typography(
        displayLarge = style(FontWeight.SemiBold, 40.0, 44.0, -0.6),
        displayMedium = style(FontWeight.SemiBold, 32.0, 38.0, -0.4),
        displaySmall = style(FontWeight.SemiBold, 28.0, 34.0, -0.3),
        headlineLarge = style(FontWeight.SemiBold, 26.0, 32.0, -0.3),
        headlineMedium = style(FontWeight.SemiBold, 22.0, 28.0, -0.2),
        headlineSmall = style(FontWeight.SemiBold, 20.0, 26.0, -0.2),
        titleLarge = style(FontWeight.SemiBold, 18.0, 24.0, -0.1),
        titleMedium = style(FontWeight.SemiBold, 16.5, 22.0),
        titleSmall = style(FontWeight.SemiBold, 14.5, 20.0, 0.1),
        bodyLarge = style(FontWeight.Normal, 16.0, 24.0, 0.2),
        bodyMedium = style(FontWeight.Normal, 14.0, 20.0, 0.2),
        bodySmall = style(FontWeight.Normal, 12.5, 17.0, 0.3),
        labelLarge = style(FontWeight.SemiBold, 14.0, 20.0, 0.1),
        labelMedium = style(FontWeight.SemiBold, 12.0, 16.0, 0.4),
        labelSmall = style(FontWeight.SemiBold, 11.0, 15.0, 0.5),
    )
}

/** Kształty premium: miękkie, duże promienie One UI / M3 Expressive. */
private fun slavShapes() = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(SlavTokens.ChipRadius),
    medium = RoundedCornerShape(SlavTokens.ControlRadius),
    large = RoundedCornerShape(SlavTokens.CardRadius),
    extraLarge = RoundedCornerShape(SlavTokens.CardRadiusLarge),
)

/**
 * Tło premium: spokojny, w pełni nieprzezroczysty gradient — lekki odcień
 * akcentu u góry przechodzący w kolor tła. Bez przezroczystości powierzchni:
 * karty i paski są solidne, więc tekst zawsze ma pełny kontrast.
 */
@Composable
private fun PremiumBackground(dark: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.background),
    )
}

/**
 * Motyw SlavSztangi premium. [mode] to bieżący wybór (zapisany albo domyślny
 * dla aplikacji), [onModeChange] zapisuje nowy wybór — zmiana działa od
 * razu, bez restartu. Paski systemowe dopasowują się do motywu aplikacji
 * (nie systemu), więc trener ciemny na jasnym telefonie ma jasne ikony.
 */
@Composable
fun SlavTheme(
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
    accent: AccentColor = AccentColor.RED,
    onAccentChange: (AccentColor) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val dark = resolveDarkTheme(mode, isSystemInDarkTheme())
    val scheme = if (dark) slavDarkScheme(AccentColor.RED) else slavLightScheme(AccentColor.RED)

    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    CompositionLocalProvider(
        LocalSlavDarkTheme provides dark,
        LocalThemeController provides ThemeController(mode, onModeChange, accent, onAccentChange),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = slavTypography(),
            shapes = slavShapes(),
        ) {
            // Surface ustawia LocalContentColor z motywu — bez tego gołe
            // Texty dziedziczą czerń i znikają w ciemnym motywie.
            Box(Modifier.fillMaxSize()) {
                PremiumBackground(dark)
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
