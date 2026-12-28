package pl.cksslavia.slavsztanga.trener

import android.content.Context
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.util.parseKg
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

// ---------------------------------------------------------------------------
// Kreator planów aplikacji trenera — premium edytor planów i szablonów
// tygodnia na istniejących endpointach backendu (plany, słownik, szablony,
// przypisania z powiadomieniem „plan dodany").
// ---------------------------------------------------------------------------

data class PlanDraft(
    val planId: String? = null,
    val name: String = "",
    val notes: String = "",
    val kind: String = "day",
    val items: List<DraftItem> = emptyList(),
    /** Wersja planu z serwera, na której oparto edycję (konflikty offline). */
    val baseUpdatedAt: String? = null,
    /** Stabilny client_id kolejki zapisu (idempotencja nowego planu). */
    val clientId: String? = null,
    /** Czas zakolejkowania zapisu offline; null = zwykły szkic. */
    val queuedAt: Long? = null,
)

/** Ostatnie dane kreatora do pracy offline (plany, słownik, zawodnicy). */
data class CreatorSnapshot(
    val plans: List<PlanRow> = emptyList(),
    val templates: List<WeekTemplateRow> = emptyList(),
    val exercises: List<ExerciseRow> = emptyList(),
    val tags: List<TagRow> = emptyList(),
    val athletes: List<AthleteRow> = emptyList(),
    val groups: List<GroupRow> = emptyList(),
)

@HiltViewModel
class PlanCreatorViewModel @Inject constructor(
    private val api: TrainerApi,
    private val shared: pl.cksslavia.slavsztanga.data.SlavApi,
    private val offline: pl.cksslavia.slavsztanga.data.OfflineStore,
    private val outbox: pl.cksslavia.slavsztanga.data.db.OutboxDao,
    private val session: pl.cksslavia.slavsztanga.data.SessionStore,
    @ApplicationContext private val contextRef: Context,
) : ViewModel() {
    /** true po ostatnim zapisie zakolejkowanym offline (toast w edytorze). */
    var lastSaveQueued by mutableStateOf(false)
    var fromCache by mutableStateOf(false)
    var plans by mutableStateOf<List<PlanRow>>(emptyList())
    var templates by mutableStateOf<List<WeekTemplateRow>>(emptyList())
    var exercises by mutableStateOf<List<ExerciseRow>>(emptyList())
    var tags by mutableStateOf<List<TagRow>>(emptyList())
    var athletes by mutableStateOf<List<AthleteRow>>(emptyList())
    var groups by mutableStateOf<List<GroupRow>>(emptyList())
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var loadError by mutableStateOf<String?>(null)
    /** Plany długoterminowe (programy) i ich realizacja. */
    var programs by mutableStateOf<List<pl.cksslavia.slavsztanga.data.ProgramSummary>>(emptyList())
    var programRealizations by mutableStateOf<Map<String, pl.cksslavia.slavsztanga.data.ProgramRealization>>(emptyMap())
    var programsLoading by mutableStateOf(false)
    var programsError by mutableStateOf<String?>(null)

    private val recordsCache = mutableMapOf<String, Map<String, Double>>()
    private val prefs = contextRef.getSharedPreferences("plan_creator_drafts", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts = _toasts.asSharedFlow()

    fun toast(message: String) {
        _toasts.tryEmit(message)
    }

    init {
        refresh()
        loadPrograms()
    }

    fun loadPrograms() {
        viewModelScope.launch {
            programsLoading = true
            try {
                val list = shared.programs().programs
                programs = list
                programRealizations = list.take(20).mapNotNull { program ->
                    runCatching { shared.programRealization(program.id) }.getOrNull()
                        ?.let { program.id to it }
                }.toMap()
                programsError = null
            } catch (e: Exception) {
                programsError = ApiErrors.message(e, "Nie udało się wczytać programów.")
            } finally {
                programsLoading = false
            }
        }
    }

    fun deleteProgramDraft(program: pl.cksslavia.slavsztanga.data.ProgramSummary) {
        viewModelScope.launch {
            try {
                shared.deleteProgram(program.id)
                programs = programs.filterNot { it.id == program.id }
                programRealizations = programRealizations - program.id
                toast("Szkic programu „${program.name}” usunięty.")
            } catch (e: Exception) {
                toast(ApiErrors.message(e, "Nie udało się usunąć szkicu programu."))
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (plans.isEmpty()) loading = true
            try {
                plans = api.plans(includeArchived = true)
                // Częściowy błąd nie kasuje danych do pustych list: zostają
                // poprzednie, a loadError mówi wprost, co się nie wczytało.
                val failed = mutableListOf<String>()
                suspend fun <T> part(name: String, current: T, fetch: suspend () -> T): T =
                    runCatching { fetch() }.getOrElse { failed += name; current }
                templates = part("szablony tygodnia", templates) { api.weekTemplates() }
                exercises = part("słownik ćwiczeń", exercises) { api.exercises() }
                tags = part("tagi", tags) { api.tags().filter { !it.archived } }
                athletes = part("zawodnicy", athletes) { api.athletes() }
                groups = part("grupy", groups) { api.groups() }
                loadError = if (failed.isEmpty()) {
                    null
                } else {
                    "Nie udało się wczytać: ${failed.joinToString(", ")}. " +
                        "Pokazuję poprzednie dane — sprawdź połączenie i odśwież."
                }
                fromCache = false
                if (failed.isEmpty()) {
                    offline.write(
                        "creator_snapshot",
                        CreatorSnapshot(plans, templates, exercises, tags, athletes, groups),
                    )
                }
            } catch (e: Exception) {
                // Kreator offline: plany i słownik z ostatniego pobrania.
                val hit = offline.read("creator_snapshot", CreatorSnapshot::class.java)
                if (hit != null) {
                    plans = hit.value.plans
                    templates = hit.value.templates
                    exercises = hit.value.exercises
                    tags = hit.value.tags
                    athletes = hit.value.athletes
                    groups = hit.value.groups
                    fromCache = true
                    loadError = null
                } else {
                    loadError = ApiErrors.message(e, "Nie udało się wczytać planów.")
                }
            } finally {
                loading = false
            }
        }
    }

    suspend fun planDetail(id: String): PlanDetail = try {
        api.plan(id).also { offline.write("plan_detail_$id", it) }
    } catch (e: Exception) {
        offline.read("plan_detail_$id", PlanDetail::class.java)?.value ?: throw e
    }

    /** Czy zakolejkowany zapis szkicu nadal czeka (albo ma konflikt). */
    suspend fun draftStillQueued(draft: PlanDraft): Boolean {
        val clientId = draft.clientId ?: return false
        if (draft.queuedAt == null) return false
        return outbox.all().any { it.clientId == clientId }
    }

    suspend fun recordsFor(athleteId: String): Map<String, Double> {
        recordsCache[athleteId]?.let { return it }
        val records = runCatching { api.records(athleteId).current.asMap() }
            .getOrElse {
                toast("Nie udało się wczytać rekordów zawodnika — podgląd kg może być niepełny.")
                emptyMap()
            }
        recordsCache[athleteId] = records
        return records
    }

    /**
     * Zapis planu: online od razu, offline do kolejki (szkic zostaje na
     * telefonie do czasu synchronizacji albo rozstrzygnięcia konfliktu).
     * Konflikt wersji (409) też zostawia szkic — serwer wygrywa do czasu
     * ręcznego ponownego zapisu przez trenera.
     */
    suspend fun savePlan(draft: PlanDraft): PlanDetail {
        lastSaveQueued = false
        val clientId = draft.clientId ?: deterministicClientId(draft)
        val body = PlanBody(
            draft.name.trim(),
            draft.kind,
            draft.notes.trim(),
            clientId = clientId,
            baseUpdatedAt = draft.baseUpdatedAt,
        )
        val items = draft.items.map { item ->
            PlanItemBody(
                exerciseId = item.exerciseId,
                sets = item.sets.trim().toInt(),
                reps = item.reps.trim().toInt(),
                loadType = item.loadType,
                loadValue = parseKg(item.loadValue) ?: 0.0,
                percentBasis = item.percentBasis,
                percentExerciseId = item.percentExerciseId,
                notes = item.notes.trim(),
                tempo = item.tempo.trim(),
                complexKey = item.complexKey.trim(),
                setLoads = item.setLoads.takeIf { it.isNotEmpty() },
                setLoadTypes = item.setLoadTypes.takeIf { item.setLoads.isNotEmpty() },
                setReps = item.setReps.takeIf { item.setLoads.isNotEmpty() },
                section = item.section,
            )
        }
        try {
            val saved = if (draft.planId == null) {
                api.createPlan(body)
            } else {
                api.patchPlan(draft.planId, body)
            }
            val result = api.replacePlanItems(
                saved.id,
                PlanItemsBody(items, baseUpdatedAt = saved.updatedAt),
            )
            clearDraft(draftKey(draft.planId))
            refresh()
            return result
        } catch (_: java.io.IOException) {
            val queued = pl.cksslavia.slavsztanga.data.QueuedPlanSave(
                planId = draft.planId,
                clientId = clientId,
                body = pl.cksslavia.slavsztanga.data.PlanSaveBody(
                    name = body.name,
                    kind = body.kind,
                    notes = body.notes,
                    clientId = clientId,
                    baseUpdatedAt = draft.baseUpdatedAt,
                ),
                items = items.map { item ->
                    pl.cksslavia.slavsztanga.data.PlanItemSaveBody(
                        exerciseId = item.exerciseId,
                        sets = item.sets,
                        reps = item.reps,
                        loadType = item.loadType,
                        loadValue = item.loadValue,
                        percentBasis = item.percentBasis,
                        percentExerciseId = item.percentExerciseId,
                        notes = item.notes,
                        tempo = item.tempo,
                        complexKey = item.complexKey,
                        setLoads = item.setLoads,
                        setLoadTypes = item.setLoadTypes,
                        setReps = item.setReps,
                        section = item.section,
                    )
                },
                baseUpdatedAt = draft.baseUpdatedAt,
            )
            offline.enqueue(
                pl.cksslavia.slavsztanga.data.db.OutboxEntity.KIND_PLAN_SAVE,
                clientId,
                queued,
            )
            persistDraft(
                draftKey(draft.planId),
                draft.copy(clientId = clientId, queuedAt = System.currentTimeMillis()),
            )
            pl.cksslavia.slavsztanga.data.SyncWorker.enqueue(contextRef)
            lastSaveQueued = true
            return PlanDetail(
                id = draft.planId ?: clientId,
                name = body.name,
                kind = body.kind,
                notes = body.notes,
            )
        }
    }

    /**
     * Stabilny client_id zapisu: ponowne zakolejkowanie tego samego planu
     * nadpisuje wpis kolejki zamiast tworzyć drugi plan po synchronizacji.
     */
    private fun deterministicClientId(draft: PlanDraft): String {
        val seed = "${session.userId()}:${draft.planId ?: "new:${draft.name.trim().lowercase()}"}"
        return UUID.nameUUIDFromBytes(seed.toByteArray(Charsets.UTF_8)).toString()
    }

    fun act(ok: String, block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
                toast(ok)
                refresh()
            } catch (e: Exception) {
                toast(ApiErrors.message(e))
            } finally {
                busy = false
            }
        }
    }

    fun duplicatePlan(plan: PlanRow) = act("Plan „${plan.name}” zduplikowany.") {
        api.copyPlan(plan.id, CopyBody(null))
    }

    fun archivePlan(plan: PlanRow) = act("Plan „${plan.name}” przeniesiony do archiwum.") {
        api.archivePlan(plan.id)
    }

    fun restorePlan(plan: PlanRow) = act("Plan „${plan.name}” przywrócony z archiwum.") {
        api.restorePlan(plan.id)
    }

    fun duplicateTemplate(template: WeekTemplateRow) = act("Szablon „${template.name}” zduplikowany.") {
        api.copyWeekTemplate(template.id, CopyBody(null))
    }

    fun deleteTemplate(template: WeekTemplateRow) = act("Szablon „${template.name}” usunięty.") {
        api.deleteWeekTemplate(template.id)
    }

    suspend fun saveTemplate(id: String?, name: String, days: Map<Int, String>) {
        val body = WeekTemplateBody(
            name.trim(),
            days.entries.sortedBy { it.key }.map { TemplateDayBody(it.key, it.value) },
        )
        if (id == null) api.createWeekTemplate(body) else api.patchWeekTemplate(id, body)
        refresh()
    }

    suspend fun assignPlan(planId: String, date: LocalDate, athleteIds: List<String>, groupId: String?): Int {
        val result = api.assign(planId, AssignBody(date.toString(), athleteIds, groupId))
        refresh()
        return result.assigned
    }

    suspend fun assignTemplate(templateId: String, weekStart: LocalDate, athleteIds: List<String>, groupId: String?): Int {
        val result = api.assignWeekTemplate(
            templateId,
            WeekAssignBody(weekStart.toString(), athleteIds, groupId),
        )
        refresh()
        return result.assigned
    }

    suspend fun copyWeek(from: LocalDate, athleteIds: List<String>): Int {
        val result = api.copyWeek(CopyWeekBody(from.toString(), athleteIds))
        refresh()
        return result.copied
    }

    // Szkic offline: zapis lokalny przy każdej zmianie, żeby utrata sieci
    // albo zamknięcie aplikacji nie kasowała pracy trenera na sali.
    /** Szkic per konto: inny trener na urządzeniu nie widzi cudzych szkiców. */
    fun draftKey(planId: String?): String =
        "draft_${session.userId() ?: "anon"}_${planId ?: "new"}"

    fun persistDraft(key: String, draft: PlanDraft) {
        prefs.edit().putString(key, gson.toJson(draft)).apply()
    }

    fun loadDraft(key: String): PlanDraft? {
        val raw = prefs.getString(key, null)
            // Szkice sprzed 1.4.0 (klucz bez konta) przejmujemy raz.
            ?: prefs.getString("draft_${key.substringAfterLast("_")}", null)
        return raw?.let {
            runCatching { gson.fromJson(it, PlanDraft::class.java) }.getOrNull()
        }
    }

    fun clearDraft(key: String) {
        prefs.edit().remove(key).apply()
    }
}
