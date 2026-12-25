package pl.cksslavia.slavsztanga.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import pl.cksslavia.slavsztanga.data.AttendanceMe
import pl.cksslavia.slavsztanga.data.ConfirmBody
import pl.cksslavia.slavsztanga.data.DeviceBody
import pl.cksslavia.slavsztanga.data.NewLog
import pl.cksslavia.slavsztanga.data.NewSet
import pl.cksslavia.slavsztanga.data.PrCandidate
import pl.cksslavia.slavsztanga.data.ScheduleItem
import pl.cksslavia.slavsztanga.data.ScheduleOut
import pl.cksslavia.slavsztanga.widget.WidgetCache
import pl.cksslavia.slavsztanga.data.ScheduleSession
import pl.cksslavia.slavsztanga.data.TrainingScheduleEntry
import pl.cksslavia.slavsztanga.data.TrainingScheduleList
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.SyncWorker
import pl.cksslavia.slavsztanga.data.ExerciseLite
import pl.cksslavia.slavsztanga.data.OwnSessionBody
import pl.cksslavia.slavsztanga.data.MyProgram
import pl.cksslavia.slavsztanga.data.OwnSessionItem
import pl.cksslavia.slavsztanga.util.Sessions
import pl.cksslavia.slavsztanga.data.FlagStore
import pl.cksslavia.slavsztanga.data.OfflineStore
import pl.cksslavia.slavsztanga.data.db.OutboxDao
import pl.cksslavia.slavsztanga.data.db.OutboxEntity
import pl.cksslavia.slavsztanga.push.PushRegistrar
import pl.cksslavia.slavsztanga.util.adjustKg
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

enum class SetOutcome { SUCCESS, FAILED, SKIPPED }

data class SetDraft(
    val repsText: String,
    val weightText: String,
    val rpe: String = "",
    val outcome: SetOutcome = SetOutcome.SUCCESS,
    val note: String = "",
    /** RIR (powtórzenia w zapasie), opcjonalne, jako tekst jak RPE. */
    val rir: String = "",
)

data class ItemDraft(val item: ScheduleItem, val sets: List<SetDraft>)

enum class ItemSaveState { IDLE, SAVING, SAVED, SAVED_OFFLINE, ERROR }

sealed interface TodayState {
    data object Loading : TodayState
    data class Ready(val session: ScheduleSession, val streak: Int) : TodayState
    data class Empty(val text: String) : TodayState
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val api: SlavApi,
    private val outbox: OutboxDao,
    private val offline: OfflineStore,
    private val gson: Gson,
    private val push: PushRegistrar,
    private val session: SessionStore,
    private val flagStore: FlagStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    var state by mutableStateOf<TodayState>(TodayState.Loading)
    var drafts by mutableStateOf<List<ItemDraft>>(emptyList())
    var wellbeing by mutableIntStateOf(3)
    var notes by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    var candidates by mutableStateOf<List<PrCandidate>>(emptyList())
    var pending by mutableIntStateOf(0)
    var conflicts by mutableIntStateOf(0)
    var lastUpdatedAt by mutableStateOf<Long?>(null)
    var fromCache by mutableStateOf(false)
    var weekSessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var trainingSchedule by mutableStateOf<List<TrainingScheduleEntry>>(emptyList())
    var refreshing by mutableStateOf(false)
    var logged by mutableStateOf<Set<String>>(emptySet())
    var tomorrow by mutableStateOf<ScheduleSession?>(null)
    var todaySessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var tomorrowSessions by mutableStateOf<List<ScheduleSession>>(emptyList())
    var exercises by mutableStateOf<List<ExerciseLite>>(emptyList())
    var myProgram by mutableStateOf<MyProgram?>(null)
    var ownBusy by mutableStateOf(false)
    var streak by mutableIntStateOf(0)
    var nextEventLabel by mutableStateOf<String?>(null)
    /** Rekordy do karty motywacji na Dziś (rwanie / podrzut / dwubój). */
    var recordsLabel by mutableStateOf<String?>(null)
    var lastLogLabel by mutableStateOf<String?>(null)
    var saveStates by mutableStateOf<Map<String, ItemSaveState>>(emptyMap())
    var saveMessages by mutableStateOf<Map<String, String>>(emptyMap())
    private val outboxClientIds = mutableMapOf<String, String>()
    private var shownAssignmentId: String? = null

    init {
        viewModelScope.launch {
            offline.pruneOtherUsersCache()
            offline.pendingFlow().collect { count ->
                pending = count
                if (count > 0) SyncWorker.enqueue(context)
            }
        }
        viewModelScope.launch { offline.conflictFlow().collect { conflicts = it } }
        viewModelScope.launch { offline.lastUpdatedFlow().collect { lastUpdatedAt = it } }
        registerPush()
        refresh()
    }

    /** Rejestracja tokenu FCM z ponawianiem — błąd sieci/auth przy starcie
     *  nie może zostawiać telefonu niezarejestrowanego na zawsze. */
    private fun registerPush() {
        push.start { token ->
            viewModelScope.launch {
                repeat(3) { attempt ->
                    session.savePushToken(token)
                    val ok = runCatching { api.device(DeviceBody(token, app = "athlete")) }.isSuccess
                    if (ok) return@launch
                    delay(3_000L * (attempt + 1))
                }
            }
        }
    }

    fun refresh() {
        registerPush()
        viewModelScope.launch {
            flagStore.refresh(api)
            refreshing = true
            val from = LocalDate.now().minusDays(6).toString()
            val to = LocalDate.now().plusDays(7).toString()
            try {
                val plan = api.schedule(from, to)
                offline.write("schedule", plan)
                fromCache = false
                val attendance = runCatching { api.attendance() }.getOrNull()
                if (attendance != null) {
                    offline.write("attendance", attendance)
                    val todayIso = LocalDate.now(ZoneId.of("Europe/Warsaw")).toString()
                    WidgetCache.saveAttendance(
                        context,
                        attendance.marks?.firstOrNull { it.date.take(10) == todayIso }?.present,
                        attendance.streak,
                    )
                }
                show(plan, attendance?.streak ?: streak)
                loadShortcuts()
            } catch (_: Exception) {
                // Offline: plan tygodnia i obecność z ostatniego pobrania.
                val cached = offline.read("schedule", ScheduleOut::class.java)
                if (cached == null) {
                    state = TodayState.Empty(
                        "Brak połączenia i brak zapisanych danych. " +
                            "Połącz się z internetem, żeby pobrać plan.",
                    )
                } else {
                    fromCache = true
                    val attendance = offline.read("attendance", AttendanceMe::class.java)
                    show(cached.value, attendance?.value?.streak ?: 0)
                }
            } finally {
                refreshing = false
            }
        }
    }

    /** Skróty informacyjne pod planem: zawody, seria, ostatni trening. */
    private fun loadShortcuts() {
        viewModelScope.launch {
            val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
            runCatching { api.events().events }.getOrNull()?.let { events ->
                val next = events
                    .filter { it.status == "published" && it.startsAt.take(10) >= today.toString() }
                    .minByOrNull { it.startsAt }
                nextEventLabel = next?.let { event ->
                    val days = java.time.temporal.ChronoUnit.DAYS.between(
                        today,
                        LocalDate.parse(event.startsAt.take(10)),
                    )
                    val whenLabel = when (days) {
                        0L -> "dzisiaj"
                        1L -> "jutro"
                        else -> "za $days dni"
                    }
                    "$whenLabel · ${event.name}"
                }
                WidgetCache.saveEvent(context, next?.name, next?.startsAt)
            }
            runCatching { api.myTrainingSchedule() }.getOrNull()?.let { result ->
                trainingSchedule = result.schedule.filter { it.active }
                offline.write("training-schedule", result)
            } ?: run {
                trainingSchedule = offline.read("training-schedule", TrainingScheduleList::class.java)
                    ?.value?.schedule?.filter { it.active } ?: emptyList()
            }
            myProgram = runCatching { api.myProgram().program }.getOrNull()
            runCatching { api.records().current }.getOrNull()?.let { current ->
                recordsLabel = if (current.snatch != null || current.cleanAndJerk != null) {
                    "Rwanie ${kgText(current.snatch)} · Podrzut ${kgText(current.cleanAndJerk)}" +
                        (current.total?.let { " · Dwubój ${kgText(it)}" } ?: "")
                } else {
                    "Brak rekordów — pierwszy zapiszesz po treningu"
                }
            }
            runCatching { api.logs() }.getOrNull()?.firstOrNull()?.let { log ->
                lastLogLabel = runCatching {
                    LocalDate.parse(log.date.take(10))
                        .format(DateTimeFormatter.ofPattern("d MMMM", Locale("pl")))
                }.getOrDefault(log.date)
            }
        }
    }

    private fun show(plan: ScheduleOut, streak: Int) {
        this.streak = streak
        // Plan tygodnia (cache obejmuje -6..+7 dni, działa offline).
        weekSessions = plan.sessions.sortedBy { it.date }
        val zone = ZoneId.of("Europe/Warsaw")
        val today = LocalDate.now(zone).toString()
        val next = LocalDate.now(zone).plusDays(1).toString()
        tomorrowSessions = plan.sessions.filter { it.date == next }
        tomorrow = tomorrowSessions.firstOrNull()
        todaySessions = plan.sessions.filter { it.date == today }
        val session = todaySessions.firstOrNull { it.assignmentId == shownAssignmentId }
            ?: todaySessions.firstOrNull()
        WidgetCache.savePlan(
            context,
            session?.planName,
            session?.items?.map { it.exerciseName } ?: emptyList(),
        )
        if (session == null) {
            state = TodayState.Empty(plan.emptyMessage ?: "Brak zajęć")
            drafts = emptyList()
            shownAssignmentId = null
        } else {
            state = TodayState.Ready(session, streak)
            // Odświeżenie tego samego treningu nie kasuje wpisanych serii ani stanu zapisu.
            if (drafts.isNotEmpty() && shownAssignmentId == session.assignmentId) return
            shownAssignmentId = session.assignmentId
            saveStates = emptyMap()
            saveMessages = emptyMap()
            logged = emptySet()
            drafts = session.items.map { item ->
                // Procent bez rekordu źródłowego: puste pole zamiast ciężaru 0,
                // zawodnik wpisuje ciężar ręcznie (wyjaśnienie przy ćwiczeniu).
                val weightText = when {
                    item.resolvedKg != null -> formatKgInput(item.resolvedKg ?: 0.0)
                    item.loadType == "kg" -> formatKgInput(item.loadValue)
                    else -> ""
                }
                ItemDraft(item, List(item.sets) { SetDraft(item.reps.toString(), weightText) })
            }
        }
    }

    /** Wybór sesji dnia (np. rano klub, wieczorem siłownia publiczna). */
    fun selectSession(assignmentId: String) {
        val session = todaySessions.firstOrNull { it.assignmentId == assignmentId } ?: return
        if (shownAssignmentId == assignmentId) return
        shownAssignmentId = assignmentId
        state = TodayState.Ready(session, streak)
        saveStates = emptyMap()
        saveMessages = emptyMap()
        logged = emptySet()
        drafts = session.items.map { item ->
            val weightText = when {
                item.resolvedKg != null -> formatKgInput(item.resolvedKg ?: 0.0)
                item.loadType == "kg" -> formatKgInput(item.loadValue)
                else -> ""
            }
            ItemDraft(item, List(item.sets) { SetDraft(item.reps.toString(), weightText) })
        }
    }

    fun loadExercises() {
        if (exercises.isNotEmpty()) return
        viewModelScope.launch {
            exercises = runCatching { api.exercises() }.getOrDefault(emptyList())
        }
    }

    /** Własny trening zawodnika; pozaklubowy czeka na potwierdzenie trenera. */
    fun addOwnTraining(
        date: String,
        title: String,
        locationType: String,
        locationName: String,
        sessionType: String,
        startsAtTime: String,
        items: List<OwnSessionItem>,
    ) {
        if (ownBusy) return
        if (!Sessions.validTime(startsAtTime)) {
            info = "Niepoprawna godzina sesji — wpisz w formacie HH:MM."
            return
        }
        if (locationType == "other" && locationName.isBlank()) {
            info = "Dla innego miejsca podaj jego nazwę."
            return
        }
        ownBusy = true
        viewModelScope.launch {
            try {
                val result = api.ownSession(
                    OwnSessionBody(
                        date = date,
                        title = title.ifBlank { null },
                        locationType = locationType,
                        locationName = locationName.trim(),
                        sessionType = sessionType,
                        startsAtTime = startsAtTime.ifBlank { null },
                        items = items,
                    ),
                )
                info = when {
                    result.duplicate -> "Taka sesja już istnieje — nie dodano duplikatu."
                    result.confirmationStatus == "pending" ->
                        "Dodano własny trening. Sesja pozaklubowa czeka na potwierdzenie trenera."
                    else -> "Dodano własny trening."
                }
                refresh()
            } catch (_: Exception) {
                info = "Nie udało się dodać własnego treningu."
            } finally {
                ownBusy = false
            }
        }
    }

    fun step(item: Int, set: Int, steps: Int) {
        patchSet(item, set) { row ->
            row.copy(weightText = formatKgInput(adjustKg(parseKg(row.weightText) ?: 0.0, steps)))
        }
    }

    fun addSet(item: Int) {
        drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else {
                val last = draft.sets.lastOrNull()
                draft.copy(
                    sets = draft.sets + SetDraft(
                        last?.repsText ?: draft.item.reps.toString(),
                        last?.weightText ?: "",
                    ),
                )
            }
        }
    }

    fun skipExercise(item: Int) {
        drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else draft.copy(sets = draft.sets.map { it.copy(outcome = SetOutcome.SKIPPED) })
        }
    }

    fun patchSet(item: Int, set: Int, block: (SetDraft) -> SetDraft) {
        drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
        drafts = drafts.mapIndexed { index, draft ->
            if (index != item) draft
            else draft.copy(sets = draft.sets.mapIndexed { inner, row -> if (inner == set) block(row) else row })
        }
    }

    private fun setSaveState(itemId: String, state: ItemSaveState, message: String?) {
        saveStates = saveStates + (itemId to state)
        saveMessages = if (message == null) saveMessages - itemId else saveMessages + (itemId to message)
    }

    private fun markEdited(itemId: String) {
        val state = saveStates[itemId] ?: return
        if (state == ItemSaveState.SAVED || state == ItemSaveState.SAVED_OFFLINE || state == ItemSaveState.ERROR) {
            setSaveState(itemId, ItemSaveState.IDLE, null)
        }
    }

    fun saveItem(item: Int) {
        val ready = state as? TodayState.Ready ?: return
        val draft = drafts.getOrNull(item) ?: return
        val itemId = draft.item.itemId
        val current = saveStates[itemId]
        if (current == ItemSaveState.SAVING || current == ItemSaveState.SAVED || current == ItemSaveState.SAVED_OFFLINE) return
        val invalidSet = draft.sets.any { set ->
            if (set.outcome == SetOutcome.SKIPPED) {
                false
            } else {
                val reps = set.repsText.toIntOrNull()
                val weight = parseKg(set.weightText)
                reps == null || reps !in 1..100 || weight == null || weight !in 0.0..500.0
            }
        }
        if (invalidSet) {
            val message = "Nie zapisano: uzupełnij powtórzenia (1–100) i ciężar (0–500 kg) w seriach niepominiętych."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        val invalidRpe = draft.sets.any { set ->
            set.outcome != SetOutcome.SKIPPED && set.rpe.isNotBlank() &&
                (parseKg(set.rpe)?.let { it !in 1.0..10.0 } ?: true)
        }
        if (invalidRpe) {
            val message = "Nie zapisano: RPE ma być liczbą 1–10 (np. 7,5) albo puste."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        val invalidRir = draft.sets.any { set ->
            set.outcome != SetOutcome.SKIPPED && set.rir.isNotBlank() &&
                (parseKg(set.rir)?.let { it !in 0.0..10.0 } ?: true)
        }
        if (invalidRir) {
            val message = "Nie zapisano: RIR ma być liczbą 0–10 albo puste."
            info = message
            setSaveState(itemId, ItemSaveState.ERROR, message)
            return
        }
        setSaveState(itemId, ItemSaveState.SAVING, null)
        viewModelScope.launch {
            val clientId = outboxClientIds[itemId] ?: UUID.randomUUID().toString()
            val body = NewLog(
                clientId = clientId,
                date = ready.session.date,
                assignmentId = ready.session.assignmentId,
                wellbeing = wellbeing,
                notes = notes,
                sets = draft.sets.mapIndexed { index, set ->
                    val skipped = set.outcome == SetOutcome.SKIPPED
                    NewSet(
                        exerciseId = draft.item.exerciseId,
                        setIndex = index + 1,
                        reps = if (skipped) 0 else set.repsText.toIntOrNull() ?: 0,
                        weightKg = parseKg(set.weightText) ?: 0.0,
                        rpe = if (skipped || set.rpe.isBlank()) null else parseKg(set.rpe),
                        rir = if (skipped || set.rir.isBlank()) null else parseKg(set.rir),
                        skipped = skipped,
                        success = set.outcome == SetOutcome.SUCCESS,
                        notes = set.note,
                    )
                },
            )
            val queueOffline = flagStore.current.offline
            try {
                if (queueOffline) {
                    outbox.insert(OutboxEntity(clientId, gson.toJson(body), session.userId(), createdAt = System.currentTimeMillis()))
                }
                val result = api.createLog(body)
                if (queueOffline) outbox.delete(clientId)
                outboxClientIds.remove(itemId)
                candidates = result.prCandidates.orEmpty().filter { it.weightKg >= 15.0 }
                val badge = result.achievements.orEmpty().joinToString { it.name }
                val message = badge.ifBlank { "Zapisano." }
                info = message
                logged = logged + itemId
                setSaveState(itemId, ItemSaveState.SAVED, message)
            } catch (_: IOException) {
                if (!queueOffline) {
                    // Flaga offline=false: brak kolejki, zapis wymaga sieci.
                    val message = "Brak połączenia — zapis offline jest wyłączony. Spróbuj ponownie online."
                    info = message
                    setSaveState(itemId, ItemSaveState.ERROR, message)
                } else {
                    outboxClientIds[itemId] = clientId
                    SyncWorker.enqueue(context)
                    logged = logged + itemId
                    val message = "Zapisano offline — wyśle się po odzyskaniu sieci."
                    info = message
                    setSaveState(itemId, ItemSaveState.SAVED_OFFLINE, message)
                }
            } catch (e: retrofit2.HttpException) {
                // Błąd HTTP nie kasuje outboxa: wpis czeka na wysłanie,
                // a po poprawce danych ponowny zapis nadpisze ten sam clientId.
                outboxClientIds[itemId] = clientId
                SyncWorker.enqueue(context)
                val message = "Serwer odrzucił zapis (${e.code()}). Wpis czeka na wysłanie — popraw dane i zapisz ponownie."
                info = message
                setSaveState(itemId, ItemSaveState.ERROR, message)
            } catch (_: Exception) {
                outboxClientIds[itemId] = clientId
                val message = "Nie udało się zapisać. Wpis został zachowany — spróbuj ponownie."
                info = message
                setSaveState(itemId, ItemSaveState.ERROR, message)
            }
        }
    }

    fun confirm(candidate: PrCandidate) {
        viewModelScope.launch {
            runCatching { api.confirm(ConfirmBody(candidate.logSetId)) }.getOrNull()
            candidates = candidates.filter { it.logSetId != candidate.logSetId }
        }
    }
}
