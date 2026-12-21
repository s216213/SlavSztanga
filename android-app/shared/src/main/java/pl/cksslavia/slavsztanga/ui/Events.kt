package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SportEvent
import pl.cksslavia.slavsztanga.util.EventCalendar
import pl.cksslavia.slavsztanga.widget.WidgetCache
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

private val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
private val PL = Locale.forLanguageTag("pl")

fun eventKindLabel(kind: String): String = when (kind) {
    "competition" -> "Zawody"
    "camp" -> "Zgrupowanie"
    "medical" -> "Badania"
    else -> "Wydarzenie"
}

/** Kolor typu wydarzenia — kropki w siatce kalendarza i pasek na karcie dnia. */
@Composable
fun eventKindColor(kind: String): Color = when (kind) {
    "competition" -> MaterialTheme.colorScheme.primary
    "camp" -> campColor()
    "medical" -> infoColor()
    else -> warningColor()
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
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", PL))
}.getOrDefault(iso)

private fun eventTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(WARSAW)
        .format(DateTimeFormatter.ofPattern("HH:mm", PL))
}.getOrDefault("")

private fun dayTitle(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", PL))
        .replaceFirstChar { it.titlecase(PL) }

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
class EventsViewModel @Inject constructor(
    private val api: SlavApi,
    private val offline: pl.cksslavia.slavsztanga.data.OfflineStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var fromCache by mutableStateOf(false)
    var events by mutableStateOf<List<SportEvent>>(emptyList())
    var detail by mutableStateOf<SportEvent?>(null)
    var athletes by mutableStateOf<List<AthleteLite>>(emptyList())
    var myId by mutableStateOf<String?>(null)
    var groups by mutableStateOf<List<GroupLite>>(emptyList())
    var loading by mutableStateOf(true)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toasts: SharedFlow<String> = _toasts

    fun load(trainer: Boolean) {
        viewModelScope.launch {
            loading = true
            try {
                myId = runCatching { api.me().user.id }.getOrNull()
                val fresh = api.events()
                offline.write("events", fresh)
                fromCache = false
                events = fresh.events
                saveNextEventToWidget()
                if (trainer && athletes.isEmpty()) {
                    athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                }
                if (trainer && groups.isEmpty()) {
                    groups = runCatching { api.groups() }.getOrDefault(emptyList())
                }
                error = null
            } catch (e: Exception) {
                // Kalendarz zawodów offline z ostatniego pobrania.
                val hit = offline.read(
                    "events",
                    pl.cksslavia.slavsztanga.data.EventList::class.java,
                )
                if (hit != null) {
                    fromCache = true
                    events = hit.value.events
                    saveNextEventToWidget()
                    error = null
                } else {
                    error = ApiErrors.message(e)
                }
            } finally {
                loading = false
            }
        }
    }

    /** Najbliższe opublikowane zawody trafiają do widgetu ekranu głównego. */
    private fun saveNextEventToWidget() {
        val today = LocalDate.now(WARSAW).toString()
        val next = events
            .filter { it.status == "published" && it.startsAt.take(10) >= today }
            .minByOrNull { it.startsAt }
        WidgetCache.saveEvent(context, next?.name, next?.startsAt)
    }

    fun refresh(trainer: Boolean) {
        viewModelScope.launch {
            refreshing = true
            try {
                val fresh = api.events()
                offline.write("events", fresh)
                fromCache = false
                events = fresh.events
                saveNextEventToWidget()
                if (trainer) {
                    athletes = runCatching { api.athletes() }.getOrDefault(athletes)
                    groups = runCatching { api.groups() }.getOrDefault(groups)
                }
                error = null
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                refreshing = false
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
                    when {
                        body.status == "draft" -> "Szkic zapisany. Zawodnicy go nie widzą."
                        result.notified > 0 ->
                            "Wydarzenie dodane. Powiadomiono ${result.notified} zawodników."
                        else -> "Wydarzenie dodane."
                    },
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

    fun update(id: String, body: EventBody, onDone: () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val result = api.updateEvent(id, body)
                _toasts.tryEmit(
                    if (result.notified > 0) {
                        "Zapisano zmiany. Powiadomiono ${result.notified} zawodników."
                    } else {
                        "Zapisano zmiany wydarzenia."
                    },
                )
                events = runCatching { api.events().events }.getOrDefault(events)
                if (detail?.id == id) {
                    detail = runCatching { api.event(id) }.getOrDefault(detail)
                }
                onDone()
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun delete(id: String, onDone: () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.deleteEvent(id)
                _toasts.tryEmit("Wydarzenie odwołane i usunięte z kalendarza.")
                if (detail?.id == id) detail = null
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
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.width(5.dp).height(56.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(eventKindColor(event.kind)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = eventKindColor(event.kind),
                        modifier = Modifier.size(18.dp),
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
                Text(
                    event.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textDecoration = if (event.status == "cancelled") TextDecoration.LineThrough else null,
                )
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
}

/** Siatka kalendarza miesiąca z kropkami typów wydarzeń. */
@Composable
private fun CalendarGrid(
    month: YearMonth,
    events: List<SportEvent>,
    selectedDay: LocalDate?,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now(WARSAW) }
    val byDay = remember(events) { EventCalendar.eventsByDay(events) }
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMonthChange(month.minusMonths(1))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Poprzedni miesiąc")
                }
                Text(
                    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", PL))
                        .replaceFirstChar { it.titlecase(PL) },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                if (month != YearMonth.from(today)) {
                    TextButton(onClick = { onMonthChange(YearMonth.from(today)) }) {
                        Text("Dziś", fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMonthChange(month.plusMonths(1))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Następny miesiąc")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { label ->
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val forward = targetState.isAfter(initialState)
                    val enter = fadeIn() + slideInHorizontally { if (forward) it / 4 else -it / 4 }
                    val exit = fadeOut() + slideOutHorizontally { if (forward) -it / 4 else it / 4 }
                    enter togetherWith exit
                },
                label = "calendarMonth",
            ) { shownMonth ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EventCalendar.monthGrid(shownMonth).chunked(7).forEach { week ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            week.forEach { day ->
                                val inMonth = YearMonth.from(day) == shownMonth
                                val isToday = day == today
                                val isSelected = day == selectedDay
                                val dayEvents = byDay[day].orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        dayEvents.isNotEmpty() ->
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        else -> Color.Transparent
                                    },
                                    border = when {
                                        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                        isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        else -> null
                                    },
                                    modifier = Modifier.weight(1f).aspectRatio(0.92f)
                                        .alpha(if (inMonth) 1f else 0.38f)
                                        .clickable {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                            onDayClick(day)
                                        }
                                        .semantics {
                                            contentDescription = dayTitle(day) +
                                                if (dayEvents.isEmpty()) {
                                                    ", brak wydarzeń"
                                                } else {
                                                    ", wydarzeń: ${dayEvents.size}"
                                                }
                                        },
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().padding(vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            "${day.dayOfMonth}",
                                            fontSize = 14.sp,
                                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isToday) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            EventCalendar.kindsOnDay(dayEvents).forEach { kind ->
                                                Box(
                                                    Modifier.size(6.dp).clip(CircleShape)
                                                        .background(eventKindColor(kind)),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                listOf("competition", "camp", "medical", "other").forEach { kind ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier.size(7.dp).clip(CircleShape)
                                .background(eventKindColor(kind)),
                        )
                        Text(
                            eventKindLabel(kind),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    trainer: Boolean,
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
    var month by remember { mutableStateOf(YearMonth.now(WARSAW)) }
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    var formDay by remember { mutableStateOf<LocalDate?>(null) }
    var editing by remember { mutableStateOf<SportEvent?>(null) }
    var deleting by remember { mutableStateOf<SportEvent?>(null) }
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
                    if (detail != null) {
                        IconButton(onClick = { model.closeDetail() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz do kalendarza")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = model.refreshing,
            onRefresh = { model.refresh(trainer) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                if (detail != null) {
                    item {
                        EventDetail(
                            detail,
                            trainer,
                            model,
                            onEdit = { editing = detail },
                            onDelete = { deleting = detail },
                        )
                    }
                } else {
                    item {
                        CalendarGrid(
                            month = month,
                            events = model.events,
                            selectedDay = selectedDay,
                            onMonthChange = { month = it },
                            onDayClick = { day ->
                                selectedDay = day
                                if (YearMonth.from(day) != month) month = YearMonth.from(day)
                            },
                        )
                    }
                    if (trainer) {
                        item {
                            Button(
                                onClick = { formDay = selectedDay ?: LocalDate.now(WARSAW) },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Text(" Nowe wydarzenie", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    when {
                        model.loading -> items(3) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth().height(92.dp),
                            ) {}
                        }
                        model.error != null -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(model.error ?: "", color = MaterialTheme.colorScheme.error)
                                OutlinedButton(onClick = { model.load(trainer) }) {
                                    Text("Spróbuj ponownie")
                                }
                            }
                        }
                        else -> {
                            val upcoming = EventCalendar.upcoming(model.events)
                            val past = EventCalendar.past(model.events)
                            if (upcoming.isEmpty() && past.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                "Brak zawodów i wydarzeń",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                            )
                                            Text(
                                                if (trainer) {
                                                    "Kliknij dzień w kalendarzu i dodaj zawody, zgrupowanie albo badania — zawodnicy dostaną powiadomienie personalne."
                                                } else {
                                                    "Gdy trener opublikuje zawody, zobaczysz je w kalendarzu i dostaniesz powiadomienie."
                                                },
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp,
                                            )
                                            if (trainer) {
                                                Button(
                                                    onClick = { formDay = LocalDate.now(WARSAW) },
                                                    modifier = Modifier.height(46.dp),
                                                ) {
                                                    Icon(Icons.Filled.Add, contentDescription = null)
                                                    Text(" Dodaj wydarzenie", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (upcoming.isNotEmpty()) {
                                item {
                                    Text("Nadchodzące", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                                items(upcoming, key = { it.id }) { event ->
                                    EventCard(event) { model.open(event.id) }
                                }
                            }
                            if (past.isNotEmpty()) {
                                item {
                                    Text("Minione i wyniki", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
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

    selectedDay?.let { day ->
        DaySheet(
            day = day,
            events = EventCalendar.eventsOnDay(model.events, day),
            trainer = trainer,
            busy = model.busy,
            onDismiss = { selectedDay = null },
            onOpen = { event ->
                selectedDay = null
                model.open(event.id)
            },
            onCreate = {
                formDay = day
                selectedDay = null
            },
            onEdit = { event ->
                editing = event
                selectedDay = null
            },
            onDelete = { event -> deleting = event },
            onConfirm = { event, present -> model.confirm(event.id, present) },
        )
    }

    formDay?.let { day ->
        EventFormSheet(
            initialDay = day,
            existing = null,
            groups = model.groups,
            busy = model.busy,
            onDismiss = { formDay = null },
            onSave = { body -> model.create(body) { formDay = null } },
        )
    }

    editing?.let { event ->
        EventFormSheet(
            initialDay = EventCalendar.eventDay(event) ?: LocalDate.now(WARSAW),
            existing = event,
            groups = model.groups,
            busy = model.busy,
            onDismiss = { editing = null },
            onSave = { body -> model.update(event.id, body) { editing = null } },
        )
    }

    deleting?.let { event ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Odwołać i usunąć wydarzenie?") },
            text = {
                Text(
                    "„${event.name}” zniknie z kalendarza. " +
                        "Odbiorcy dostaną powiadomienie o odwołaniu.",
                )
            },
            confirmButton = {
                Button(
                    enabled = !model.busy,
                    onClick = { model.delete(event.id) { deleting = null } },
                ) { Text("Odwołaj i usuń") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Anuluj") }
            },
        )
    }
}

/** Arkusz dnia: wydarzenia klikniętego dnia + tworzenie nowego (trener). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(
    day: LocalDate,
    events: List<SportEvent>,
    trainer: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onOpen: (SportEvent) -> Unit,
    onCreate: () -> Unit,
    onEdit: (SportEvent) -> Unit,
    onDelete: (SportEvent) -> Unit,
    onConfirm: (SportEvent, Boolean) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(dayTitle(day), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(
                    when {
                        events.isEmpty() -> "Brak wydarzeń tego dnia."
                        events.size == 1 -> "1 wydarzenie"
                        else -> "${events.size} wydarzeń"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            events.forEach { event ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(event) },
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier.width(5.dp).height(44.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(eventKindColor(event.kind)),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    event.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    textDecoration = if (event.status == "cancelled") {
                                        TextDecoration.LineThrough
                                    } else {
                                        null
                                    },
                                )
                                Text(
                                    "${eventKindLabel(event.kind)} · ${eventTime(event.startsAt)}" +
                                        (if (event.location.isNotBlank()) " · ${event.location}" else "") +
                                        " · ${eventStatusLabel(event.status)}" +
                                        (countdownLabel(event.startsAt)
                                            ?.takeIf { event.status == "published" }
                                            ?.let { " · $it" } ?: ""),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    "Zgłoszonych: ${event.entriesCount} · potwierdzonych: ${event.confirmedCount}" +
                                        (event.myEntryStatus?.let {
                                            " · mój start: ${entryStatusLabel(it)}"
                                        } ?: ""),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                )
                            }
                            if (trainer && event.canManage) {
                                IconButton(onClick = { onEdit(event) }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edytuj wydarzenie")
                                }
                                IconButton(onClick = { onDelete(event) }, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Usuń wydarzenie",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                        if (!trainer && event.status == "published") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !busy,
                                    onClick = { onConfirm(event, true) },
                                    modifier = Modifier.weight(1f).height(46.dp),
                                ) { Text("Będę", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = { onConfirm(event, false) },
                                    modifier = Modifier.weight(1f).height(46.dp),
                                ) { Text("Nie będzie mnie") }
                            }
                        }
                    }
                }
            }
            if (trainer) {
                Button(
                    onClick = onCreate,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" Utwórz wydarzenie tego dnia", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Formularz tworzenia/edycji wydarzenia w arkuszu dolnym (modal). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventFormSheet(
    initialDay: LocalDate,
    existing: SportEvent?,
    groups: List<GroupLite>,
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
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "published") }
    var triedSave by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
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
    val valid = name.isNotBlank() && parsedTime != null &&
        (deadline == null || !deadline!!.isAfter(date)) &&
        (visibility != "group" || groupId != null)

    fun buildBody(saveStatus: String): EventBody {
        val startsAt = date.atTime(parsedTime ?: LocalTime.of(10, 0))
            .atZone(WARSAW).toInstant().toString()
        return EventBody(
            name = name.trim(),
            kind = kind,
            startsAt = startsAt,
            endsAt = existing?.endsAt,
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
        )
    }

    ModalBottomSheet(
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
                placeholder = { Text("Np. U20 M 65/71 kg") },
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
                    "selected" to "Tylko zgłoszeni",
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

@Composable
private fun EventDetail(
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
            EntryCard(event, entry, trainer && event.canManage, model, model.myId)
        }
    }
}

@Composable
private fun AddAthletesCard(event: SportEvent, model: EventsViewModel) {
    var selected by remember(event.id) { mutableStateOf<Set<String>>(emptySet()) }
    val entered = event.entries.map { it.athleteId }.toSet()
    Surface(
        shape = RoundedCornerShape(20.dp),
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
private fun EntryCard(event: SportEvent, entry: EventEntry, manage: Boolean, model: EventsViewModel, myId: String? = null) {
    var editing by remember(entry.athleteId) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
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
            if (event.kind == "competition" && (manage || entry.athleteId == myId)) {
                Spacer(Modifier.height(8.dp))
                StartPlanSection(event.id, entry.athleteId, manage)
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
