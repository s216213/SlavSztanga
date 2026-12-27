package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class ThemeOption(val mode: ThemeMode, val icon: ImageVector)

private val THEME_OPTIONS = listOf(
    ThemeOption(ThemeMode.DARK, Icons.Filled.DarkMode),
    ThemeOption(ThemeMode.LIGHT, Icons.Filled.LightMode),
    ThemeOption(ThemeMode.SYSTEM, Icons.Filled.SettingsBrightness),
)

/**
 * Przełącznik motywu Ciemny/Jasny/Systemowy (wspólny dla obu aplikacji):
 * segmentowana pigułka One UI, wybrany segment uniesiony na warstwie
 * powierzchni. Zmiana działa od razu i zapisuje się przez ThemeController.
 * Wysokość 56 dp — cel dotykowy z zapasem ponad minimum 48 dp.
 */
@Composable
fun ThemeModeSelector(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(Pill)
            .background(colors.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        THEME_OPTIONS.forEach { option ->
            val selected = controller?.mode == option.mode
            val container by animateColorAsState(
                targetValue = if (selected) colors.surface else Color.Transparent,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "themeOptionContainer",
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                animationSpec = tween(SLAV_MOTION_FAST_MS, easing = SlavEasing),
                label = "themeOptionContent",
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (selected) Modifier.shadow(2.dp, Pill) else Modifier)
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
                    Icon(option.icon, contentDescription = null, tint = content, modifier = Modifier.size(19.dp))
                    Text(
                        option.mode.label,
                        color = content,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Wybór akcentu aplikacji: Czerwień / Limonka / Niebieski (wspólny dla
 * obu aplikacji). Duże karty z próbką koloru; wybrana ma obramowanie
 * w kolorze akcentu i znacznik. Zmiana działa od razu (per urządzenie).
 */
@Composable
fun AccentSelector(modifier: Modifier = Modifier) {
    val controller = LocalThemeController.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(SlavTokens.ControlRadius)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SlavTokens.ItemSpacing),
    ) {
        AccentColor.entries.forEach { accent ->
            val selected = controller?.accent == accent
            val container by animateColorAsState(
                targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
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
                    .heightIn(min = 84.dp)
                    .clip(shape)
                    .background(container)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) accent.swatch else colors.outlineVariant,
                        shape = shape,
                    )
                    .selectable(selected = selected, role = Role.RadioButton) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller?.onAccentSelect(accent)
                        }
                    }
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SlavTokens.TightSpacing),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.swatch),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Text(
                    accent.label,
                    color = content,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}
