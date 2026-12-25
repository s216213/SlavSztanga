package pl.cksslavia.slavsztanga.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.AthleteStart
import pl.cksslavia.slavsztanga.data.AthleteStats
import pl.cksslavia.slavsztanga.data.BodyWeightEntry
import pl.cksslavia.slavsztanga.data.FlagStore
import pl.cksslavia.slavsztanga.data.InsightsParser
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.WeightBody
import java.time.LocalDate
import javax.inject.Inject

/**
 * Historia startów + statystyki + ważenie jednego zawodnika.
 * athleteId == null oznacza własne konto (id z /me) — tak działa
 * aplikacja zawodnika; trener podaje id podopiecznego.
 * Każdy obszar ładuje się osobno: błąd statystyk nie chowa startów.
 */
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val api: SlavApi,
    private val flagStore: FlagStore,
) : ViewModel() {
    var athleteId by mutableStateOf<String?>(null)
        private set
    var displayName by mutableStateOf("")
        private set
    var weightCategory by mutableStateOf<String?>(null)
        private set

    var starts by mutableStateOf<List<AthleteStart>>(emptyList())
        private set
    var startsLoading by mutableStateOf(false)
        private set
    var startsError by mutableStateOf<String?>(null)
        private set

    var stats by mutableStateOf<AthleteStats?>(null)
        private set
    var statsLoading by mutableStateOf(false)
        private set
    var statsError by mutableStateOf<String?>(null)
        private set

    var bodyEntries by mutableStateOf<List<BodyWeightEntry>>(emptyList())
        private set
    var weighBusy by mutableStateOf(false)
        private set
    var weighInfo by mutableStateOf<String?>(null)
        private set
    var addBusy by mutableStateOf(false)
        private set
    var addInfo by mutableStateOf<String?>(null)
        private set

    private var loadedFor: String? = null

    val latestBodyWeightKg: Double?
        get() = bodyEntries.maxByOrNull { it.recordedOn }?.weightKg
            ?: stats?.bodyWeightKg

    /** Ładuje dane dla zawodnika (null = ja). Ponowne wywołanie = odświeżenie. */
    fun load(targetAthleteId: String?, targetName: String = "") {
        val key = targetAthleteId ?: "me"
        if (loadedFor == key && (startsLoading || statsLoading)) return
        loadedFor = key
        if (targetName.isNotBlank()) displayName = targetName
        viewModelScope.launch {
            flagStore.refresh(api)
            val id = targetAthleteId ?: runCatching { api.me() }.getOrNull()?.also { me ->
                displayName = me.user.displayName
                weightCategory = me.athlete?.weightCategory
            }?.user?.id
            athleteId = id
            if (id == null) {
                startsError = "Nie udało się ustalić konta zawodnika."
                statsError = startsError
                return@launch
            }
            loadStarts(id)
            loadStats(id)
            if (targetAthleteId == null) loadBodyWeights()
        }
    }

    fun refresh() {
        val key = loadedFor ?: return
        loadedFor = null
        load(if (key == "me") null else key, displayName)
    }

    private suspend fun loadStarts(id: String) {
        if (!flagStore.current.startHistory) return
        startsLoading = true
        startsError = null
        try {
            starts = InsightsParser.parseStarts(api.athleteStarts(id))
        } catch (e: Exception) {
            startsError = ApiErrors.message(e, "Nie udało się wczytać historii startów.")
        } finally {
            startsLoading = false
        }
    }

    private suspend fun loadStats(id: String) {
        if (!flagStore.current.stats) return
        statsLoading = true
        statsError = null
        try {
            val parsed = InsightsParser.parseStats(api.athleteStats(id))
            stats = parsed
            if (weightCategory == null) weightCategory = parsed.weightCategory
        } catch (e: Exception) {
            statsError = ApiErrors.message(e, "Nie udało się wczytać statystyk.")
        } finally {
            statsLoading = false
        }
    }

    private suspend fun loadBodyWeights() {
        runCatching { api.bodyWeights() }.getOrNull()?.let { list ->
            bodyEntries = list.entries
        }
    }

    /** Trener dodaje historyczny start; po zapisie lista się odświeża. */
    fun addStart(body: JsonObject, onDone: (Boolean) -> Unit) {
        val id = athleteId ?: run { onDone(false); return }
        viewModelScope.launch {
            addBusy = true
            addInfo = null
            try {
                api.createAthleteStart(id, body)
                addInfo = "Start dodany."
                loadStarts(id)
                loadStats(id)
                onDone(true)
            } catch (e: Exception) {
                addInfo = ApiErrors.message(e, "Nie udało się dodać startu.")
                onDone(false)
            } finally {
                addBusy = false
            }
        }
    }

    /**
     * Ważenie zawodnika: zapis masy na dziś przez istniejący
     * endpoint masy ciała (wpływa na Sinclair i status kategorii).
     */
    fun weighIn(weightKg: Double, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            weighBusy = true
            weighInfo = null
            try {
                api.bodyWeight(WeightBody(weightKg, LocalDate.now().toString()))
                weighInfo = "Masa zapisana: ${insightKg(weightKg)}."
                loadBodyWeights()
                athleteId?.let { loadStats(it) }
                onDone(true)
            } catch (e: Exception) {
                weighInfo = ApiErrors.message(e, "Nie udało się zapisać masy.")
                onDone(false)
            } finally {
                weighBusy = false
            }
        }
    }
}
