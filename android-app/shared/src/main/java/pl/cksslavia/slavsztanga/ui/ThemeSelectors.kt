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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                        "Półprzezroczyste karty, gradient i świetlne obramowania"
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
