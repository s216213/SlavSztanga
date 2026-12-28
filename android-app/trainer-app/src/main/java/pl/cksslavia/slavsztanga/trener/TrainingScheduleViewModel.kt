package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.size
import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import javax.inject.Inject

/**
 * Harmonogram treningów trenera: terminy klubu/grupy, po których backend
 * oznacza automatyczne nieobecności. Osobny ViewModel, żeby strona zawsze
 * pobierała świeżą listę i nie ruszała snapshotu offline panelu.
 */
@HiltViewModel
class TrainingScheduleViewModel @Inject constructor(
    private val api: TrainerApi,
) : ViewModel() {
    var entries by mutableStateOf<List<TrainingScheduleEntry>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set

    fun load() {
        if (loading) return
        viewModelScope.launch {
            loading = true
            reload()
            loading = false
        }
    }

    private suspend fun reload(): Boolean = try {
        entries = TrainingScheduleLogic.parseList(api.trainingSchedule())
        error = null
        true
    } catch (e: Exception) {
        error = ApiErrors.message(e, "Nie udało się wczytać harmonogramu treningów.")
        false
    }

    /** [id] null = nowy termin, inaczej edycja istniejącego. */
    fun save(id: String?, body: TrainingScheduleBody, onDone: (Boolean) -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            info = null
            try {
                if (id == null) {
                    api.createTrainingSchedule(body.toJsonObject())
                } else {
                    api.patchTrainingSchedule(id, body.toJsonObject())
                }
                reload()
                info = if (id == null) "Termin treningu dodany." else "Termin treningu zapisany."
                onDone(true)
            } catch (e: Exception) {
                error = ApiErrors.message(e, "Nie udało się zapisać terminu treningu.")
                onDone(false)
            } finally {
                busy = false
            }
        }
    }

    fun delete(entry: TrainingScheduleEntry, onDone: (Boolean) -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            info = null
            try {
                api.deleteTrainingSchedule(entry.id)
                entries = entries.filterNot { it.id == entry.id }
                reload()
                info = "Termin treningu usunięty."
                onDone(true)
            } catch (e: Exception) {
                error = ApiErrors.message(e, "Nie udało się usunąć terminu treningu.")
                onDone(false)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun TrainingSchedulePage(
    model: TrainerViewModel,
    schedule: TrainingScheduleViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { schedule.load() }
    var showForm by remember { mutableStateOf(false) }
    var formEntry by remember { mutableStateOf<TrainingScheduleEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<TrainingScheduleEntry?>(null) }

    fun clubName(clubId: String): String =
        model.clubs.firstOrNull { it.id == clubId }?.name?.takeIf { it.isNotBlank() }
            ?: model.clubDetail?.club?.takeIf { it.id == clubId }?.name?.takeIf { it.isNotBlank() }
            ?: "Klub"

    fun scopeLabel(entry: TrainingScheduleEntry): String {
        val scope = entry.groupId?.let { groupId ->
            model.groups.firstOrNull { it.id == groupId }?.name?.takeIf { it.isNotBlank() }
                ?: "Grupa"
        } ?: "Cały klub"
        return "$scope · ${clubName(entry.clubId)}"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Text(
                "Po zakończeniu treningu z harmonogramu zawodnicy bez oznaczenia " +
                    "obecności dostaną automatyczną nieobecność. Możesz ją potem " +
                    "zmienić na obecność albo usprawiedliwienie na liście obecności.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            Button(
                onClick = {
                    formEntry = null
                    showForm = true
                },
                enabled = !schedule.busy && model.clubs.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Dodaj termin treningu", fontWeight = FontWeight.Bold)
            }
            if (model.clubs.isEmpty()) {
                Text(
                    "Termin przypisuje się do klubu — Twoje konto nie ma jeszcze klubu " +
                        "albo lista klubów się nie wczytała.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        schedule.info?.let { message ->
            Text(message, color = successColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        schedule.error?.let { message ->
            Card {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                OutlinedButton(
                    onClick = { schedule.load() },
                    enabled = !schedule.loading,
                    shape = Pill,
                    modifier = Modifier.height(48.dp),
                ) { Text("Spróbuj ponownie", fontWeight = FontWeight.Bold) }
            }
        }
        if (schedule.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "Wczytuję harmonogram…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        } else if (schedule.entries.isEmpty() && schedule.error == null) {
            EmptyState(
                Icons.Filled.CalendarMonth,
                "Brak terminów w harmonogramie",
                "Dodaj pierwszy termin, np. poniedziałek 15:00–18:00 dla całego klubu " +
                    "albo wybranej grupy.",
            )
        }

        schedule.entries.groupBy { it.weekday }.toSortedMap().forEach { (weekday, dayEntries) ->
            CollapsibleHeader(
                "training-schedule-$weekday",
                TrainingScheduleLogic.weekdayLabel(weekday),
                count = dayEntries.size,
            ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            dayEntries.forEach { entry ->
                Card {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            Modifier.weight(1f).alpha(if (entry.active) 1f else 0.6f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "${TrainingScheduleLogic.weekdayLabel(entry.weekday)} · " +
                                    "${TrainingScheduleLogic.displayTime(entry.startTime)}–" +
                                    TrainingScheduleLogic.displayTime(entry.endTime),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Text(
                                scopeLabel(entry),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Badge(
                            if (entry.active) "Aktywny" else "Nieaktywny",
                            if (entry.active) successColor()
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(
                            onClick = {
                                formEntry = entry
                                showForm = true
                            },
                            enabled = !schedule.busy,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edytuj termin " +
                                    "${TrainingScheduleLogic.weekdayLabel(entry.weekday)} " +
                                    TrainingScheduleLogic.displayTime(entry.startTime),
                            )
                        }
                        IconButton(
                            onClick = { deleteTarget = entry },
                            enabled = !schedule.busy,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Usuń termin " +
                                    "${TrainingScheduleLogic.weekdayLabel(entry.weekday)} " +
                                    TrainingScheduleLogic.displayTime(entry.startTime),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            }
            }
        }
    }

    if (showForm) {
        TrainingScheduleFormDialog(
            entry = formEntry,
            clubs = model.clubs,
            groups = model.groups,
            initialClubId = model.clubDetail?.club?.id ?: model.clubs.firstOrNull()?.id,
            busy = schedule.busy,
            onDismiss = { showForm = false },
            onSave = { body ->
                schedule.save(formEntry?.id, body) { ok -> if (ok) showForm = false }
            },
        )
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { deleteTarget = null },
            title = { Text("Usunąć termin treningu?") },
            text = {
                Text(
                    "${TrainingScheduleLogic.weekdayLabel(entry.weekday)} " +
                        "${TrainingScheduleLogic.displayTime(entry.startTime)}–" +
                        "${TrainingScheduleLogic.displayTime(entry.endTime)} · ${scopeLabel(entry)}. " +
                        "Termin zniknie z harmonogramu i nie będzie tworzył automatycznych " +
                        "nieobecności. Już oznaczone obecności pozostaną bez zmian.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !schedule.busy,
                    onClick = {
                        schedule.delete(entry) { ok -> if (ok) deleteTarget = null }
                    },
                ) { Text("Usuń", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Anuluj") }
            },
        )
    }
}
