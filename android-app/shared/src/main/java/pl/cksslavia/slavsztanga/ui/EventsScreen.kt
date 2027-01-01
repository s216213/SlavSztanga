package pl.cksslavia.slavsztanga.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.data.SportEvent
import pl.cksslavia.slavsztanga.util.EventCalendar
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    trainer: Boolean,
    bottomBar: @Composable () -> Unit = {},
    model: EventsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { model.load(trainer) }
    val (calendarOpen, toggleCalendar) = rememberSectionOpen("events-calendar")
    val (upcomingOpen, toggleUpcoming) = rememberSectionOpen("events-upcoming")
    val (pastOpen, togglePast) = rememberSectionOpen("events-past")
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
    // Wstecz z detalu wydarzenia wraca do kalendarza, nie zamyka apki.
    BackHandler(enabled = detail != null) { model.closeDetail() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = if (trainer) androidx.compose.material3.ScaffoldDefaults.contentWindowInsets else nestedAboveBottomBarInsets(),
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                modifier = Modifier.premiumBarEdge(top = false),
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
                        IconButton(onClick = { model.closeDetail() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz do kalendarza")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = premiumBarContainerColor(),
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
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                if (detail != null) {
                    item {
                        EventDetail(
                            detail,
                            trainer,
                            model,
                            onEdit = { model.openForEdit(detail) { editing = it } },
                            onDelete = { deleting = detail },
                        )
                    }
                } else {
                    item {
                        CollapsibleHeaderRow(calendarOpen, toggleCalendar, "Kalendarz", count = model.events.size)
                    }
                    if (calendarOpen) item {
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
                                                    modifier = Modifier.height(48.dp),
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
                                    CollapsibleHeaderRow(upcomingOpen, toggleUpcoming, "Nadchodzące", count = upcoming.size)
                                }
                                if (upcomingOpen) items(upcoming, key = { it.id }) { event ->
                                    EventCard(event) { model.open(event.id) }
                                }
                            }
                            if (past.isNotEmpty()) {
                                item {
                                    CollapsibleHeaderRow(pastOpen, togglePast, "Minione i wyniki", count = past.size)
                                }
                                if (pastOpen) items(past, key = { it.id }) { event ->
                                    EventCard(event) { model.open(event.id) }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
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
                selectedDay = null
                model.openForEdit(event) { editing = it }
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
            athletes = model.athletes,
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
            athletes = model.athletes,
            busy = model.busy,
            onDismiss = { editing = null },
            onSave = { body -> model.update(event.id, body) { editing = null } },
        )
    }

    deleting?.let { event ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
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
                    shadowElevation = premiumCardElevation(),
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
                                IconButton(onClick = { onEdit(event) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edytuj wydarzenie")
                                }
                                IconButton(onClick = { onDelete(event) }, modifier = Modifier.size(48.dp)) {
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
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) { Text("Będę", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = { onConfirm(event, false) },
                                    modifier = Modifier.weight(1f).height(48.dp),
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
