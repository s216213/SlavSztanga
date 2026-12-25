package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/** Jedna zakładka dolnej nawigacji (wspólna dla aplikacji zawodnika i trenera). */
data class BottomTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

/**
 * Dolny pasek nawigacji jak w Spotify: ikony z etykietami po polsku,
 * aktywna zakładka wyróżniona, licznik nieprzeczytanych na zakładce
 * powiadomień, haptyka przy zmianie. Przy otwartej klawiaturze pasek
 * chowa się, żeby nie zasłaniał pól formularza.
 */
@Composable
fun SlavBottomBar(
    tabs: List<BottomTab>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    AnimatedVisibility(
        visible = !imeVisible,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        NavigationBar(
            modifier = Modifier
                .then(if (isGlassStyle()) Modifier.shadow(14.dp) else Modifier)
                .glassBarEdge(top = true),
            containerColor = glassBarContainerColor(),
            tonalElevation = 0.dp,
        ) {
            tabs.forEach { tab ->
                NavigationBarItem(
                    selected = tab.id == selectedId,
                    onClick = {
                        if (tab.id != selectedId) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(tab.id)
                    },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (tab.badgeCount > 0) {
                                    Badge {
                                        Text(if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}")
                                    }
                                }
                            },
                        ) {
                            Icon(tab.icon, contentDescription = tab.label)
                        }
                    },
                    label = { Text(tab.label, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
