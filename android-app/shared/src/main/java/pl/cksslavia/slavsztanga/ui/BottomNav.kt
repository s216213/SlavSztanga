package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Jedna zakładka dolnej nawigacji (wspólna dla aplikacji zawodnika i trenera). */
data class BottomTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

/**
 * Dolny pasek nawigacji premium (M3 Expressive x One UI): solidna warstwa
 * tonalna z włosową krawędzią, aktywna zakładka w pigułce akcentu,
 * etykiety zawsze widoczne po polsku, licznik nieprzeczytanych na zakładce
 * powiadomień, haptyka przy zmianie. Cele dotykowe zakładek mają pełną
 * wysokość paska (80 dp). Przy otwartej klawiaturze pasek chowa się,
 * żeby nie zasłaniał pól formularza.
 */
@Composable
fun SlavBottomBar(
    tabs: List<BottomTab>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Bez AnimatedVisibility: Scaffold mierzy bottomBar w trakcie animacji
    // jako 0 i treść rysuje się pod paskiem.
    if (!imeVisible) {
        NavigationBar(
            modifier = Modifier.premiumBarEdge(top = true),
            containerColor = premiumBarContainerColor(),
            contentColor = colors.onSurface,
            tonalElevation = SlavTokens.BarElevation,
        ) {
            tabs.forEach { tab ->
                val selected = tab.id == selectedId
                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(tab.id)
                    },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (tab.badgeCount > 0) {
                                    Badge(
                                        containerColor = colors.error,
                                        contentColor = colors.onError,
                                    ) {
                                        Text(if (tab.badgeCount > 99) "99+" else "${tab.badgeCount}")
                                    }
                                }
                            },
                        ) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                    label = {
                        Text(
                            tab.label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryContainer,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = colors.primaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/** Ekran nad dolnym paskiem: rodzic już zajął pasek nawigacji systemu. */
@Composable
fun nestedAboveBottomBarInsets(): WindowInsets =
    ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.navigationBars)
