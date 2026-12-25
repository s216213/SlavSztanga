package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import pl.cksslavia.slavsztanga.data.AthleteLite
import pl.cksslavia.slavsztanga.data.EventBody
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.SportEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Formularz tworzenia/edycji wydarzenia w arkuszu dolnym (modal). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventFormSheet(
    initialDay: LocalDate,
    existing: SportEvent?,
    groups: List<GroupLite>,
    athletes: List<AthleteLite>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (EventBody) -> Unit,
) {
    val existingStart = existing?.let {
        runCatching { Instant.parse(it.startsAt).atZone(WARSAW) }.getOrNull()
    }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: "competition") }
    var date by remember(existing?.id) {
        mutableStateOf(existingStart?.toLocalDate() ?: initialDay)
    }
    var endDate by remember(existing?.id) {
        mutableStateOf(
            existing?.endsAt?.let {
                runCatching { Instant.parse(it).atZone(WARSAW).toLocalDate() }.getOrNull()
            },
        )
    }
    var time by remember(existing?.id) {
        mutableStateOf(
            existingStart?.format(DateTimeFormatter.ofPattern("HH:mm", PL)) ?: "10:00",
        )
    }
    var deadline by remember(existing?.id) {
        mutableStateOf(
            existing?.registrationDeadline?.let {
                runCatching { Instant.parse(it).atZone(WARSAW).toLocalDate() }.getOrNull()
            },
        )
    }
    var location by remember(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var organizer by remember(existing?.id) { mutableStateOf(existing?.organizer ?: "") }
    var categories by remember(existing?.id) { mutableStateOf(existing?.categories ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var visibility by remember(existing?.id) { mutableStateOf(existing?.visibility ?: "all") }
    var groupId by remember(existing?.id) { mutableStateOf(existing?.groupId) }
    // Odbiorcy „Tylko wybrani"; przy edycji wstępnie z detail (staff).
    var audienceIds by remember(existing?.id) {
        mutableStateOf(existing?.audience.orEmpty().map { it.athleteId }.toSet())
    }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "published") }
    var triedSave by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var pickingDeadline by remember { mutableStateOf(false) }

    val parsedTime = remember(time) {
        runCatching { LocalTime.parse(time.trim()) }.getOrNull()
    }
    val nameError = if (triedSave && name.isBlank()) "Podaj nazwę wydarzenia." else null
    val timeError = if (triedSave && parsedTime == null) {
        "Godzina w formacie GG:MM, np. 10:00."
    } else {
        null
    }
    val deadlineError = if (triedSave && deadline != null && deadline!!.isAfter(date)) {
        "Termin zgłoszeń nie może być po dniu wydarzenia."
    } else {
        null
    }
    val groupError = if (triedSave && visibility == "group" && groupId == null) {
        "Wybierz grupę dla widoczności grupowej."
    } else {
        null
    }
    val audienceError = if (triedSave && visibility == "selected" && audienceIds.isEmpty()) {
        "Wybierz co najmniej jednego odbiorcę."
    } else null
    val endDateError = if (triedSave && kind == "competition" &&
        endDate != null && endDate!!.isBefore(date)
    ) {
        "Data do nie może być przed datą od."
    } else {
        null
    }
    val valid = name.isNotBlank() && (kind == "competition" || parsedTime != null) &&
        (kind != "competition" || endDate == null || !endDate!!.isBefore(date)) &&
        (deadline == null || !deadline!!.isAfter(date)) &&
        (visibility != "group" || groupId != null) &&
        (visibility != "selected" || audienceIds.isNotEmpty())

    fun buildBody(saveStatus: String): EventBody {
        // Zawody całodniowe, mogą być kilkudniowe: data od–do (północe).
        val startsAt = if (kind == "competition") {
            date.atStartOfDay(WARSAW).toInstant().toString()
        } else {
            date.atTime(parsedTime ?: LocalTime.of(10, 0))
                .atZone(WARSAW).toInstant().toString()
        }
        return EventBody(
            name = name.trim(),
            kind = kind,
            startsAt = startsAt,
            endsAt = if (kind == "competition") {
                endDate?.atStartOfDay(WARSAW)?.toInstant()?.toString() ?: ""
            } else {
                existing?.endsAt
            },
            location = location.trim(),
            organizer = organizer.trim(),
            description = description.trim(),
            url = existing?.url ?: "",
            // Pusty string czyści termin w backendzie (null byłby pominięty przez Gson).
            registrationDeadline = deadline
                ?.atTime(23, 59)?.atZone(WARSAW)?.toInstant()?.toString() ?: "",
            categories = categories.trim(),
            status = saveStatus,
            visibility = visibility,
            groupId = if (visibility == "group") groupId else existing?.groupId,
            audienceAthleteIds = if (visibility == "selected") audienceIds.toList() else emptyList(),
        )
    }

    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (existing == null) "Nowe wydarzenie" else "Edytuj wydarzenie",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                )
                Text(
                    dayTitle(date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nazwa") },
                placeholder = { Text("Np. Mistrzostwa Śląska U20") },
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Text("Typ wydarzenia", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("competition", "camp").chunked(2).forEach { rowKinds ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowKinds.forEach { value ->
                            FilterChip(
                                selected = kind == value,
                                onClick = { kind = value },
                                label = { Text(eventKindLabel(value)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("medical", "other").forEach { value ->
                        FilterChip(
                            selected = kind == value,
                            onClick = { kind = value },
                            label = { Text(eventKindLabel(value)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedButton(
                    onClick = { pickingDate = true },
                    modifier = Modifier.weight(1.4f).height(56.dp),
                ) {
                    Text(date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", PL)))
                }
                if (kind != "competition") {
                    OutlinedTextField(
                        value = time,
                        onValueChange = { time = it },
                        label = { Text("Godzina") },
                        placeholder = { Text("10:00") },
                        isError = timeError != null,
                        supportingText = timeError?.let { { Text(it) } },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
            if (kind == "competition") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { pickingEndDate = true },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Text(
                            endDate?.let {
                                "Do ${it.format(DateTimeFormatter.ofPattern("d MMM yyyy", PL))}"
                            } ?: "Data do (kilkudniowe)",
                        )
                    }
                    if (endDate != null) {
                        TextButton(onClick = { endDate = null }) { Text("Jeden dzień") }
                    }
                }
                endDateError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Text(
                    "Zawody całodniowe, mogą być kilkudniowe. Ważenie i wyjazd " +
                        "względem pierwszego dnia; godzinę wyjazdu ustawisz tydzień przed.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { pickingDeadline = true },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text(
                        deadline?.let {
                            "Zgłoszenia do ${it.format(DateTimeFormatter.ofPattern("d MMM yyyy", PL))}"
                        } ?: "Termin zgłoszeń (opcjonalnie)",
                    )
                }
                if (deadline != null) {
                    TextButton(onClick = { deadline = null }) { Text("Wyczyść") }
                }
            }
            deadlineError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Miejsce") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = organizer,
                onValueChange = { organizer = it },
                label = { Text("Organizator") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = categories,
                onValueChange = { categories = it },
                label = { Text("Kategorie wagowe / wiekowe") },
                placeholder = { Text("Np. U20 M 65/70 kg") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Opis") },
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
            Text("Widoczność", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to "Wszyscy zawodnicy",
                    "group" to "Grupa",
                    "selected" to "Tylko wybrani",
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = visibility == value,
                        onClick = { visibility = value },
                        label = { Text(label, fontSize = 12.sp) },
                    )
                }
            }
            if (visibility == "group") {
                if (groups.isEmpty()) {
                    Text(
                        "Brak grup. Utwórz grupę w webie albo wybierz inną widoczność.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        groups.chunked(2).forEach { rowGroups ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowGroups.forEach { group ->
                                    FilterChip(
                                        selected = groupId == group.id,
                                        onClick = { groupId = group.id },
                                        label = { Text(group.name) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowGroups.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                groupError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
            if (visibility == "selected") {
                AthleteAudiencePicker(
                    athletes = athletes,
                    selected = audienceIds,
                    error = audienceError,
                    onToggle = { athleteId ->
                        audienceIds = if (athleteId in audienceIds) {
                            audienceIds - athleteId
                        } else {
                            audienceIds + athleteId
                        }
                    },
                )
            }
            if (existing != null) {
                Text("Status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("draft", "published", "cancelled", "finished").forEach { value ->
                        FilterChip(
                            selected = status == value,
                            onClick = { status = value },
                            label = { Text(eventStatusLabel(value), fontSize = 12.sp) },
                        )
                    }
                }
            }
            Button(
                enabled = !busy,
                onClick = {
                    triedSave = true
                    if (valid) {
                        onSave(buildBody(if (existing == null) "published" else status))
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text(
                    when {
                        busy -> "Zapisywanie…"
                        existing == null -> "Dodaj i opublikuj"
                        else -> "Zapisz zmiany"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            if (existing == null) {
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        triedSave = true
                        if (valid) onSave(buildBody("draft"))
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Zapisz jako szkic") }
            }
            Text(
                "Opublikowanie wyśle powiadomienie personalne tylko do odbiorców wydarzenia. " +
                    "Szkic widzą wyłącznie trenerzy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }

    if (pickingDate) {
        EventDatePicker(
            initial = date,
            onDismiss = { pickingDate = false },
            onPick = {
                date = it
                pickingDate = false
            },
        )
    }
    if (pickingEndDate) {
        EventDatePicker(
            initial = endDate ?: date,
            onDismiss = { pickingEndDate = false },
            onPick = {
                endDate = it
                pickingEndDate = false
            },
        )
    }
    if (pickingDeadline) {
        EventDatePicker(
            initial = deadline ?: date,
            onDismiss = { pickingDeadline = false },
            onPick = {
                deadline = it
                pickingDeadline = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDatePicker(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                } ?: onDismiss()
            }) { Text("Wybierz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        },
    ) {
        DatePicker(state = pickerState)
    }
}
