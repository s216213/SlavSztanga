package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.MessageResult
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.data.PlanRequestBody
import pl.cksslavia.slavsztanga.data.PresenceBody
import pl.cksslavia.slavsztanga.data.QuestionBody
import pl.cksslavia.slavsztanga.data.ReadBody
import pl.cksslavia.slavsztanga.data.ReminderBody
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.WellbeingBody
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.push.NotificationDeepLink
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class InboxViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    // Rola tej skrzynki: "athlete" w apce zawodnika, "coach" w apce trenera.
    // Ustawiana przez load(audience = ...) z InboxScreen/NotificationBell.
    var audience by mutableStateOf("athlete")
        private set
    var items by mutableStateOf<List<NotificationRow>>(emptyList())
    var loading by mutableStateOf(true)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var info by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    // Licznik z backendu dla bieżącej roli; null (starszy backend) = licz z listy.
    private var serverUnread by mutableStateOf<Int?>(null)

    val unreadCount: Int get() = serverUnread ?: items.count { it.readAt == null }

    fun load(refresh: Boolean = false, audience: String? = null) {
        val requested = audience ?: this.audience
        if (requested != this.audience) {
            // Zmiana roli: nie pokazuj ani nie licz powiadomień poprzedniej.
            this.audience = requested
            items = emptyList()
            serverUnread = null
        }
        viewModelScope.launch {
            if (refresh) refreshing = true else loading = true
            try {
                val result = api.notifications(requested)
                if (this@InboxViewModel.audience == requested) {
                    // Defensywnie odfiltruj drugą rolę, gdyby backend zignorował
                    // parametr; wiersze bez audience (starszy backend) zostają.
                    items = result.notifications.filter { it.audience == null || it.audience == requested }
                    serverUnread = result.unread?.let { if (requested == "coach") it.coach else it.athlete }
                    error = null
                }
            } catch (_: Exception) {
                if (this@InboxViewModel.audience == requested) {
                    error = "Nie udało się wczytać powiadomień."
                }
            } finally {
                if (this@InboxViewModel.audience == requested) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            runCatching { api.readNotifications(ReadBody(audience = audience)) }.getOrNull()
            serverUnread = 0
            val now = Instant.now().toString()
            items = items.map { it.copy(readAt = it.readAt ?: now) }
        }
    }

    fun markRead(item: NotificationRow) {
        if (item.readAt != null) return
        serverUnread = serverUnread?.minus(1)?.coerceAtLeast(0)
        items = items.map { if (it.id == item.id) it.copy(readAt = Instant.now().toString()) else it }
        viewModelScope.launch { runCatching { api.readNotifications(ReadBody(listOf(item.id))) }.getOrNull() }
    }

    /** Usuwa lokalnie od razu; zwraca true, gdy backend potwierdził (Cofnij = restore). */
    suspend fun delete(item: NotificationRow): Boolean {
        if (item.readAt == null) serverUnread = serverUnread?.minus(1)?.coerceAtLeast(0)
        items = items.filterNot { it.id == item.id }
        return try {
            api.deleteNotification(item.id)
            true
        } catch (e: Exception) {
            error = ApiErrors.message(e)
            load()
            false
        }
    }

    fun restore(item: NotificationRow) {
        viewModelScope.launch {
            try {
                api.restoreNotification(item.id)
                load()
            } catch (e: Exception) {
                error = ApiErrors.message(e)
            }
        }
    }

    fun deleteRead(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            try {
                val result = api.deleteReadNotifications(audience)
                items = items.filter { it.readAt == null }
                onDone(result.deleted)
            } catch (e: Exception) {
                error = ApiErrors.message(e)
            }
        }
    }

    fun reply(athleteId: String, body: String, onDone: (String) -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val result = api.reminder(ReminderBody(athleteId = athleteId, title = "Odpowiedź trenera", body = body))
                onDone("Odpowiedź wysłana. " + ApiErrors.pushNote(result))
            } catch (e: Exception) {
                error = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }

    private fun send(block: suspend () -> MessageResult, ok: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            info = null
            error = null
            try {
                val result = block()
                info = ok + ApiErrors.pushNote(result)
            } catch (e: Exception) {
                error = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }

    fun requestPlan() = send({ api.planRequest(PlanRequestBody()) }, "Prośba o plan wysłana do trenera.")
    fun presence(present: Boolean) = send(
        { api.presence(PresenceBody(present)) },
        if (present) "Trener wie, że będziesz." else "Trener wie, że Cię nie będzie.",
    )
    fun wellbeing(note: String) = send({ api.wellbeing(WellbeingBody(note = note)) }, "Zgłoszenie wysłane do trenera.")
    fun question(body: String) = send({ api.question(QuestionBody(body)) }, "Pytanie wysłane do trenera.")
}

private val requestKinds = setOf("plan_request", "presence", "wellbeing", "question")

private fun kindIcon(kind: String): ImageVector = when {
    kind == "plan_request" -> Icons.AutoMirrored.Filled.EventNote
    kind == "presence" -> Icons.Filled.EventAvailable
    kind == "wellbeing" -> Icons.Filled.HealthAndSafety
    kind == "question" -> Icons.AutoMirrored.Filled.Chat
    kind == "announcement" -> Icons.Filled.Campaign
    kind == "reminder" || kind == "plan_tomorrow" -> Icons.Filled.Schedule
    kind == "plan" -> Icons.Filled.FitnessCenter
    kind == "achievement" || kind == "club_record" -> Icons.Filled.EmojiEvents
    kind == "weekly_summary" -> Icons.Filled.Summarize
    kind.startsWith("event_") || kind == "start_plan" -> Icons.Filled.EmojiEvents
    kind == "readiness_alert" -> Icons.Filled.HealthAndSafety
    kind == "progression" -> Icons.Filled.FitnessCenter
    kind == "test" -> Icons.Filled.NotificationsActive
    else -> Icons.Filled.Notifications
}

@Composable
private fun kindColor(kind: String): Color = when {
    kind == "plan_request" -> MaterialTheme.colorScheme.primary
    kind == "presence" -> successColor()
    kind == "wellbeing" -> warningColor()
    kind == "question" -> infoColor()
    kind == "announcement" -> campColor()
    kind == "achievement" || kind.startsWith("event_") || kind == "start_plan" -> warningColor()
    kind == "readiness_alert" -> MaterialTheme.colorScheme.error
    kind == "progression" -> successColor()
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun kindLabel(kind: String): String = when (kind) {
    "plan_request" -> "Prośba o plan"
    "presence" -> "Obecność"
    "wellbeing" -> "Samopoczucie"
    "question" -> "Pytanie"
    "announcement" -> "Ogłoszenie"
    "reminder" -> "Przypomnienie"
    "plan" -> "Nowy plan"
    "plan_tomorrow" -> "Plan na jutro"
    "comment" -> "Komentarz trenera"
    "achievement" -> "Osiągnięcie"
    "club_record" -> "Rekord klubu"
    "weekly_summary" -> "Podsumowanie tygodnia"
    "test" -> "Test powiadomień"
    "start_plan" -> "Plan startu"
    "readiness_alert" -> "Alert gotowości"
    "progression" -> "Progresja"
    else -> if (kind.startsWith("event_")) "Zawody" else "Powiadomienie"
}

private val warsaw: ZoneId = ZoneId.of("Europe/Warsaw")

fun relativeTimePl(createdAt: String, now: Instant = Instant.now()): String {
    val instant = runCatching { Instant.parse(createdAt) }.getOrNull() ?: return ""
    val minutes = (now.epochSecond - instant.epochSecond) / 60
    val date = instant.atZone(warsaw).toLocalDate()
    val today = now.atZone(warsaw).toLocalDate()
    val time = instant.atZone(warsaw).format(DateTimeFormatter.ofPattern("HH:mm"))
    return when {
        minutes < 1 -> "przed chwilą"
        minutes < 60 -> "$minutes min temu"
        date == today -> "dziś $time"
        date == today.minusDays(1) -> "wczoraj $time"
        else -> instant.atZone(warsaw).format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("pl-PL")))
    }
}

private fun groupLabel(createdAt: String): String {
    val date = runCatching { Instant.parse(createdAt).atZone(warsaw).toLocalDate() }.getOrNull()
        ?: return "Wcześniejsze"
    val today = LocalDate.now(warsaw)
    return when (date) {
        today -> "Dziś"
        today.minusDays(1) -> "Wczoraj"
        else -> "Wcześniejsze"
    }
}

/** Dzwonek z licznikiem nieprzeczytanych — wspólny dla obu aplikacji. */
@Composable
fun NotificationBell(onClick: () -> Unit, audience: String = "athlete", model: InboxViewModel = hiltViewModel()) {
    LaunchedEffect(audience) { model.load(audience = audience) }
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        BadgedBox(
            badge = {
                if (model.unreadCount > 0) {
                    Badge { Text(if (model.unreadCount > 99) "99+" else "${model.unreadCount}") }
                }
            },
        ) {
            Icon(Icons.Filled.Notifications, contentDescription = "Powiadomienia")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    onBack: () -> Unit,
    showBack: Boolean = true,
    audience: String = "athlete",
    model: InboxViewModel = hiltViewModel(),
) {
    LaunchedEffect(audience) { model.load(audience = audience) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    var filter by remember { mutableStateOf("all") }
    var confirmClear by remember { mutableStateOf(false) }
    var replyTo by remember { mutableStateOf<NotificationRow?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    fun deleteWithUndo(item: NotificationRow) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (model.delete(item)) {
                val result = snackbar.showSnackbar(
                    message = "Usunięto powiadomienie",
                    actionLabel = "Cofnij",
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) model.restore(item)
            }
        }
    }

    val visible = model.items.filter {
        when (filter) {
            "unread" -> it.readAt == null
            "requests" -> it.kind in requestKinds
            else -> true
        }
    }
    val grouped = visible.groupBy { groupLabel(it.createdAt) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Powiadomienia", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text(
                            if (model.unreadCount > 0) "${model.unreadCount} nieprzeczytanych" else "Wszystko przeczytane",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                },
                actions = {
                    if (model.unreadCount > 0) {
                        IconButton(onClick = { model.markAllRead() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Check, contentDescription = "Oznacz wszystkie jako przeczytane")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Więcej akcji")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Oznacz wszystkie jako przeczytane") },
                                leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                enabled = model.unreadCount > 0,
                                onClick = { menuOpen = false; model.markAllRead() },
                            )
                            DropdownMenuItem(
                                text = { Text("Usuń wszystkie przeczytane", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                enabled = model.items.any { it.readAt != null },
                                onClick = { menuOpen = false; confirmClear = true },
                            )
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
            onRefresh = { model.load(refresh = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "all" to "Wszystkie (${model.items.size})",
                            "unread" to "Nieprzeczytane (${model.unreadCount})",
                            "requests" to "Zgłoszenia (${model.items.count { it.kind in requestKinds }})",
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = filter == key,
                                onClick = { filter = key },
                                label = { Text(label, fontWeight = FontWeight.Bold) },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                        }
                    }
                }
                model.error?.let { error ->
                    item { AuthErrorBanner(error) }
                }
                if (model.loading) {
                    items(5) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().height(84.dp),
                        ) {}
                    }
                } else if (visible.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    if (filter == "all") "Brak powiadomień" else "Nic tu nie ma",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                )
                                Text(
                                    "Nowe plany, zgłoszenia i ogłoszenia pojawią się tutaj.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                )
                                OutlinedButton(onClick = onBack, shape = Pill, modifier = Modifier.height(48.dp)) {
                                    Text("Wróć do treningu", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    listOf("Dziś", "Wczoraj", "Wcześniejsze").forEach { group ->
                        val rows = grouped[group].orEmpty()
                        if (rows.isNotEmpty()) {
                            item(key = "group-$group") {
                                Text(
                                    group,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            items(rows, key = { it.id }) { item ->
                                NotificationCard(
                                    item = item,
                                    onOpen = {
                                        model.markRead(item)
                                        val target = NotificationDeepLink.target(item.kind, item.entityType, item.deepLink)
                                        if (target != DeepLinkTarget.INBOX) {
                                            DeepLinkBus.publish(target)
                                            onBack()
                                        }
                                    },
                                    onMarkRead = { model.markRead(item) },
                                    onDelete = { deleteWithUndo(item) },
                                    onAssignPlan = {
                                        model.markRead(item)
                                        DeepLinkBus.publish(DeepLinkTarget.PLANS)
                                        onBack()
                                    },
                                    onReply = { replyTo = item },
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Usunąć przeczytane powiadomienia?") },
            text = { Text("Przeczytane powiadomienia znikną z Twojej skrzynki. Nieprzeczytane zostaną.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        model.deleteRead { deleted ->
                            scope.launch { snackbar.showSnackbar("Usunięto przeczytane powiadomienia: $deleted") }
                        }
                    },
                ) { Text("Usuń", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Anuluj") }
            },
        )
    }

    replyTo?.let { item ->
        var text by remember(item.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyTo = null },
            title = { Text("Odpowiedz zawodnikowi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.title, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Twoja odpowiedź") },
                        minLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank() && !model.busy && item.entityId != null,
                    onClick = {
                        val athleteId = item.entityId ?: return@TextButton
                        model.reply(athleteId, text.trim()) { message ->
                            scope.launch { snackbar.showSnackbar(message) }
                        }
                        model.markRead(item)
                        replyTo = null
                    },
                ) { Text("Wyślij") }
            },
            dismissButton = {
                TextButton(onClick = { replyTo = null }) { Text("Anuluj") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationCard(
    item: NotificationRow,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit,
    onAssignPlan: () -> Unit,
    onReply: () -> Unit,
) {
    val unread = item.readAt == null
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Usuń", color = MaterialTheme.colorScheme.onError, fontWeight = FontWeight.ExtraBold)
                    Icon(Icons.Filled.Delete, contentDescription = "Usuń powiadomienie", tint = MaterialTheme.colorScheme.onError)
                }
            }
        },
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (unread) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            ),
            modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        ) {
            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(kindColor(item.kind).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(kindIcon(item.kind), contentDescription = null, tint = kindColor(item.kind), modifier = Modifier.size(24.dp))
                }
                Column(
                    Modifier.weight(1f).alpha(if (unread) 1f else 0.72f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            kindLabel(item.kind),
                            color = kindColor(item.kind),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                        )
                        Text(
                            relativeTimePl(item.createdAt),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        if (unread) {
                            Box(
                                Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                    Text(
                        item.title,
                        fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.body.isNotBlank()) {
                        Text(
                            item.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        if (item.kind == "plan_request") {
                            Button(onClick = onAssignPlan, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Text("Przypisz plan", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        if (item.kind in requestKinds && item.entityId != null) {
                            OutlinedButton(onClick = onReply, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Text("Odpowiedz", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        if (unread) {
                            OutlinedButton(onClick = onMarkRead, shape = Pill, modifier = Modifier.height(42.dp)) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Przeczytane", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Usuń powiadomienie",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}


/** Akcje zawodnika do trenera: prośba o plan, obecność, samopoczucie, pytanie. */
@Composable
fun CoachContactCard(model: InboxViewModel = hiltViewModel()) {
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Kontakt z trenerem", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            model.info?.let { Text(it, color = successColor(), fontWeight = FontWeight.Medium, fontSize = 14.sp) }
            model.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium, fontSize = 14.sp) }
            Button(
                onClick = { model.requestPlan() },
                enabled = !model.busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) { Text("Poproś o plan", fontWeight = FontWeight.Bold) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { model.presence(true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Będę", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { model.presence(false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Nie będzie mnie", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { mode = "wellbeing" }, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Ból / zmęczenie", color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = { mode = "question" }, shape = Pill, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Pytanie", color = MaterialTheme.colorScheme.primary)
                }
            }
            if (mode != null) {
                OutlinedTextField(
                    note,
                    { note = it },
                    label = { Text(if (mode == "wellbeing") "Co się dzieje?" else "Twoje pytanie") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 2,
                )
                Button(
                    onClick = {
                        if (note.isNotBlank()) {
                            if (mode == "wellbeing") model.wellbeing(note.trim()) else model.question(note.trim())
                            note = ""
                            mode = null
                        }
                    },
                    enabled = !model.busy && note.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = Pill,
                ) { Text("Wyślij do trenera", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
