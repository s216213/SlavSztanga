package pl.cksslavia.slavsztanga.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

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
 * Schemat Glass UI na bazie standardowego: wyraźnie półprzezroczyste
 * powierzchnie (karty używają głównie `surface`/`surfaceVariant`), jasne
 * świetlne obramowania i przezroczyste `background` — dzięki temu Scaffoldy
 * (także te z jawnym `containerColor = background`) przepuszczają gradient
 * spod treści zamiast malować nad nim płaskie tło, co wcześniej kasowało
 * efekt szkła. Kontenery arkuszy/dialogów/menu zostają gęstsze dla
 * czytelności, a tekst drugorzędny dostaje mocniejszy kontrast.
 */
private fun glassScheme(base: androidx.compose.material3.ColorScheme, dark: Boolean) = base.copy(
    background = Color.Transparent,
    surface = base.surface.copy(alpha = if (dark) 0.40f else 0.54f),
    surfaceVariant = base.surfaceVariant.copy(alpha = if (dark) 0.32f else 0.44f),
    surfaceDim = base.surfaceDim.copy(alpha = if (dark) 0.35f else 0.50f),
    surfaceBright = base.surfaceBright.copy(alpha = if (dark) 0.48f else 0.62f),
    surfaceContainerLowest = base.surfaceContainerLowest.copy(alpha = if (dark) 0.42f else 0.56f),
    surfaceContainerLow = base.surfaceContainerLow.copy(alpha = if (dark) 0.55f else 0.68f),
    surfaceContainer = base.surfaceContainer.copy(alpha = if (dark) 0.60f else 0.72f),
    surfaceContainerHigh = base.surfaceContainerHigh.copy(alpha = if (dark) 0.68f else 0.80f),
    surfaceContainerHighest = base.surfaceContainerHighest.copy(alpha = if (dark) 0.75f else 0.85f),
    primaryContainer = base.primaryContainer.copy(alpha = if (dark) 0.55f else 0.70f),
    secondaryContainer = base.secondaryContainer.copy(alpha = if (dark) 0.48f else 0.62f),
    tertiaryContainer = base.tertiaryContainer.copy(alpha = if (dark) 0.48f else 0.62f),
    errorContainer = base.errorContainer.copy(alpha = if (dark) 0.58f else 0.72f),
    outline = Color.White.copy(alpha = if (dark) 0.55f else 0.90f),
    outlineVariant = Color.White.copy(alpha = if (dark) 0.28f else 0.60f),
    onSurfaceVariant = if (dark) Color(0xFFB9C6D4) else Color(0xFF3D4A5C),
    inverseSurface = base.inverseSurface.copy(alpha = 0.90f),
    // Bez tonalnego domieszania akcentu do półprzezroczystych powierzchni.
    surfaceTint = Color.Transparent,
)

/**
 * Tło Glass UI: nieprzezroczysty gradient bazowy w kolorze akcentu plus
 * miękkie poświaty (akcent u góry, chłodny fiolet u dołu). Poświaty są
 * statycznymi warstwami z rozmyciem RenderEffect na API 31+ (Modifier.blur);
 * na starszych systemach blur jest pomijany, a radialny gradient i tak daje
 * miękką krawędź — bez kosztu rozmywania przewijanej treści.
 */
@Composable
private fun GlassBackground(accent: AccentColor, dark: Boolean, baseBackground: Color) {
    val glow = accent.swatch
    val coolGlow = Color(0xFF6366F1)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        lerp(baseBackground, glow, if (dark) 0.34f else 0.20f),
                        baseBackground,
                        lerp(baseBackground, coolGlow, if (dark) 0.22f else 0.13f),
                    ),
                ),
            ),
    ) {
        Box(
            Modifier
                .align(Alignment.TopStart)
                .offset(x = (-130).dp, y = (-150).dp)
                .size(430.dp)
                .blur(70.dp)
                .background(
                    Brush.radialGradient(
                        listOf(glow.copy(alpha = if (dark) 0.55f else 0.42f), Color.Transparent),
                    ),
                    Pill,
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 140.dp, y = 160.dp)
                .size(460.dp)
                .blur(80.dp)
                .background(
                    Brush.radialGradient(
                        listOf(coolGlow.copy(alpha = if (dark) 0.40f else 0.30f), Color.Transparent),
                    ),
                    Pill,
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-110).dp, y = 90.dp)
                .size(300.dp)
                .blur(60.dp)
                .background(
                    Brush.radialGradient(
                        listOf(glow.copy(alpha = if (dark) 0.32f else 0.24f), Color.Transparent),
                    ),
                    Pill,
                ),
        )
    }
}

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
    // Glass UI (test): półprzezroczyste powierzchnie, świetlne obramowania
    // i gradient z poświatami akcentu pod treścią (patrz glassScheme).
    val scheme = if (style == UiStyle.GLASS) glassScheme(baseScheme, dark) else baseScheme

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
        LocalUiStyle provides style,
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
            Box(Modifier.fillMaxSize().background(baseScheme.background)) {
                if (style == UiStyle.GLASS) {
                    GlassBackground(accent, dark, baseScheme.background)
                }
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
