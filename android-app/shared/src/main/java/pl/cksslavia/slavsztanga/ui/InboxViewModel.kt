package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    fun question(body: String) = send({ api.question(QuestionBody(body)) }, "Pytanie wysłane do trenera.")
}

internal val requestKinds = setOf("plan_request", "presence", "question")

internal fun kindIcon(kind: String): ImageVector = when {
    kind == "plan_request" -> Icons.AutoMirrored.Filled.EventNote
    kind == "presence" -> Icons.Filled.EventAvailable
    kind == "auto_absence" -> Icons.Filled.Schedule
    kind == "question" -> Icons.AutoMirrored.Filled.Chat
    kind == "announcement" -> Icons.Filled.Campaign
    kind == "reminder" || kind == "plan_tomorrow" -> Icons.Filled.Schedule
    kind == "plan" -> Icons.Filled.FitnessCenter
    kind == "achievement" || kind == "club_record" -> Icons.Filled.EmojiEvents
    kind == "weekly_summary" -> Icons.Filled.Summarize
    kind.startsWith("weigh_in") -> Icons.Filled.MonitorWeight
    kind in setOf("stats", "statistics") -> Icons.Filled.BarChart
    kind.startsWith("event_") || kind == "start_plan" -> Icons.Filled.EmojiEvents
    kind == "progression" -> Icons.Filled.FitnessCenter
    kind == "test" -> Icons.Filled.NotificationsActive
    else -> Icons.Filled.Notifications
}

@Composable
internal fun kindColor(kind: String): Color = when {
    kind == "plan_request" -> MaterialTheme.colorScheme.primary
    kind == "presence" -> successColor()
    kind == "auto_absence" -> warningColor()
    kind == "question" -> infoColor()
    kind == "announcement" -> campColor()
    kind == "achievement" || kind.startsWith("event_") || kind == "start_plan" -> warningColor()
    kind == "progression" -> successColor()
    kind.startsWith("weigh_in") -> warningColor()
    kind == "club_record" -> warningColor()
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun kindLabel(kind: String): String = when (kind) {
    "plan_request" -> "Prośba o plan"
    "presence" -> "Obecność"
    "auto_absence" -> "Automatyczna nieobecność"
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
    "progression" -> "Progresja"
    "weigh_in_reminder" -> "Przypomnienie o ważeniu"
    "weigh_in_result", "weigh_in_done" -> "Ważenie"
    "weigh_in_over" -> "Masa powyżej kategorii"
    "stats" -> "Statystyki"
    "start_history", "competition_result" -> "Historia startów"
    else -> when {
        kind.startsWith("weigh_in") -> "Ważenie"
        kind.startsWith("event_") -> "Zawody"
        else -> "Powiadomienie"
    }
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

internal fun groupLabel(createdAt: String): String {
    val date = runCatching { Instant.parse(createdAt).atZone(warsaw).toLocalDate() }.getOrNull()
        ?: return "Wcześniejsze"
    val today = LocalDate.now(warsaw)
    return when (date) {
        today -> "Dziś"
        today.minusDays(1) -> "Wczoraj"
        else -> "Wcześniejsze"
    }
}
