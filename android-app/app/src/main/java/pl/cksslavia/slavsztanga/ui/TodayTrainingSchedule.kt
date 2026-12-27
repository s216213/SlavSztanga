package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.TrainingScheduleEntry
import java.time.LocalDate
import java.time.ZoneId

private val scheduleDays = listOf(
    Triple(1, "Poniedziałek", "Pn"),
    Triple(2, "Wtorek", "Wt"),
    Triple(3, "Środa", "Śr"),
    Triple(4, "Czwartek", "Cz"),
    Triple(5, "Piątek", "Pt"),
    Triple(6, "Sobota", "So"),
    Triple(7, "Niedziela", "Nd"),
)

private fun scheduleTime(value: String): String = value.take(5)

private fun TrainingScheduleEntry.hours(): String =
    "${scheduleTime(startTime)}–${scheduleTime(endTime)}"

/**
 * Harmonogram treningów na Dziś: kompaktowa karta z dniami i godzinami
 * ustalanymi przez trenera, szczegóły tygodnia w arkuszu.
 * Brak wpisów = brak karty (minimalizm).
 */
@Composable
internal fun AthleteTrainingScheduleCard(entries: List<TrainingScheduleEntry>) {
    if (entries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val today = LocalDate.now(ZoneId.of("Europe/Warsaw")).dayOfWeek.value
    val todayEntries = entries.filter { it.weekday == today }
    val summary = entries.joinToString(" · ") { entry ->
        val short = scheduleDays.firstOrNull { it.first == entry.weekday }?.third ?: "?"
        "$short ${entry.hours()}"
    }
    val scope = entries.firstNotNullOfOrNull { it.groupName ?: it.clubName }

    CollapsibleHeader(
        "today-schedule", "Harmonogram treningów", count = entries.size,
        action = {
            OutlinedButton(onClick = { open = true }, shape = Pill) {
                Text("Szczegóły", fontWeight = FontWeight.Bold)
            }
        },
    ) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(24.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (todayEntries.isNotEmpty()) {
                        "Dziś ${todayEntries.joinToString(", ") { it.hours() }} · $summary"
                    } else {
                        summary
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!scope.isNullOrBlank()) {
                    Text(
                        "$scope · ustala trener",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    }

    if (open) {
        MinimalSheet(title = "Harmonogram treningów", onDismiss = { open = false }) {
            Text(
                "Stałe dni i godziny treningów ustalone przez trenera.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            scheduleDays.forEach { (weekday, label, _) ->
                val dayEntries = entries.filter { it.weekday == weekday }
                val isToday = weekday == today
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (isToday) "$label · dziś" else label,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        )
                        Text(
                            if (dayEntries.isEmpty()) {
                                "wolne"
                            } else {
                                dayEntries.joinToString(", ") { it.hours() }
                            },
                            fontWeight = if (dayEntries.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                            color = if (dayEntries.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            if (!scope.isNullOrBlank()) {
                Text(
                    "$scope. Zmiany harmonogramu wprowadza trener.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
