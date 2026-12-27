package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.NotificationRow
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.push.NotificationDeepLink

/** Dzwonek z licznikiem nieprzeczytanych — wspólny dla obu aplikacji. */
@Composable
fun NotificationBell(onClick: () -> Unit, audience: String = "athlete", model: InboxViewModel = hiltViewModel()) {
    LaunchedEffect(audience) { model.load(audience = audience) }
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    var filter by remember { mutableStateOf("all") }
    var tab by remember { mutableStateOf("inbox") }
    val groupOpen = listOf("Dziś", "Wczoraj", "Wcześniejsze").associateWith { rememberSectionOpen("inbox-$it") }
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

    val flags = LocalFeatureFlags.current
    val visible = model.items.filter { item ->
        // Flagi powiadomień: wyłączony rodzaj nie pokazuje się w skrzynce.
        val flagVisible = when {
            item.kind == "club_record" -> flags.clubRecordNotification
            item.kind == "weekly_summary" -> flags.weeklySummary
            item.kind.startsWith("weigh_in") -> flags.weighInReminders
            item.kind == "auto_absence" -> flags.autoAbsence
            else -> true
        }
        flagVisible && if (tab == "history") item.readAt != null else when (filter) {
            "unread" -> item.readAt == null
            "requests" -> item.kind in requestKinds
            else -> true
        }
    }
    val grouped = visible.groupBy { groupLabel(it.createdAt) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                modifier = Modifier.premiumBarEdge(top = false),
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
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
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
                    containerColor = premiumBarContainerColor(),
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
                        listOf("inbox" to "Skrzynka", "history" to "Historia").forEach { (key, label) ->
                            FilterChip(selected = tab == key, onClick = { tab = key },
                                label = { Text(label, fontWeight = FontWeight.Bold) }, shape = Pill,
                                modifier = Modifier.height(48.dp))
                        }
                    }
                }
                if (tab == "inbox") item {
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
                                modifier = Modifier.height(48.dp),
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
                            shadowElevation = premiumCardElevation(),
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
                                val (open, toggle) = groupOpen.getValue(group)
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .clickable { toggle() }.padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = if (open) "Zwiń $group" else "Rozwiń $group",
                                        modifier = Modifier.rotate(if (open) 90f else 0f),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(group, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("  ${rows.size}", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (groupOpen.getValue(group).first) items(rows, key = { it.id }) { item ->
                                NotificationCard(
                                    item = item,
                                    onOpen = {
                                        model.markRead(item)
                                        val target = NotificationDeepLink.target(item.kind, item.entityType, item.deepLink)
                                        if (target != DeepLinkTarget.INBOX) {
                                            DeepLinkBus.publish(target, context)
                                            onBack()
                                        }
                                    },
                                    onMarkRead = { model.markRead(item) },
                                    onDelete = { deleteWithUndo(item) },
                                    onAssignPlan = {
                                        model.markRead(item)
                                        DeepLinkBus.publish(DeepLinkTarget.PLANS, context)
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
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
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
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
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
