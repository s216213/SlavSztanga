package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    failed: List<pl.cksslavia.slavsztanga.data.db.OutboxEntity> = emptyList(),
    onDeleteFailed: (String) -> Unit = {},
) {
    // Flaga offline=false: brak bannera offline/kolejki.
    if (!LocalFeatureFlags.current.offline) return
    val context = LocalContext.current
    val monitor = remember(context) { NetworkMonitor(context.applicationContext) }
    val online by monitor.onlineFlow().collectAsState(initial = monitor.isOnline())
    val updatedLabel = lastUpdatedAt?.takeIf { it > 0 }?.let {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("pl")).format(Date(it))
    }
    var showFailed by remember { mutableStateOf(false) }
    val failedLabel = if (failed.isNotEmpty()) {
        "Wpisy z błędem (${failed.size}) — tapnij, aby zobaczyć i usunąć"
    } else {
        null
    }
    val label = failedLabel ?: if (athlete) {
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
            val conflict = conflicts > 0 || failed.isNotEmpty()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (conflict) SlavTokens.BrandRed else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .then(if (failed.isNotEmpty()) Modifier.clickable { showFailed = true } else Modifier)
                    .heightIn(min = 48.dp)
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
    if (showFailed && failed.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showFailed = false },
            title = { Text("Wpisy kolejki z błędem") },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Te wpisy nie wyślą się same. Usuń je, jeśli nie są już potrzebne — " +
                            "usunięcie dotyczy tylko Twojego konta na tym telefonie.",
                        fontSize = 13.sp,
                    )
                    failed.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(SyncLogic.kindLabel(entry.kind), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                SyncLogic.errorLabel(entry.lastError),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp,
                            )
                            OutlinedButton(
                                onClick = { onDeleteFailed(entry.clientId) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Usuń wpis") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFailed = false }) { Text("Zamknij") }
            },
        )
    }
}
