package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.ClubRow
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.ui.Pill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrainingScheduleFormDialog(
    entry: TrainingScheduleEntry?,
    clubs: List<ClubRow>,
    groups: List<GroupLite>,
    initialClubId: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (TrainingScheduleBody) -> Unit,
) {
    var clubId by remember(entry?.id) {
        mutableStateOf(entry?.clubId?.takeIf { it.isNotBlank() } ?: initialClubId)
    }
    var groupId by remember(entry?.id) { mutableStateOf(entry?.groupId) }
    var weekday by remember(entry?.id) { mutableStateOf(entry?.weekday?.takeIf { it in 1..7 } ?: 1) }
    var startTime by remember(entry?.id) {
        mutableStateOf(entry?.let { TrainingScheduleLogic.displayTime(it.startTime) } ?: "15:00")
    }
    var endTime by remember(entry?.id) {
        mutableStateOf(entry?.let { TrainingScheduleLogic.displayTime(it.endTime) } ?: "18:00")
    }
    var active by remember(entry?.id) { mutableStateOf(entry?.active ?: true) }
    var triedSave by remember(entry?.id) { mutableStateOf(false) }

    val selectedGroup = groups.firstOrNull { it.id == groupId }
    val availableGroups = groups.filter { it.clubId == null || it.clubId == clubId }
    val validationError = if (triedSave) {
        TrainingScheduleLogic.validate(clubId, selectedGroup?.clubId, weekday, startTime, endTime)
    } else {
        null
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = onDismiss,
        title = {
            Text(if (entry == null) "Nowy termin treningu" else "Edytuj termin treningu")
        },
        text = {
            Column(
                Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Klub", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (clubs.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Brak klubu do wyboru.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
                clubs.forEach { club ->
                    FilterChip(
                        selected = clubId == club.id,
                        onClick = {
                            clubId = club.id
                            if (selectedGroup?.clubId != null && selectedGroup.clubId != club.id) {
                                groupId = null
                            }
                        },
                        enabled = !busy,
                        label = { Text(club.name.ifBlank { "Klub" }, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    )
                }

                Text("Zakres", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                FilterChip(
                    selected = groupId == null,
                    onClick = { groupId = null },
                    enabled = !busy,
                    label = { Text("Cały klub", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                )
                availableGroups.forEach { group ->
                    FilterChip(
                        selected = groupId == group.id,
                        onClick = { groupId = group.id },
                        enabled = !busy,
                        label = {
                            Text(
                                "Grupa: ${group.name.ifBlank { "bez nazwy" }}",
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    )
                }

                Text("Dzień tygodnia", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                (1..7).chunked(4).forEach { days ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        days.forEach { day ->
                            FilterChip(
                                selected = weekday == day,
                                onClick = { weekday = day },
                                enabled = !busy,
                                label = {
                                    Text(
                                        TrainingScheduleLogic.weekdayShortLabel(day),
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                shape = Pill,
                                modifier = Modifier.weight(1f).height(44.dp),
                            )
                        }
                        repeat(4 - days.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { value ->
                            startTime = value.filter { it.isDigit() || it == ':' }.take(5)
                        },
                        label = { Text("Rozpoczęcie") },
                        placeholder = { Text("15:00") },
                        isError = triedSave &&
                            TrainingScheduleLogic.normalizeTime(startTime) == null,
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { value ->
                            endTime = value.filter { it.isDigit() || it == ':' }.take(5)
                        },
                        label = { Text("Zakończenie") },
                        placeholder = { Text("18:00") },
                        isError = triedSave &&
                            TrainingScheduleLogic.normalizeTime(endTime) == null,
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Aktywny", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Nieaktywny termin nie tworzy automatycznych nieobecności.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Switch(checked = active, onCheckedChange = { active = it }, enabled = !busy)
                }

                validationError?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    triedSave = true
                    val error = TrainingScheduleLogic.validate(
                        clubId,
                        selectedGroup?.clubId,
                        weekday,
                        startTime,
                        endTime,
                    )
                    val club = clubId
                    val start = TrainingScheduleLogic.normalizeTime(startTime)
                    val end = TrainingScheduleLogic.normalizeTime(endTime)
                    if (error == null && club != null && start != null && end != null) {
                        onSave(
                            TrainingScheduleBody(
                                clubId = club,
                                groupId = groupId,
                                weekday = weekday,
                                startTime = start,
                                endTime = end,
                                active = active,
                            ),
                        )
                    }
                },
            ) {
                Text(if (entry == null) "Dodaj termin" else "Zapisz zmiany")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Anuluj") }
        },
    )
}
