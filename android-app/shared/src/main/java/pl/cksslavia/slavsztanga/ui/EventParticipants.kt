package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.AthleteLite
import pl.cksslavia.slavsztanga.data.EventEntry
import pl.cksslavia.slavsztanga.data.ExternalParticipant
import pl.cksslavia.slavsztanga.data.ExternalParticipantBody
import pl.cksslavia.slavsztanga.data.SportEvent

/**
 * Multi-wybór odbiorców wydarzenia „Tylko wybrani" w formularzu.
 * Lista jak zgłaszanie zawodników w szczegółach (AddAthletesCard).
 */
@Composable
internal fun AthleteAudiencePicker(
    athletes: List<AthleteLite>,
    selected: Set<String>,
    error: String?,
    onToggle: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Wybrani odbiorcy (${selected.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            "Tylko oni zobaczą wydarzenie i dostaną powiadomienie. Wybierz co najmniej jednego.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        if (athletes.isEmpty()) {
            Text(
                "Brak zawodników do wyboru. Sprawdź połączenie i otwórz formularz ponownie.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        athletes.forEach { athlete ->
            Row(
                Modifier.fillMaxWidth().clickable { onToggle(athlete.userId) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = athlete.userId in selected, onCheckedChange = null)
                Column {
                    Text(athlete.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    val meta = listOfNotNull(
                        athlete.weightCategory?.let { "kat. $it" },
                        pl.cksslavia.slavsztanga.util.AthleteGroups.label(athlete.groupNames, athlete.groupName),
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
    }
}

/**
 * Sekcja „Kto jedzie": minimalistyczna lista zgłoszonych zawodników
 * i uczestników bez konta; szczegóły startu i plan startu pokazuje
 * arkusz po kliknięciu wiersza. Backend decyduje, co widzi zgłaszający:
 * staff wszystko, zgłoszony zawodnik listę jadących, reszta pusto.
 * Staff widzi tu też wybranych odbiorców i zarządza zewnętrznymi.
 */
@Composable
internal fun WhoIsGoing(event: SportEvent, trainer: Boolean, model: EventsViewModel) {
    val manage = trainer && event.canManage
    val external = event.externalParticipants.orEmpty()
    val audience = event.audience.orEmpty()
    var sheetOpen by remember(event.id) { mutableStateOf(false) }
    var editingExternal by remember(event.id) { mutableStateOf<ExternalParticipant?>(null) }
    // Id zawodnika z otwartym arkuszem szczegółów; dane bierzemy świeże
    // z listy, więc po cofnięciu zgłoszenia arkusz sam się zamyka.
    var openEntryId by remember(event.id) { mutableStateOf<String?>(null) }
    var openExternalId by remember(event.id) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (event.entries.any { it.totalKg != null }) {
                    "Kto jedzie · starty i wyniki"
                } else {
                    "Kto jedzie"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Spacer(Modifier.weight(1f))
            if (manage) {
                TextButton(
                    enabled = !model.busy,
                    onClick = {
                        editingExternal = null
                        sheetOpen = true
                    },
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Bez konta")
                }
            }
        }
        if (manage && (event.visibility == "selected" || audience.isNotEmpty())) {
            Text(
                if (audience.isEmpty()) {
                    "Wybrani odbiorcy: brak — wybierz ich w edycji wydarzenia."
                } else {
                    "Wybrani odbiorcy (${audience.size}): " +
                        audience.joinToString(", ") { it.displayName }
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        if (event.entries.isEmpty() && external.isEmpty()) {
            Text(
                if (trainer) {
                    "Nikt jeszcze nie jedzie. Zgłoś zawodników powyżej albo dodaj uczestnika bez konta."
                } else {
                    "Nikt jeszcze nie został zgłoszony na to wydarzenie."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        }
        if (event.entries.isNotEmpty() || external.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = glassCardBorder()
                    ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                shadowElevation = glassCardElevation(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    event.entries.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        EntryRow(entry) { openEntryId = entry.athleteId }
                    }
                    external.forEachIndexed { index, participant ->
                        if (index > 0 || event.entries.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        }
                        ExternalParticipantRow(participant) { openExternalId = participant.id }
                    }
                }
            }
        }
    }

    event.entries.firstOrNull { it.athleteId == openEntryId }?.let { entry ->
        MinimalSheet(title = entry.displayName, onDismiss = { openEntryId = null }) {
            EntryDetails(event, entry, manage, model, model.myId)
        }
    }

    external.firstOrNull { it.id == openExternalId }?.let { participant ->
        MinimalSheet(title = participant.displayName, onDismiss = { openExternalId = null }) {
            Text(
                listOfNotNull(
                    "bez konta",
                    participant.groupLabel?.takeIf { it.isNotBlank() },
                    participant.weightCategory?.takeIf { it.isNotBlank() }?.let { "Kategoria: $it" },
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Text(
                participant.note?.takeIf { it.isNotBlank() } ?: "Brak notatki.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            if (manage) {
                OutlinedButton(
                    enabled = !model.busy,
                    onClick = {
                        openExternalId = null
                        editingExternal = participant
                        sheetOpen = true
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Edytuj uczestnika")
                }
            }
        }
    }

    if (sheetOpen) {
        ExternalParticipantSheet(
            existing = editingExternal,
            busy = model.busy,
            onDismiss = { sheetOpen = false },
            onSave = { body ->
                val current = editingExternal
                if (current == null) {
                    model.addExternalParticipant(event.id, body) { sheetOpen = false }
                } else {
                    model.updateExternalParticipant(event.id, current.id, body) {
                        sheetOpen = false
                    }
                }
            },
            onDelete = editingExternal?.let { current ->
                {
                    model.deleteExternalParticipant(event.id, current.id) {
                        sheetOpen = false
                    }
                }
            },
        )
    }
}

/**
 * Dodaj/edytuj/usuń uczestnika bez konta. MinimalSheet daje pełne
 * krycie arkusza także w Glass UI (nieprzezroczysty kontener + scrim).
 */
@Composable
private fun ExternalParticipantSheet(
    existing: ExternalParticipant?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (ExternalParticipantBody) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.displayName ?: "") }
    var groupLabel by remember(existing?.id) { mutableStateOf(existing?.groupLabel ?: "") }
    var weightCategory by remember(existing?.id) {
        mutableStateOf(existing?.weightCategory ?: "")
    }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var triedSave by remember { mutableStateOf(false) }
    val nameError = if (triedSave && name.isBlank()) "Podaj imię i nazwisko." else null

    MinimalSheet(
        title = if (existing == null) "Uczestnik bez konta" else "Edytuj uczestnika",
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Imię i nazwisko") },
            isError = nameError != null,
            supportingText = nameError?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = groupLabel,
            onValueChange = { groupLabel = it },
            label = { Text("Grupa (opcjonalnie)") },
            placeholder = { Text("Np. U17, inny klub") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = weightCategory,
            onValueChange = { weightCategory = it },
            label = { Text("Kategoria wagowa (opcjonalnie)") },
            placeholder = { Text("Np. 65 kg") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Notatka (opcjonalnie)") },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Widoczny na liście „Kto jedzie” dla trenerów i zgłoszonych zawodników. " +
                "Bez konta nie dostaje powiadomień.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        Button(
            enabled = !busy,
            onClick = {
                triedSave = true
                if (name.isNotBlank()) {
                    onSave(
                        ExternalParticipantBody(
                            displayName = name.trim(),
                            groupLabel = groupLabel.trim(),
                            weightCategory = weightCategory.trim(),
                            note = note.trim(),
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text(
                when {
                    busy -> "Zapisywanie…"
                    existing == null -> "Dodaj do listy"
                    else -> "Zapisz zmiany"
                },
                fontWeight = FontWeight.Bold,
            )
        }
        if (existing != null && onDelete != null) {
            OutlinedButton(
                enabled = !busy,
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(" Usuń z listy", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * Cofanie zgłoszenia przy karcie startu:
 * - zawodnik przy własnym zgłoszeniu wysyła prośbę (z potwierdzeniem),
 *   potem widzi tylko stan oczekiwania, bez przycisku;
 * - trener zatwierdza/odrzuca prośbę albo cofa zgłoszenie od razu.
 * Po każdej akcji ViewModel odświeża detail, więc lista „Kto jedzie"
 * pokazuje aktualny stan.
 */
@Composable
internal fun EntryWithdrawalActions(
    event: SportEvent,
    entry: EventEntry,
    manage: Boolean,
    myId: String?,
    model: EventsViewModel,
) {
    if (entry.status !in setOf("invited", "confirmed", "registered")) return
    val pending = entry.withdrawalRequestedAt != null
    val mine = entry.athleteId == myId
    if (!manage && !mine) return
    var confirming by remember(entry.athleteId, pending) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.height(4.dp))
        if (manage && pending) {
            Text(
                "Zawodnik prosi o cofnięcie zgłoszenia.",
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !model.busy,
                    onClick = { model.withdrawalDecision(event.id, entry.athleteId, true) },
                    modifier = Modifier.weight(1f).height(46.dp),
                ) { Text("Zatwierdź cofnięcie", fontSize = 13.sp) }
                OutlinedButton(
                    enabled = !model.busy,
                    onClick = { model.withdrawalDecision(event.id, entry.athleteId, false) },
                    modifier = Modifier.weight(1f).height(46.dp),
                ) { Text("Odrzuć") }
            }
        }
        if (!manage && pending) {
            Text(
                "Cofnięcie oczekuje na zatwierdzenie trenera",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
        } else if (!pending) {
            // Przy oczekującej prośbie trener ma Zatwierdź/Odrzuć powyżej;
            // osobny przycisk cofnięcia byłby duplikatem zatwierdzenia.
            OutlinedButton(
                enabled = !model.busy,
                onClick = { confirming = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) { Text("Cofnij zgłoszenie", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirming) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirming = false },
            title = { Text("Cofnąć zgłoszenie?") },
            text = {
                Text(
                    if (manage) {
                        "Zgłoszenie: ${entry.displayName} zostanie cofnięte od razu, " +
                            "a zawodnik dostanie powiadomienie."
                    } else {
                        "Trener dostanie prośbę o cofnięcie Twojego zgłoszenia " +
                            "i powiadomienie. Zgłoszenie zniknie po zatwierdzeniu."
                    },
                )
            },
            confirmButton = {
                Button(
                    enabled = !model.busy,
                    onClick = {
                        confirming = false
                        if (manage) {
                            model.deleteEntry(event.id, entry.athleteId)
                        } else {
                            model.requestWithdrawal(event.id)
                        }
                    },
                ) { Text("Cofnij zgłoszenie") }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text("Anuluj") }
            },
        )
    }
}
