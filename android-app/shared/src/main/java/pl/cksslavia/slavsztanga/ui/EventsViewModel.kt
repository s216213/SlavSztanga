package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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
import pl.cksslavia.slavsztanga.data.ExternalParticipantBody
import pl.cksslavia.slavsztanga.data.GroupLite
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SportEvent
import pl.cksslavia.slavsztanga.data.WithdrawalDecisionBody
import pl.cksslavia.slavsztanga.widget.WidgetCache
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

internal val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
internal val PL = Locale.forLanguageTag("pl")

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

internal fun eventWhen(iso: String): String = runCatching {
    Instant.parse(iso).atZone(WARSAW)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", PL))
}.getOrDefault(iso)

/** Zawody całodniowe, mogą być kilkudniowe: data od–do. Pozostałe typy z godziną. */
internal fun eventWhen(event: SportEvent): String =
    if (event.kind == "competition") {
        runCatching {
            val format = DateTimeFormatter.ofPattern("d MMMM yyyy", PL)
            val start = Instant.parse(event.startsAt).atZone(WARSAW)
            val end = event.endsAt?.let { Instant.parse(it).atZone(WARSAW) }
            if (end != null && end.toLocalDate().isAfter(start.toLocalDate())) {
                "${start.format(format)}–${end.format(format)} (cały dzień)"
            } else {
                "${start.format(format)} (cały dzień)"
            }
        }.getOrDefault(event.startsAt)
    } else {
        eventWhen(event.startsAt)
    }

internal fun eventTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(WARSAW)
        .format(DateTimeFormatter.ofPattern("HH:mm", PL))
}.getOrDefault("")

internal fun dayTitle(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", PL))
        .replaceFirstChar { it.titlecase(PL) }

internal fun countdownLabel(iso: String): String? = runCatching {
    val target = Instant.parse(iso).atZone(WARSAW).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(WARSAW), target)
    when {
        days < 0 -> null
        days == 0L -> "dziś"
        days == 1L -> "jutro"
        else -> "za $days dni"
    }
}.getOrNull()

internal fun eventKgLabel(value: Double?): String =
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

    /**
     * Edycja zawsze na świeżych szczegółach: lista wydarzeń nie niesie
     * wybranych odbiorców (audience jest tylko w detail dla staffu),
     * więc formularz z samej listy mógłby ich zgubić. Przy błędzie
     * otwieramy formularz na danych z listy — walidacja „Tylko wybrani"
     * i tak wymusi ponowny wybór zamiast cichego wyczyszczenia.
     */
    fun openForEdit(event: SportEvent, onDone: (SportEvent) -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                if (athletes.isEmpty()) {
                    athletes = runCatching { api.athletes() }.getOrDefault(athletes)
                }
                onDone(runCatching { api.event(event.id) }.getOrDefault(event))
            } finally {
                busy = false
            }
        }
    }

    private fun act(ok: String, onDone: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
                onDone()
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

    /** Prośba zawodnika o cofnięcie zgłoszenia; detail odświeża act(). */
    fun requestWithdrawal(eventId: String) = act(
        "Wysłano prośbę o cofnięcie zgłoszenia. Trener dostał powiadomienie.",
    ) { api.requestWithdrawal(eventId) }

    fun withdrawalDecision(eventId: String, athleteId: String, approve: Boolean) = act(
        if (approve) {
            "Cofnięto zgłoszenie zawodnika. Dostał powiadomienie."
        } else {
            "Odrzucono prośbę o cofnięcie. Zawodnik dostał powiadomienie."
        },
    ) { api.withdrawalDecision(eventId, athleteId, WithdrawalDecisionBody(approve)) }

    /** Trener cofa zgłoszenie od razu, bez prośby zawodnika. */
    fun deleteEntry(eventId: String, athleteId: String) = act(
        "Cofnięto zgłoszenie zawodnika. Dostał powiadomienie.",
    ) { api.deleteEntry(eventId, athleteId) }

    fun addExternalParticipant(
        eventId: String,
        body: ExternalParticipantBody,
        onDone: () -> Unit,
    ) = act("Dodano uczestnika bez konta.", onDone) {
        api.addExternalParticipant(eventId, body)
    }

    fun updateExternalParticipant(
        eventId: String,
        participantId: String,
        body: ExternalParticipantBody,
        onDone: () -> Unit,
    ) = act("Zapisano uczestnika bez konta.", onDone) {
        api.updateExternalParticipant(eventId, participantId, body)
    }

    fun deleteExternalParticipant(
        eventId: String,
        participantId: String,
        onDone: () -> Unit,
    ) = act("Usunięto uczestnika bez konta.", onDone) {
        api.deleteExternalParticipant(eventId, participantId)
    }

    /** Wyjazd na zawody: zapis obowiązkowo wysyła push do zgłoszonych. */
    fun setDeparture(eventId: String, departureAtIso: String, place: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val result = api.setDeparture(
                    eventId,
                    pl.cksslavia.slavsztanga.data.DepartureBody(departureAtIso, place),
                )
                _toasts.tryEmit(
                    when {
                        departureAtIso.isBlank() && result.notified > 0 ->
                            "Wyjazd odwołany. Push wysłany do ${result.notified} zawodników."
                        result.notified > 0 ->
                            "Wyjazd zapisany. Push wysłany do ${result.notified} zgłoszonych zawodników."
                        else ->
                            "Wyjazd zapisany. Brak zgłoszonych — push pójdzie przy zgłoszeniu."
                    },
                )
                detail?.id?.let { detail = runCatching { api.event(it) }.getOrDefault(detail) }
                events = runCatching { api.events().events }.getOrDefault(events)
            } catch (e: Exception) {
                _toasts.tryEmit(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }
}
