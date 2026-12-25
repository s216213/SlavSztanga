package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.FeatureFlags
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Minimalizm 1–8: wspólne klocki obu aplikacji.
 * Mało elementów na ekranie — szczegóły w arkuszach modalnych,
 * puste stany z jedną akcją, kolor statusu jako kropka,
 * wyszukiwarka tylko tam, gdzie lista jest długa, Glass akcent
 * na kartach (świetlne obramowanie + poświata akcentu).
 */

/** Bieżące flagi funkcji (dostarczane w MainActivity obu aplikacji). */
val LocalFeatureFlags = staticCompositionLocalOf { FeatureFlags() }

/** Ekran przerwy technicznej (flaga maintenance_mode + komunikat). */
@Composable
fun MaintenanceScreen(message: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    Icons.Filled.Construction,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(18.dp).size(36.dp),
                )
            }
            Text("Przerwa techniczna", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
            Text(
                message?.takeIf { it.isNotBlank() }
                    ?: "SlavSztanga jest chwilowo niedostępna. Wróć za chwilę.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Sprawdź ponownie", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Pusty stan z jedną akcją (propozycja 7) — bez ścian tekstu i przycisków. */
@Composable
fun MinimalEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    GlassAccentCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp).size(28.dp),
                )
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, textAlign = TextAlign.Center)
            Text(
                body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(actionLabel, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Wyszukiwarka list (propozycja 6) — jeden styl w obu aplikacjach. */
@Composable
fun MinimalSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        query,
        onQueryChange,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Kolor statusu (propozycja 5): kropka + krótka etykieta. */
@Composable
fun StatusDot(color: Color, label: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        if (label != null) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

/**
 * Karta z Glass akcentem (propozycja 8): w Glass UI świetlne
 * obramowanie i delikatna poświata akcentu, w Standardowym
 * zwykła karta 2.0. Treść dostaje padding 16 dp.
 */
@Composable
fun GlassAccentCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val glass = isGlassStyle()
    Surface(
        shape = RoundedCornerShape(SlavTokens.CardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder()
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Box {
            if (glass) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(accent.copy(alpha = 0.85f), Color.Transparent),
                            ),
                        ),
                )
            }
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        }
    }
}

/**
 * Arkusz modalny szczegółów/formularza. Flaga modals=false pokazuje
 * tę samą treść jako kartę w miejscu (bez arkusza), żeby wyłączenie
 * modali nie chowało funkcji.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinimalSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!LocalFeatureFlags.current.modals) {
        GlassAccentCard {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            content()
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = SlavTokens.SheetRadius, topEnd = SlavTokens.SheetRadius),
        // Prawie nieprzezroczysty arkusz także w Glass: dolna nawigacja
        // nie może prześwitywać przez treść ani przycisk zapisu.
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.62f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            content()
        }
    }
}

/** "84 kg" / "64,5 kg" / "—" — format wspólny dla startów/statystyk/ważenia. */
fun insightKg(value: Double?): String {
    if (value == null) return "—"
    return if (value % 1.0 == 0.0) {
        "${value.toInt()} kg"
    } else {
        String.format(Locale("pl"), "%.1f kg", value)
    }
}

fun insightNumber(value: Double?, digits: Int = 1): String =
    value?.let { String.format(Locale("pl"), "%.${digits}f", it) } ?: "—"

fun insightDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(raw.take(10)).format(
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale("pl")),
        )
    }.getOrDefault(raw.take(10))
}
