package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.NetworkMonitor
import pl.cksslavia.slavsztanga.util.SyncLogic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pasek stanu offline/synchronizacji (premium Material 3, czerwień).
 * Pokazuje się tylko offline, przy oczekującej kolejce albo konflikcie;
 * online z pustą kolejką nie zajmuje miejsca.
 */
@Composable
fun OfflineBanner(
    pending: Int,
    conflicts: Int = 0,
    lastUpdatedAt: Long? = null,
    athlete: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Flaga offline=false: brak bannera offline/kolejki.
    if (!LocalFeatureFlags.current.offline) return
    val context = LocalContext.current
    val monitor = remember(context) { NetworkMonitor(context.applicationContext) }
    val online by monitor.onlineFlow().collectAsState(initial = monitor.isOnline())
    val updatedLabel = lastUpdatedAt?.takeIf { it > 0 }?.let {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("pl")).format(Date(it))
    }
    val label = if (athlete) {
        SyncLogic.athleteQueueLabel(pending, conflicts)
            ?: SyncLogic.statusLabel(online, pending, conflicts, updatedLabel)
    } else {
        SyncLogic.statusLabel(online, pending, conflicts, updatedLabel)
    }
    AnimatedVisibility(
        visible = label != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        if (label != null) {
            val conflict = conflicts > 0
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (conflict) SlavTokens.BrandRed else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    if (conflict) Icons.Filled.SyncProblem else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (conflict) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    label,
                    color = if (conflict) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
