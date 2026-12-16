package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.AddEntriesBody
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.AthleteLite
import pl.cksslavia.slavsztanga.data.ConfirmEntryBody
import pl.cksslavia.slavsztanga.data.EntryUpdateBody
import pl.cksslavia.slavsztanga.data.EventBody
import pl.cksslavia.slavsztanga.data.EventEntry
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SportEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

private val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")

fun eventKindLabel(kind: String): String = when (kind) {
    "competition" -> "Zawody"
    "camp" -> "Zgrupowanie"
    "medical" -> "Badania"
    else -> "Wydarzenie"
}

fun eventStatusLabel(status: String): String = when (status) {
    "draft" -> "Szkic"
    "published" -> "Opublikowane"
    "cancelled" -> "Odwołane"
    "finished" -> "Zakończone"
    else -> status
}

fun entryStatusLabel(status: String): String = when (status) {
    "invited" -> "Zaproszony"
    "confirmed" -> "Potwierdzony"
    "declined" -> "Odrzucony"
    "registered" -> "Zgłoszony"
    "withdrawn" -> "Wycofany"
    else -> status
}

private fun eventWhen(iso: String): String = runCatching {
    Instant.parse(iso).atZone(WARSAW)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale("pl")))
}.getOrDefault(iso)

private fun countdownLabel(iso: String): String? = runCatching {
    val target = Instant.parse(iso).atZone(WARSAW).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(WARSAW), target)
    when {
        days < 0 -> null
        days == 0L -> "dziś"
        days == 1L -> "jutro"
        else -> "za $days dni"
    }
}.getOrNull()

private fun kgLabel(value: Double?): String =
    value?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace(".", ",") } ?: "—"

@HiltViewModel
class EventsViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var events by mutableStateOf<List<SportEvent>>(emptyList())
    var detail by mutableStateOf<SportEvent?>(null)
    var athletes by mutableStateOf<List<AthleteLite>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toasts: SharedFlow<String> = _toasts

    fun load(trainer: Boolean) {
        viewModelScope.launch {
            loading = true
            try {
                events = api.events().events
                if (trainer && athletes.isEmpty()) {
                    athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                }
                error = null
            } catch (e: Exception) {
                error = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun open(id: String) {
        viewModelScope.launch {
            busy = true
            try {
                detail = api.event(id)
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun closeDetail() {
        detail = null
    }

    private fun act(ok: String, block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
                _toasts.tryEmit(ok)
                detail?.id?.let { detail = runCatching { api.event(it) }.getOrDefault(detail) }
                events = runCatching { api.events().events }.getOrDefault(events)
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun confirm(eventId: String, present: Boolean) = act(
        if (present) "Udział potwierdzony. Trener dostał powiadomienie."
        else "Oznaczono brak udziału. Trener dostał powiadomienie.",
    ) { api.confirmEntry(eventId, ConfirmEntryBody(present)) }

    fun create(body: EventBody, onDone: () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val result = api.createEvent(body)
                _toasts.tryEmit(
                    if (result.notified > 0) "Wydarzenie dodane. Powiadomiono ${result.notified} zawodników."
                    else "Wydarzenie dodane.",
                )
                events = runCatching { api.events().events }.getOrDefault(events)
                onDone()
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun addEntries(eventId: String, athleteIds: List<String>) = act(
        "Zgłoszono ${athleteIds.size} zawodników. Dostali powiadomienie personalne.",
    ) { api.addEntries(eventId, AddEntriesBody(athleteIds)) }

    fun saveEntry(eventId: String, athleteId: String, body: EntryUpdateBody) = act(
        "Zapisano start zawodnika.",
    ) { api.updateEntry(eventId, athleteId, body) }
}

@Composable
private fun EventCard(event: SportEvent, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    " ${eventKindLabel(event.kind)} · ${eventStatusLabel(event.status)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                countdownLabel(event.startsAt)?.takeIf { event.status == "published" }?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Text(event.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                eventWhen(event.startsAt) +
                    (if (event.location.isNotBlank()) " · ${event.location}" else "") +
                    (if (event.organizer.isNotBlank()) " · ${event.organizer}" else ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            event.registrationDeadline?.let {
                Text(
                    "Zgłoszenia do ${eventWhen(it)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Text(
                "Zgłoszonych: ${event.entriesCount} · potwierdzonych: ${event.confirmedCount}" +
                    (event.myEntryStatus?.let { " · mój start: ${entryStatusLabel(it)}" } ?: ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    trainer: Boolean,
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    model: EventsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { model.load(trainer) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.toasts.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    var showCreate by remember { mutableStateOf(false) }
    val detail = model.detail

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (detail != null) detail.name else "Zawody i wydarzenia",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (detail != null) model.closeDetail() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            if (detail != null) {
                item { EventDetail(detail, trainer, model) }
            } else {
                if (trainer) {
                    item {
                        Button(
                            onClick = { showCreate = !showCreate },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text(if (showCreate) "Ukryj formularz" else "Nowe wydarzenie")
                        }
                    }
                    if (showCreate) {
                        item { CreateEventForm(model) { showCreate = false } }
                    }
                }
                when {
                    model.loading -> item {
                        Row(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) { CircularProgressIndicator() }
                    }
                    model.error != null -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(model.error ?: "", color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = { model.load(trainer) }) { Text("Spróbuj ponownie") }
                        }
                    }
                    model.events.isEmpty() -> item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Brak zawodów i wydarzeń", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    if (trainer) {
                                        "Dodaj zawody, zgrupowanie albo badania i zgłoś zawodników — dostaną powiadomienie personalne."
                                    } else {
                                        "Gdy trener opublikuje zawody, zobaczysz je tutaj i dostaniesz powiadomienie."
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    else -> {
                        val now = Instant.now()
                        val upcoming = model.events.filter {
                            runCatching { Instant.parse(it.startsAt) }.getOrNull()?.isAfter(now.minusSeconds(86_400)) == true
                        }
                        val past = model.events.filter { it !in upcoming }.reversed()
                        if (upcoming.isNotEmpty()) {
                            item { Text("Nadchodzące", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                            items(upcoming, key = { it.id }) { event ->
                                EventCard(event) { model.open(event.id) }
                            }
                        }
                        if (past.isNotEmpty()) {
                            item { Text("Minione i wyniki", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                            items(past, key = { it.id }) { event ->
                                EventCard(event) { model.open(event.id) }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateEventForm(model: EventsViewModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("competition") }
    var location by remember { mutableStateOf("") }
    var organizer by remember { mutableStateOf("") }
    var categories by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("10:00") }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val pickerState = rememberDatePickerState()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Nowe wydarzenie", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nazwa") },
                placeholder = { Text("Np. Mistrzostwa Śląska U20") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("competition", "camp", "medical", "other").forEach { value ->
                    FilterChip(
                        selected = kind == value,
                        onClick = { kind = value },
                        label = { Text(eventKindLabel(value)) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.weight(1f)) {
                    Text(
                        date?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("pl")))
                            ?: "Wybierz datę",
                    )
                }
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Godzina") },
                    placeholder = { Text("10:00") },
                    modifier = Modifier.weight(0.6f),
                    singleLine = true,
                )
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
                placeholder = { Text("Np. U20 M 65/71 kg") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Button(
                enabled = name.isNotBlank() && date != null && !model.busy,
                onClick = {
                    val parts = time.split(":")
                    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 10
                    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                    val startsAt = date!!.atTime(hour, minute).atZone(WARSAW).toInstant().toString()
                    model.create(
                        EventBody(
                            name = name.trim(),
                            kind = kind,
                            startsAt = startsAt,
                            location = location.trim(),
                            organizer = organizer.trim(),
                            categories = categories.trim(),
                            status = "published",
                            visibility = "all",
                        ),
                        onDone,
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Dodaj i opublikuj")
            }
            Text(
                "Opublikowanie wyśle powiadomienie personalne do wszystkich Twoich zawodników. Szczegóły i zgłoszenia uzupełnisz też w webie.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }

    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showPicker = false
                }) { Text("Wybierz") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Anuluj") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun EventDetail(event: SportEvent, trainer: Boolean, model: EventsViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${eventKindLabel(event.kind)} · ${eventStatusLabel(event.status)}" +
                        (countdownLabel(event.startsAt)?.let { " · $it" } ?: ""),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                Text(eventWhen(event.startsAt), fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
            }
        }

        if (trainer && event.canManage) {
            AddAthletesCard(event, model)
        }

        Text(
            if (event.entries.any { it.totalKg != null }) "Starty i wyniki" else "Zgłoszeni zawodnicy",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
        if (event.entries.isEmpty()) {
            Text(
                if (trainer) "Brak zgłoszeń. Zgłoś zawodników powyżej."
                else "Nikt jeszcze nie został zgłoszony na to wydarzenie.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        }
        event.entries.forEach { entry ->
            EntryCard(event, entry, trainer && event.canManage, model)
        }
    }
}

@Composable
private fun AddAthletesCard(event: SportEvent, model: EventsViewModel) {
    var selected by remember(event.id) { mutableStateOf<Set<String>>(emptySet()) }
    val entered = event.entries.map { it.athleteId }.toSet()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Zgłoś zawodników", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                                athlete.groupName,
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

@Composable
private fun EntryCard(event: SportEvent, entry: EventEntry, manage: Boolean, model: EventsViewModel) {
    var editing by remember(entry.athleteId) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                entry.place?.let {
                    Text(
                        "#$it ",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                    )
                }
                Text(entry.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    entryStatusLabel(entry.status),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val category = entry.weightCategory ?: entry.weightCategoryProfile
            if (category != null) {
                Text("Kategoria: $category", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            if (entry.declaredSnatchKg != null || entry.declaredCleanAndJerkKg != null) {
                Text(
                    "Deklaracje: rwanie ${kgLabel(entry.declaredSnatchKg)} kg · podrzut ${kgLabel(entry.declaredCleanAndJerkKg)} kg",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (entry.bodyWeightKg != null) {
                Text(
                    "Masa na ważeniu: ${kgLabel(entry.bodyWeightKg)} kg",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (entry.totalKg != null) {
                Text(
                    "Wynik: rwanie ${kgLabel(entry.snatchKg)} kg + podrzut ${kgLabel(entry.cleanAndJerkKg)} kg = " +
                        "dwubój ${kgLabel(entry.totalKg)} kg" +
                        (entry.sinclair?.let { " · Sinclair ${"%.2f".format(Locale("pl"), it)}" } ?: ""),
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
        }
    }
}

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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("Kategoria") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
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
