package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.EntryUpdateBody
import pl.cksslavia.slavsztanga.data.EventEntry
import pl.cksslavia.slavsztanga.data.SportEvent
import pl.cksslavia.slavsztanga.data.WeightCategories

@Composable
internal fun EventDetail(
    event: SportEvent,
    trainer: Boolean,
    model: EventsViewModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            shadowElevation = premiumCardElevation(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${eventKindLabel(event.kind)} · ${eventStatusLabel(event.status)}" +
                        (countdownLabel(event.startsAt)?.let { " · $it" } ?: ""),
                    color = eventKindColor(event.kind),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Text(eventWhen(event), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (event.location.isNotBlank()) Text("Miejsce: ${event.location}", fontSize = 14.sp)
                if (event.organizer.isNotBlank()) Text("Organizator: ${event.organizer}", fontSize = 14.sp)
                if (event.categories.isNotBlank()) Text("Kategorie: ${event.categories}", fontSize = 14.sp)
                event.registrationDeadline?.let {
                    Text("Termin zgłoszeń: ${eventWhen(it)}", fontSize = 14.sp)
                }
                if (event.description.isNotBlank()) {
                    Text(event.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                Text(
                    "Zgłoszonych: ${event.entriesCount} · potwierdzonych: ${event.confirmedCount}" +
                        (event.myEntryStatus?.let { " · mój start: ${entryStatusLabel(it)}" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                if (!trainer && event.status == "published") {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        enabled = !model.busy,
                        onClick = { model.confirm(event.id, true) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Będę — potwierdzam udział") }
                    OutlinedButton(
                        enabled = !model.busy,
                        onClick = { model.confirm(event.id, false) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Nie będzie mnie") }
                }
                if (trainer && event.canManage) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" Edytuj")
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(" Usuń", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        DepartureCard(event, trainer && event.canManage, model)

        if (trainer && event.canManage) {
            AddAthletesCard(event, model)
        }

        // „Kto jedzie": zgłoszeni + uczestnicy bez konta (+ odbiorcy dla staffu).
        WhoIsGoing(event, trainer, model)
    }
}

@Composable
private fun AddAthletesCard(event: SportEvent, model: EventsViewModel) {
    var selected by remember(event.id) { mutableStateOf<Set<String>>(emptySet()) }
    val entered = event.entries.map { it.athleteId }.toSet()
    CollapsibleHeader("event-add-athletes-${event.id}", "Zgłoś zawodników", count = model.athletes.size) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Wybrani dostaną powiadomienie personalne i potwierdzą udział w swojej aplikacji.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            if (model.athletes.isEmpty()) {
                Text("Brak zawodników do zgłoszenia.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            model.athletes.forEach { athlete ->
                val already = athlete.userId in entered
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !already) {
                        selected = if (athlete.userId in selected) {
                            selected - athlete.userId
                        } else {
                            selected + athlete.userId
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = already || athlete.userId in selected,
                        onCheckedChange = null,
                        enabled = !already,
                    )
                    Column {
                        Text(athlete.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            listOfNotNull(
                                athlete.weightCategory?.let { "kat. $it" },
                                pl.cksslavia.slavsztanga.util.AthleteGroups.label(athlete.groupNames, athlete.groupName),
                                if (already) "już zgłoszony" else null,
                            ).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            Button(
                enabled = selected.isNotEmpty() && !model.busy,
                onClick = {
                    model.addEntries(event.id, selected.toList())
                    selected = emptySet()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Zgłoś wybranych (${selected.size})") }
        }
    }
    }
}

/**
 * Szczegóły zgłoszonego zawodnika w arkuszu po kliknięciu wiersza listy
 * „Kto jedzie": deklaracje, wynik, edycja startu, cofanie zgłoszenia
 * i plan startu. Lista pokazuje tylko zwarty wiersz (EntryRow).
 */
@Composable
internal fun EntryDetails(event: SportEvent, entry: EventEntry, manage: Boolean, model: EventsViewModel, myId: String? = null) {
    var editing by remember(entry.athleteId) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            entry.place?.let {
                Text(
                    "Miejsce #$it · ",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
            }
            Text(
                entryStatusLabel(entry.status),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (entry.withdrawalRequestedAt != null) {
                Text(
                    " · prośba o cofnięcie",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val category = entry.weightCategory ?: entry.weightCategoryProfile
        if (category != null) {
            Text("Kategoria: $category", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (entry.declaredSnatchKg != null || entry.declaredCleanAndJerkKg != null) {
            Text(
                "Deklaracje: rwanie ${eventKgLabel(entry.declaredSnatchKg)} kg · podrzut ${eventKgLabel(entry.declaredCleanAndJerkKg)} kg",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        if (entry.bodyWeightKg != null) {
            Text(
                "Masa na ważeniu: ${eventKgLabel(entry.bodyWeightKg)} kg",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        if (entry.totalKg != null) {
            Text(
                "Wynik: rwanie ${eventKgLabel(entry.snatchKg)} kg + podrzut ${eventKgLabel(entry.cleanAndJerkKg)} kg = " +
                    "dwubój ${eventKgLabel(entry.totalKg)} kg" +
                    (entry.sinclair?.let { " · Sinclair ${"%.2f".format(PL, it)}" } ?: ""),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            )
        } else {
            Text(
                "Wynik jeszcze nie wpisany.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        if (manage) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth()) {
                Text(if (editing) "Ukryj edycję" else "Edytuj start / wynik")
            }
            if (editing) {
                EntryEditForm(event, entry, model) { editing = false }
            }
        }
        EntryWithdrawalActions(event, entry, manage, myId, model)
        if (event.kind == "competition" && (manage || entry.athleteId == myId)) {
            Spacer(Modifier.height(8.dp))
            StartPlanSection(event.id, entry.athleteId, manage)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryEditForm(
    event: SportEvent,
    entry: EventEntry,
    model: EventsViewModel,
    onDone: () -> Unit,
) {
    fun text(value: Double?): String = value?.toString()?.replace(".", ",") ?: ""
    var status by remember(entry.athleteId) { mutableStateOf(entry.status) }
    var category by remember(entry.athleteId) { mutableStateOf(entry.weightCategory ?: "") }
    var declaredSnatch by remember(entry.athleteId) { mutableStateOf(text(entry.declaredSnatchKg)) }
    var declaredCj by remember(entry.athleteId) { mutableStateOf(text(entry.declaredCleanAndJerkKg)) }
    var bodyWeight by remember(entry.athleteId) { mutableStateOf(text(entry.bodyWeightKg)) }
    var snatch by remember(entry.athleteId) { mutableStateOf(text(entry.snatchKg)) }
    var cj by remember(entry.athleteId) { mutableStateOf(text(entry.cleanAndJerkKg)) }
    var place by remember(entry.athleteId) { mutableStateOf(entry.place?.toString() ?: "") }
    fun parse(raw: String): Double? = raw.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("invited", "confirmed", "registered", "declined", "withdrawn").forEach { value ->
                FilterChip(
                    selected = status == value,
                    onClick = { status = value },
                    label = { Text(entryStatusLabel(value), fontSize = 12.sp) },
                )
            }
        }
        // Kategoria startowa z listy PZPC 2026 dla płci i grupy wiekowej
        // zawodnika w roku zawodów; stara kategoria zostaje jako opcja.
        Text(
            "Kategoria startowa (PZPC 2026)",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val options = WeightCategories.forAthlete(
                entry.sex,
                entry.birthDate,
                event.startsAt.take(4).toIntOrNull()
                    ?: java.time.LocalDate.now().year,
            )
            val allOptions = if (category.isNotBlank() && category !in options) {
                listOf(category) + options
            } else {
                options
            }
            allOptions.forEach { option ->
                FilterChip(
                    selected = category == option,
                    onClick = { category = if (category == option) "" else option },
                    label = { Text("$option kg", fontSize = 12.sp) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = place,
                onValueChange = { place = it.filter(Char::isDigit) },
                label = { Text("Miejsce") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = declaredSnatch,
                onValueChange = { declaredSnatch = it },
                label = { Text("Deklar. rwanie") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = declaredCj,
                onValueChange = { declaredCj = it },
                label = { Text("Deklar. podrzut") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = bodyWeight,
                onValueChange = { bodyWeight = it },
                label = { Text("Masa (kg)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = snatch,
                onValueChange = { snatch = it },
                label = { Text("Rwanie (kg)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = cj,
                onValueChange = { cj = it },
                label = { Text("Podrzut (kg)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Button(
            enabled = !model.busy,
            onClick = {
                model.saveEntry(
                    event.id,
                    entry.athleteId,
                    EntryUpdateBody(
                        status = status,
                        weightCategory = category.trim(),
                        declaredSnatchKg = parse(declaredSnatch),
                        declaredCleanAndJerkKg = parse(declaredCj),
                        bodyWeightKg = parse(bodyWeight),
                        snatchKg = parse(snatch),
                        cleanAndJerkKg = parse(cj),
                        place = place.toIntOrNull(),
                    ),
                )
                onDone()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text("Zapisz start") }
    }
}
