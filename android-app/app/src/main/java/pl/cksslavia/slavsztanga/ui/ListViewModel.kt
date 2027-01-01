package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.AttendanceMark
import pl.cksslavia.slavsztanga.data.BodyWeightEntry
import pl.cksslavia.slavsztanga.data.Medal
import pl.cksslavia.slavsztanga.data.ProgressRecord
import pl.cksslavia.slavsztanga.data.ProgressSession
import pl.cksslavia.slavsztanga.data.RankRow
import pl.cksslavia.slavsztanga.data.RecordsView
import pl.cksslavia.slavsztanga.data.SinclairPoint
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.WeightBody
import pl.cksslavia.slavsztanga.data.WorkoutLog
import pl.cksslavia.slavsztanga.data.OfflineStore
import com.google.gson.reflect.TypeToken
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ListViewModel @Inject constructor(
    private val api: SlavApi,
    private val offline: OfflineStore,
) : ViewModel() {
    var fromCache by mutableStateOf(false)

    /** Pobranie z cache offline: sieć wygrywa, brak sieci = ostatnie dane. */
    private suspend fun <T : Any> cached(
        key: String,
        type: java.lang.reflect.Type,
        fetch: suspend () -> T,
        apply: (T) -> Unit,
    ): Boolean {
        return try {
            val fresh = fetch()
            offline.write(key, fresh)
            fromCache = false
            apply(fresh)
            true
        } catch (_: Exception) {
            val hit = offline.read<T>(key, type)
            if (hit != null) {
                fromCache = true
                apply(hit.value)
                true
            } else {
                false
            }
        }
    }
    var logs by mutableStateOf<List<WorkoutLog>>(emptyList())
    var medals by mutableStateOf<List<Medal>>(emptyList())
    var volumes by mutableStateOf<List<ProgressSession>>(emptyList())
    var progressRecords by mutableStateOf<List<ProgressRecord>>(emptyList())
    var sinclairHistory by mutableStateOf<List<SinclairPoint>>(emptyList())
    var progressAttendance by mutableStateOf<List<AttendanceMark>>(emptyList())
    var records by mutableStateOf<RecordsView?>(null)
    var bodyEntries by mutableStateOf<List<BodyWeightEntry>>(emptyList())
    var bodyTargetKg by mutableStateOf<Double?>(null)
    var bodyTargetInput by mutableStateOf("")
    var ranking by mutableStateOf<List<RankRow>>(emptyList())
    var body by mutableStateOf("")
    var info by mutableStateOf<String?>(null)
    var recordsError by mutableStateOf<String?>(null)
    /** Błąd wczytania listy (historia/ranking/postępy) — nie pusty stan. */
    var loadError by mutableStateOf<String?>(null)
    var savingBody by mutableStateOf(false)
    var deletingBodyDate by mutableStateOf<String?>(null)
    var deletingRecordId by mutableStateOf<String?>(null)
    var editingRecordId by mutableStateOf<String?>(null)
    // true tylko do pierwszego wyniku; ekrany pokazują wtedy skeleton
    // zamiast mylącego stanu pustego („Brak wpisów" przed wczytaniem).
    var loading by mutableStateOf(true)

    fun loadLogs() = viewModelScope.launch {
        loading = true
        loadError = null
        val ok = cached(
            "logs",
            object : TypeToken<List<WorkoutLog>>() {}.type,
            { api.logs() },
        ) { logs = it }
        if (!ok) loadError = "Nie udało się wczytać historii i brak danych offline."
        loading = false
    }

    var clearingHistory by mutableStateOf(false)
    var historyMessage by mutableStateOf<String?>(null)

    fun clearHistory(onDone: () -> Unit) {
        if (clearingHistory) return
        viewModelScope.launch {
            clearingHistory = true
            historyMessage = null
            runCatching { api.clearLogs() }
                .onSuccess {
                    logs = emptyList()
                    historyMessage = "Usunięto historię treningów."
                    onDone()
                }
                .onFailure { historyMessage = "Nie udało się wyczyścić historii. Spróbuj ponownie." }
            clearingHistory = false
        }
    }

    fun loadRecords() = viewModelScope.launch {
        loading = true
        recordsError = null
        val ok = cached("records", RecordsView::class.java, { api.records() }) { records = it }
        if (!ok) {
            recordsError =
                "Nie udało się wczytać rekordów i brak zapisanych danych offline."
        }
        cached(
            "body_weights",
            pl.cksslavia.slavsztanga.data.BodyWeightList::class.java,
            { api.bodyWeights() },
        ) {
            bodyEntries = it.entries.sortedBy { entry -> entry.recordedOn }
            bodyTargetKg = it.targetWeightKg
            if (bodyTargetInput.isBlank()) {
                bodyTargetInput = it.targetWeightKg?.let { kg -> formatKgInput(kg) } ?: ""
            }
        }
        loading = false
    }

    /** Trwałe usunięcie własnego rekordu; po sukcesie odświeża listę. */
    fun deleteRecord(id: String) {
        if (deletingRecordId != null) return
        viewModelScope.launch {
            deletingRecordId = id
            info = null
            runCatching { api.deleteRecord(id) }
                .onSuccess {
                    info = "Usunięto rekord."
                    loadRecords()
                }
                .onFailure { info = "Nie udało się usunąć rekordu. Spróbuj ponownie." }
            deletingRecordId = null
        }
    }

    /** Edycja własnego rekordu; błąd sieci to komunikat, nie ciche zniknięcie. */
    fun editRecord(id: String, weightKg: Double, achievedOn: String, onDone: () -> Unit) {
        if (editingRecordId != null) return
        viewModelScope.launch {
            editingRecordId = id
            info = null
            runCatching {
                api.editRecord(id, pl.cksslavia.slavsztanga.data.EditRecordBody(weightKg, achievedOn))
            }.onSuccess {
                info = "Zaktualizowano rekord."
                onDone()
                loadRecords()
            }.onFailure {
                info = "Nie udało się zaktualizować rekordu. Sprawdź połączenie i spróbuj ponownie."
            }
            editingRecordId = null
        }
    }

    fun loadRanking() = viewModelScope.launch {
        loading = true
        loadError = null
        val ok = cached(
            "ranking",
            pl.cksslavia.slavsztanga.data.RankResponse::class.java,
            { api.ranking() },
        ) { ranking = it.rows }
        if (!ok) loadError = "Nie udało się wczytać rankingu i brak danych offline."
        loading = false
    }

    fun loadMedals() = viewModelScope.launch {
        loading = true
        loadError = null
        val ok = cached(
            "medals",
            pl.cksslavia.slavsztanga.data.MedalList::class.java,
            { api.achievements() },
        ) { medals = it.achievements }
        if (!ok) loadError = "Nie udało się wczytać osiągnięć i brak danych offline."
        loading = false
    }

    fun loadProgress() = viewModelScope.launch {
        loading = true
        loadError = null
        val ok = cached(
            "progress",
            pl.cksslavia.slavsztanga.data.ProgressView::class.java,
            { api.progress() },
        ) {
            volumes = it.sessions
            progressRecords = it.records.orEmpty()
            sinclairHistory = it.sinclairHistory.orEmpty()
            progressAttendance = it.attendance.orEmpty()
        }
        if (!ok) loadError = "Nie udało się wczytać postępów i brak danych offline."
        loading = false
    }

    fun saveBody() {
        if (savingBody) return
        val kg = parseKg(body)
        if (kg == null || kg !in 20.0..300.0) {
            info = "Nie zapisano: wpisz masę ciała w kg (np. 64,5)."
            return
        }
        viewModelScope.launch {
            savingBody = true
            info = null
            runCatching { api.bodyWeight(WeightBody(kg, LocalDate.now().toString())) }
                .onSuccess {
                    info = "Zapisano masę ciała."
                    body = ""
                    loadRecords()
                }
                .onFailure { info = "Nie udało się zapisać masy ciała. Spróbuj ponownie." }
            savingBody = false
        }
    }

    fun saveBodyTarget() {
        val raw = bodyTargetInput.trim()
        val kg = if (raw.isBlank()) null else parseKg(raw)
        if (raw.isNotBlank() && (kg == null || kg !in 20.0..300.0)) {
            info = "Nie zapisano celu: wpisz masę docelową w kg (np. 65) albo wyczyść pole."
            return
        }
        viewModelScope.launch {
            runCatching {
                api.bodyWeightTarget(
                    pl.cksslavia.slavsztanga.data.WeightTargetBody(kg),
                )
            }.onSuccess {
                bodyTargetKg = kg
                info = if (kg == null) "Usunięto cel masy ciała." else "Zapisano cel masy ciała."
            }.onFailure { info = "Nie udało się zapisać celu masy ciała." }
        }
    }

    fun deleteBody(entry: BodyWeightEntry) {
        if (deletingBodyDate != null) return
        viewModelScope.launch {
            deletingBodyDate = entry.recordedOn
            info = null
            runCatching { api.deleteBodyWeight(entry.recordedOn) }
                .onSuccess {
                    info = "Usunięto wpis masy ciała."
                    loadRecords()
                }
                .onFailure { info = "Nie udało się usunąć wpisu masy ciała." }
            deletingBodyDate = null
        }
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadLogs() }
    var query by androidx.compose.runtime.remember { mutableStateOf("") }
    var clearOpen by androidx.compose.runtime.remember { mutableStateOf(false) }
    val visibleLogs = model.logs.filter { log ->
        query.isBlank() ||
            log.date.contains(query) ||
            log.notes.contains(query, ignoreCase = true) ||
            log.title.orEmpty().contains(query, ignoreCase = true) ||
            log.locationName.orEmpty().contains(query, ignoreCase = true)
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = nestedAboveBottomBarInsets(), topBar = { SubBar("Historia", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (model.loading && model.logs.isEmpty()) {
                SkeletonList()
            } else if (model.logs.isEmpty() && model.loadError != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Nie udało się wczytać historii", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text(model.loadError ?: "", color = MaterialTheme.colorScheme.error)
                        Button(onClick = { model.loadLogs() }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = Pill) { Text("Spróbuj ponownie") }
                    }
                }
            } else if (model.logs.isEmpty()) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Brak wpisów", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("Zapisz dzisiejszy trening, a historia pojawi się tutaj.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(48.dp), shape = Pill) { Text("Wróć do treningu") }
                    }
                }
            }
            if (model.logs.size > 4) {
                MinimalSearchField(query, { query = it }, "Szukaj w historii")
            }
            model.historyMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            }
            if (model.logs.isNotEmpty()) {
                OutlinedButton(
                    onClick = { clearOpen = true },
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Wyczyść historię", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
            if (clearOpen) {
                MinimalSheet(title = "Wyczyścić historię treningów?", onDismiss = { clearOpen = false }) {
                    Text(
                        "Usuniesz wszystkie wpisy treningów (${model.logs.size}). Serie i komentarze znikną, " +
                            "a statystyki i osiągnięcia zostaną przeliczone. Rekordy i masa ciała zostają. " +
                            "Tej operacji nie da się cofnąć.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    Button(
                        onClick = { model.clearHistory { clearOpen = false } },
                        enabled = !model.clearingHistory,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(
                            if (model.clearingHistory) "Usuwanie…" else "Usuń wszystkie wpisy",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = { clearOpen = false },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Anuluj") }
                }
            }
            if (model.logs.isNotEmpty() && visibleLogs.isEmpty()) {
                MinimalEmptyState(
                    Icons.Filled.History,
                    "Nic tu nie ma",
                    "Żaden trening nie pasuje do wyszukiwania.",
                    "Wyczyść wyszukiwanie",
                ) { query = "" }
            }
            visibleLogs.forEachIndexed { index, log ->
                StaggeredItem(index) {
                var open by androidx.compose.runtime.remember(log.id) { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { open = !open },
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(log.title?.takeIf { it.isNotBlank() } ?: log.date, fontWeight = FontWeight.Bold)
                        Text(
                            "${log.date} · ${log.sets.count { !it.skipped }} serii",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        if (log.notes.isNotBlank()) Text(log.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        if (open) {
                            log.sets.groupBy { it.exerciseName.ifBlank { "Ćwiczenie" } }.forEach { (name, sets) ->
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                                sets.forEach { set ->
                                    Text(
                                        if (set.skipped) "${set.setIndex}. pominięta"
                                        else "${set.setIndex}. ${set.weightKg} kg × ${set.reps}" +
                                            if (set.success) "" else " · nieudana",
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        log.comments.orEmpty().forEach { comment ->
                            Text(
                                "Komentarz trenera (${comment.authorName}): ${comment.body}",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
