package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.EventEntry
import pl.cksslavia.slavsztanga.data.ExternalParticipant

/** Zwarty wiersz zgłoszonego zawodnika; klik otwiera arkusz szczegółów. */
@Composable
internal fun EntryRow(entry: EventEntry, onOpen: () -> Unit) {
    val category = entry.weightCategory ?: entry.weightCategoryProfile
    val summary = when {
        entry.totalKg != null -> "dwubój ${eventKgLabel(entry.totalKg)} kg"
        entry.declaredSnatchKg != null || entry.declaredCleanAndJerkKg != null ->
            "deklaracje ${eventKgLabel(entry.declaredSnatchKg)} / ${eventKgLabel(entry.declaredCleanAndJerkKg)} kg"
        else -> "bez deklaracji"
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entry.place?.let {
            Text("#$it", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(entry.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(
                listOfNotNull(
                    category?.let { "kat. $it" },
                    summary,
                    if (entry.withdrawalRequestedAt != null) "prośba o cofnięcie" else null,
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        Text(
            entryStatusLabel(entry.status),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = "Szczegóły startu: ${entry.displayName}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Zwarty wiersz uczestnika bez konta; klik otwiera arkusz szczegółów. */
@Composable
internal fun ExternalParticipantRow(participant: ExternalParticipant, onOpen: () -> Unit) {
    val meta = listOfNotNull(
        participant.groupLabel?.takeIf { it.isNotBlank() },
        participant.weightCategory?.takeIf { it.isNotBlank() }?.let { "kat. $it" },
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(participant.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            if (meta.isNotBlank()) {
                Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
            }
        }
        Text(
            "bez konta",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = "Szczegóły uczestnika: ${participant.displayName}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

