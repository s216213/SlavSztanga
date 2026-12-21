package pl.cksslavia.slavsztanga.trener

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.StaggeredItem
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion
import pl.cksslavia.slavsztanga.ui.SlavTokens
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt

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
    }

    fun refresh() {
        viewModelScope.launch {
            if (plans.isEmpty()) loading = true
            try {
                plans = api.plans(includeArchived = true)
                templates = runCatching { api.weekTemplates() }.getOrDefault(emptyList())
                exercises = runCatching { api.exercises() }.getOrDefault(emptyList())
                tags = runCatching { api.tags().filter { !it.archived } }.getOrDefault(emptyList())
                athletes = runCatching { api.athletes() }.getOrDefault(emptyList())
                groups = runCatching { api.groups() }.getOrDefault(emptyList())
                loadError = null
                fromCache = false
                offline.write(
                    "creator_snapshot",
                    CreatorSnapshot(plans, templates, exercises, tags, athletes, groups),
                )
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
        val records = runCatching { api.records(athleteId).current.asMap() }.getOrDefault(emptyMap())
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
                restSeconds = item.restSeconds.trim().toIntOrNull() ?: 0,
                notes = item.notes.trim(),
                tempo = item.tempo.trim(),
                complexKey = item.complexKey.trim(),
                setLoads = item.setLoads.takeIf { it.isNotEmpty() },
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
                        restSeconds = item.restSeconds,
                        notes = item.notes,
                        tempo = item.tempo,
                        complexKey = item.complexKey,
                        setLoads = item.setLoads,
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

private sealed interface CreatorRoute {
    data object Hub : CreatorRoute
    data class Editor(val planId: String?) : CreatorRoute
    data class TemplateEditor(val templateId: String?) : CreatorRoute
    data class AssignPlan(val plan: PlanRow) : CreatorRoute
    data class AssignTemplate(val template: WeekTemplateRow) : CreatorRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanCreatorRoot(model: PlanCreatorViewModel = hiltViewModel()) {
    var route by remember { mutableStateOf<CreatorRoute>(CreatorRoute.Hub) }
    val snackbar = remember { SnackbarHostState() }
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(model) {
        model.toasts.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, contentWindowInsets = WindowInsets(0, 0, 0, 0), modifier = Modifier.fillMaxSize()) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                modifier = Modifier.fillMaxSize(),
                targetState = route,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 8 }) togetherWith
                            (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 12 })
                    }
                },
                label = "planCreatorRoute",
            ) { current ->
                when (current) {
                    CreatorRoute.Hub -> PlanHub(
                        model = model,
                        onNewPlan = { route = CreatorRoute.Editor(null) },
                        onEditPlan = { route = CreatorRoute.Editor(it.id) },
                        onAssignPlan = { route = CreatorRoute.AssignPlan(it) },
                        onNewTemplate = { route = CreatorRoute.TemplateEditor(null) },
                        onEditTemplate = { route = CreatorRoute.TemplateEditor(it.id) },
                        onAssignTemplate = { route = CreatorRoute.AssignTemplate(it) },
                    )
                    is CreatorRoute.Editor -> PlanEditorScreen(
                        model = model,
                        planId = current.planId,
                        onBack = { route = CreatorRoute.Hub },
                        onSaved = { route = CreatorRoute.Hub },
                    )
                    is CreatorRoute.TemplateEditor -> WeekTemplateEditorScreen(
                        model = model,
                        templateId = current.templateId,
                        onBack = { route = CreatorRoute.Hub },
                        onSaved = { route = CreatorRoute.Hub },
                        onNewPlan = { route = CreatorRoute.Editor(null) },
                    )
                    is CreatorRoute.AssignPlan -> AssignScreen(
                        model = model,
                        title = "Przypisz plan",
                        subtitle = current.plan.name,
                        weekMode = false,
                        onBack = { route = CreatorRoute.Hub },
                        onAssign = { date, athleteIds, groupId ->
                            model.assignPlan(current.plan.id, date, athleteIds, groupId)
                        },
                    )
                    is CreatorRoute.AssignTemplate -> AssignScreen(
                        model = model,
                        title = "Przypisz szablon tygodnia",
                        subtitle = current.template.name,
                        weekMode = true,
                        onBack = { route = CreatorRoute.Hub },
                        onAssign = { date, athleteIds, groupId ->
                            model.assignTemplate(current.template.id, date, athleteIds, groupId)
                        },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Hub: lista planów i szablonów tygodnia
// ---------------------------------------------------------------------------

@Composable
private fun PlanHub(
    model: PlanCreatorViewModel,
    onNewPlan: () -> Unit,
    onEditPlan: (PlanRow) -> Unit,
    onAssignPlan: (PlanRow) -> Unit,
    onNewTemplate: () -> Unit,
    onEditTemplate: (WeekTemplateRow) -> Unit,
    onAssignTemplate: (WeekTemplateRow) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var copyWeekOpen by remember { mutableStateOf(false) }
    val visiblePlans = model.plans.filter { plan ->
        val matchesQuery = query.isBlank() ||
            plan.name.contains(query, ignoreCase = true) ||
            plan.notes.contains(query, ignoreCase = true)
        val matchesFilter = when (filter) {
            "template" -> plan.kind == "template" && !plan.archived
            "day" -> plan.kind != "template" && !plan.archived
            "archived" -> plan.archived
            else -> !plan.archived
        }
        matchesQuery && matchesFilter
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item {
            CreatorHero(
                title = "Kreator planów",
                body = "Twórz plany i szablony tygodnia, układaj ćwiczenia przeciąganiem i przypisuj je zawodnikom z powiadomieniem.",
                actionLabel = "Nowy plan",
                onAction = onNewPlan,
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj planu") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "all" to "Wszystkie",
                    "day" to "Plany dnia",
                    "template" to "Szablony planów",
                    "archived" to "Archiwum",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = filter == id,
                        onClick = { filter = id },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
        }
        if (model.loading) {
            items(4) { CreatorSkeleton() }
        } else if (model.loadError != null && model.plans.isEmpty()) {
            item {
                CreatorEmpty(
                    "Nie udało się wczytać planów",
                    model.loadError ?: "Sprawdź połączenie i spróbuj ponownie.",
                    "Odśwież",
                ) { model.refresh() }
            }
        } else if (visiblePlans.isEmpty()) {
            item {
                CreatorEmpty(
                    if (filter == "archived") "Archiwum jest puste" else "Brak planów",
                    if (query.isNotBlank()) {
                        "Żaden plan nie pasuje do „$query”. Zmień wyszukiwanie albo utwórz nowy plan."
                    } else {
                        "Utwórz pierwszy plan: dodaj ćwiczenia ze słownika, ustaw serie i obciążenie w kg albo % rekordu."
                    },
                    "Nowy plan",
                ) { onNewPlan() }
            }
        }
        itemsIndexed(visiblePlans, key = { _, plan -> plan.id }) { index, plan ->
            StaggeredItem(index) {
                PlanCard(
                    plan = plan,
                    busy = model.busy,
                    onEdit = { onEditPlan(plan) },
                    onAssign = { onAssignPlan(plan) },
                    onDuplicate = { model.duplicatePlan(plan) },
                    onArchiveToggle = {
                        if (plan.archived) model.restorePlan(plan) else model.archivePlan(plan)
                    },
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Szablony tygodnia", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text(
                        "Ułóż plany na 1–7 dni i przypisuj cały tydzień naraz.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                OutlinedButton(onClick = onNewTemplate, shape = Pill, modifier = Modifier.height(46.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Nowy", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (!model.loading && model.templates.isEmpty()) {
            item {
                CreatorEmpty(
                    "Brak szablonów tygodnia",
                    "Zbuduj tydzień treningowy z istniejących planów, np. poniedziałek rwanie, środa podrzut, piątek dwubój.",
                    "Nowy szablon",
                ) { onNewTemplate() }
            }
        }
        items(model.templates, key = { it.id }) { template ->
            TemplateCard(
                template = template,
                busy = model.busy,
                onEdit = { onEditTemplate(template) },
                onAssign = { onAssignTemplate(template) },
                onDuplicate = { model.duplicateTemplate(template) },
                onDelete = { model.deleteTemplate(template) },
            )
        }
        item {
            OutlinedButton(
                onClick = { copyWeekOpen = true },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Kopiuj przypisania tygodnia na następny", fontWeight = FontWeight.Bold)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if (copyWeekOpen) {
        CopyWeekSheet(model = model, onDismiss = { copyWeekOpen = false })
    }
}

@Composable
private fun CreatorHero(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    // Hero marki: stały gradient czerwieni Slavii w obu motywach, żeby
    // biały tekst był czytelny także w jasnym (primaryContainer jest tam jasny).
    Surface(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier.background(
                Brush.linearGradient(
                    listOf(SlavTokens.BrandRed, SlavTokens.BrandRedDeep),
                ),
            ).padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = Color.White)
                    }
                    Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
                }
                Text(body, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
                Button(
                    onClick = onAction,
                    shape = Pill,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = SlavTokens.BrandRed,
                    ),
                    modifier = Modifier.height(50.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun PlanCard(
    plan: PlanRow,
    busy: Boolean,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDuplicate: () -> Unit,
    onArchiveToggle: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    plan.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${plan.itemCount} ${exerciseWord(plan.itemCount)}" +
                        if (plan.notes.isNotBlank()) " · ${plan.notes}" else "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CreatorBadge(
                when {
                    plan.archived -> "Archiwum"
                    plan.kind == "template" -> "Szablon"
                    else -> "Plan dnia"
                },
                if (plan.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje planu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Edytuj w kreatorze") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() },
                    )
                    if (!plan.archived) {
                        DropdownMenuItem(
                            text = { Text("Przypisz zawodnikom") },
                            leadingIcon = { Icon(Icons.Filled.Send, contentDescription = null) },
                            onClick = { menu = false; onAssign() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (plan.archived) "Przywróć z archiwum" else "Archiwizuj") },
                        leadingIcon = {
                            Icon(
                                if (plan.archived) Icons.Filled.Restore else Icons.Filled.Archive,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menu = false
                            if (plan.archived) onArchiveToggle() else confirmArchive = true
                        },
                    )
                }
            }
        }
        if (!plan.archived) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onEdit,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edytuj", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAssign,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Przypisz", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Archiwizować plan?") },
            text = { Text("„${plan.name}” zniknie z aktywnej listy. Przypisane treningi zostaną, a plan przywrócisz z archiwum.") },
            confirmButton = {
                TextButton(onClick = { confirmArchive = false; onArchiveToggle() }) { Text("Archiwizuj") }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchive = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun TemplateCard(
    template: WeekTemplateRow,
    busy: Boolean,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(template.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    template.days.sortedBy { it.weekday }.joinToString(" · ") { day ->
                        "${PlanEditorLogic.weekDayNames[day.weekday - 1].take(3)}: ${day.planName}"
                    }.ifBlank { "Brak dni" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CreatorBadge("${template.days.size} dni", successColor())
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje szablonu")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Edytuj szablon") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Przypisz tydzień") },
                        leadingIcon = { Icon(Icons.Filled.Send, contentDescription = null) },
                        onClick = { menu = false; onAssign() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menu = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Usuń szablon") },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = { menu = false; confirmDelete = true },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onEdit,
                enabled = !busy,
                shape = Pill,
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Edytuj", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onAssign,
                enabled = !busy,
                shape = Pill,
                modifier = Modifier.weight(1f).height(46.dp),
            ) { Text("Przypisz tydzień", fontWeight = FontWeight.Bold) }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć szablon tygodnia?") },
            text = { Text("„${template.name}” zostanie usunięty. Plany dni i już przypisane treningi zostaną.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") }
            },
        )
    }
}

internal fun exerciseWord(count: Int): String = when {
    count == 1 -> "ćwiczenie"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "ćwiczenia"
    else -> "ćwiczeń"
}

@Composable
internal fun CreatorCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
internal fun CreatorBadge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.15f)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
internal fun CreatorEmpty(title: String, body: String, cta: String? = null, onCta: (() -> Unit)? = null) {
    CreatorCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(58.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, textAlign = TextAlign.Center)
            Text(
                body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            if (cta != null && onCta != null) {
                Button(onClick = onCta, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Text(cta, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun CreatorSkeleton() {
    val reducedMotion = rememberReducedMotion()
    val alpha by animateFloatAsState(
        targetValue = 0.45f,
        animationSpec = if (reducedMotion) tween(0) else tween(700),
        label = "creatorSkeleton",
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
        modifier = Modifier.fillMaxWidth().height(104.dp),
    ) {}
}

// ---------------------------------------------------------------------------
// Edytor planu
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanEditorScreen(
    model: PlanCreatorViewModel,
    planId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var loading by remember { mutableStateOf(planId != null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("day") }
    var items by remember { mutableStateOf<List<DraftItem>>(emptyList()) }
    var editingKey by remember { mutableStateOf<String?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var previewAthlete by remember { mutableStateOf<AthleteRow?>(null) }
    var previewRecords by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var draftRestored by remember { mutableStateOf(false) }
    var baseUpdatedAt by remember { mutableStateOf<String?>(null) }
    var draftClientId by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val draftKey = model.draftKey(planId)

    LaunchedEffect(planId) {
        val stored = model.loadDraft(draftKey)
        // Szkic zakolejkowany offline, który już się zsynchronizował,
        // nie nadpisuje świeżej wersji z serwera.
        val draft = if (stored != null && stored.queuedAt != null &&
            !model.draftStillQueued(stored)
        ) {
            model.clearDraft(draftKey)
            null
        } else {
            stored
        }
        baseUpdatedAt = draft?.baseUpdatedAt
        draftClientId = draft?.clientId
        if (planId == null) {
            if (draft != null && (draft.name.isNotBlank() || draft.items.isNotEmpty())) {
                name = draft.name
                notes = draft.notes
                kind = draft.kind
                items = draft.items
                draftRestored = true
            }
            loading = false
            return@LaunchedEffect
        }
        try {
            val detail = model.planDetail(planId)
            if (baseUpdatedAt == null) baseUpdatedAt = detail.updatedAt
            if (draft != null && draft.items.isNotEmpty()) {
                name = draft.name
                notes = draft.notes
                kind = draft.kind
                items = draft.items
                draftRestored = true
            } else {
                name = detail.name
                notes = detail.notes
                kind = detail.kind
                items = detail.items.map { item ->
                    DraftItem(
                        key = item.id.ifBlank { UUID.randomUUID().toString() },
                        exerciseId = item.exerciseId,
                        exerciseName = item.exerciseName,
                        category = item.category,
                        recordLift = item.recordLift,
                        sets = item.sets.toString(),
                        reps = item.reps.toString(),
                        loadType = item.loadType.ifBlank { "percent" },
                        loadValue = formatKgInput(item.loadValue),
                        percentBasis = item.percentBasis,
                        percentExerciseId = item.percentExerciseId,
                        percentExerciseName = item.sourceName,
                        percentExerciseRecordLift = model.exercises
                            .firstOrNull { it.id == item.percentExerciseId }?.recordLift,
                        restSeconds = item.restSeconds.toString(),
                        notes = item.notes,
                        tempo = item.tempo,
                        complexKey = item.complexKey,
                        setLoads = item.setLoads,
                        section = item.section,
                    )
                }
            }
        } catch (e: Exception) {
            loadError = ApiErrors.message(e, "Nie udało się wczytać planu.")
        } finally {
            loading = false
        }
    }

    // Autoszkic offline: każda zmiana ląduje lokalnie po krótkiej pauzie.
    LaunchedEffect(name, notes, kind, items, loading) {
        if (loading) return@LaunchedEffect
        delay(500)
        if (name.isNotBlank() || items.isNotEmpty()) {
            model.persistDraft(
                draftKey,
                PlanDraft(planId, name, notes, kind, items, baseUpdatedAt, draftClientId),
            )
        }
    }

    LaunchedEffect(previewAthlete?.userId) {
        previewRecords = previewAthlete?.let { model.recordsFor(it.userId) } ?: emptyMap()
    }

    fun mutate(next: List<DraftItem>) {
        items = next
        dirty = true
        saveError = null
    }

    fun updateItem(key: String, transform: (DraftItem) -> DraftItem) {
        mutate(items.map { if (it.key == key) transform(it) else it })
    }

    val planError = PlanEditorLogic.validatePlan(name, items)
    val totalSets = items.sumOf { it.sets.trim().toIntOrNull() ?: 0 }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                // Ekran siedzi pod paskiem aplikacji trenera — bez insetu
                // status bara, inaczej nad tytułem robi się pusta dziura.
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            if (planId == null) "Nowy plan" else "Edytuj plan",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                        )
                        Text(
                            when {
                                saving -> "Zapisuję…"
                                draftRestored && dirty -> "Szkic zapisany na telefonie"
                                draftRestored -> "Przywrócono szkic z telefonu"
                                dirty -> "Niezapisane zmiany · szkic na telefonie"
                                else -> "Kreator planów"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (dirty) confirmLeave = true else onBack() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć do planów")
                    }
                },
                actions = {
                    IconButton(onClick = { preview = !preview }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Visibility,
                            contentDescription = if (preview) "Wróć do edycji" else "Podgląd jak u zawodnika",
                            tint = if (preview) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
            ) {
                Column(
                    Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimatedVisibility(visible = saveError != null) {
                        Text(
                            saveError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (planError != null && items.isNotEmpty()) {
                        Text(
                            planError,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${items.size} ${exerciseWord(items.size)} · $totalSets serii",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                if (preview) "Podgląd zawodnika" else "Przeciągnij uchwyt, aby zmienić kolejność",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        Button(
                            onClick = {
                                if (planError != null) {
                                    model.toast(planError)
                                    return@Button
                                }
                                scope.launch {
                                    saving = true
                                    saveError = null
                                    try {
                                        model.savePlan(
                                            PlanDraft(
                                                planId, name, notes, kind, items,
                                                baseUpdatedAt, draftClientId,
                                            ),
                                        )
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        model.toast(
                                            if (model.lastSaveQueued) {
                                                "Zapisano offline — plan wyśle się po odzyskaniu sieci."
                                            } else {
                                                "Plan „${name.trim()}” zapisany."
                                            },
                                        )
                                        onSaved()
                                    } catch (e: Exception) {
                                        // Szkic zostaje na telefonie — zapis można ponowić.
                                        model.persistDraft(
                                            draftKey,
                                            PlanDraft(
                                                planId, name, notes, kind, items,
                                                baseUpdatedAt, draftClientId,
                                            ),
                                        )
                                        saveError = ApiErrors.message(e) +
                                            " Szkic jest zapisany na telefonie — spróbuj zapisać ponownie."
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                            enabled = !saving && !loading,
                            shape = Pill,
                            modifier = Modifier.height(54.dp),
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Filled.Save, contentDescription = null)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (saveError != null) "Zapisz ponownie" else "Zapisz plan",
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading -> Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(4) { CreatorSkeleton() }
                }
                loadError != null -> Column(Modifier.fillMaxSize().padding(16.dp)) {
                    CreatorEmpty("Nie udało się wczytać planu", loadError ?: "", "Wróć") { onBack() }
                }
                preview -> PlanAthletePreview(
                    name = name,
                    notes = notes,
                    items = items,
                    athletes = model.athletes,
                    selectedAthlete = previewAthlete,
                    records = previewRecords,
                    onSelectAthlete = { previewAthlete = it },
                )
                else -> PlanEditorBody(
                    name = name,
                    notes = notes,
                    kind = kind,
                    items = items,
                    exercises = model.exercises,
                    athletes = model.athletes,
                    previewAthlete = previewAthlete,
                    previewRecords = previewRecords,
                    draftRestored = draftRestored,
                    onName = { name = it; dirty = true },
                    onNotes = { notes = it; dirty = true },
                    onKind = { kind = it; dirty = true },
                    onSelectAthlete = { previewAthlete = it },
                    onEditItem = { key -> editingKey = key },
                    onRemoveItem = { key -> mutate(items.filterNot { it.key == key }) },
                    onDuplicateItem = { key ->
                        val index = items.indexOfFirst { it.key == key }
                        if (index >= 0 && items.size < PlanEditorLogic.MAX_ITEMS) {
                            val copy = items[index].copy(key = UUID.randomUUID().toString())
                            mutate(items.toMutableList().apply { add(index + 1, copy) })
                            editingKey = copy.key
                        }
                    },
                    onMove = { from, to -> mutate(PlanEditorLogic.move(items, from, to)) },
                    onAddExercise = { pickerOpen = true },
                    onDiscardDraft = {
                        model.clearDraft(draftKey)
                        draftRestored = false
                        dirty = false
                        if (planId == null) {
                            name = ""
                            notes = ""
                            items = emptyList()
                        } else {
                            // Ponowne wejście wczyta wersję z serwera.
                            onBack()
                        }
                    },
                )
            }
        }
    }

    items.firstOrNull { it.key == editingKey }?.let { editingItem ->
        PlanItemEditorSheet(
            item = editingItem,
            exercises = model.exercises,
            records = previewRecords,
            athleteName = previewAthlete?.displayName,
            onDismiss = { editingKey = null },
            onUpdate = { transform -> updateItem(editingItem.key, transform) },
            onRemove = {
                mutate(items.filterNot { it.key == editingItem.key })
                editingKey = null
            },
            onDuplicate = {
                val index = items.indexOfFirst { it.key == editingItem.key }
                if (index >= 0 && items.size < PlanEditorLogic.MAX_ITEMS) {
                    val copy = items[index].copy(key = UUID.randomUUID().toString())
                    mutate(items.toMutableList().apply { add(index + 1, copy) })
                    editingKey = copy.key
                }
            },
        )
    }
    if (pickerOpen) {
        ExercisePickerSheet(
            exercises = model.exercises,
            tags = model.tags,
            alreadyInPlan = items.map { it.exerciseId }.toSet(),
            onDismiss = { pickerOpen = false },
            onPick = { exercise ->
                if (items.size >= PlanEditorLogic.MAX_ITEMS) {
                    model.toast("Plan może mieć do ${PlanEditorLogic.MAX_ITEMS} ćwiczeń.")
                } else {
                    val item = DraftItem(
                        key = UUID.randomUUID().toString(),
                        exerciseId = exercise.id,
                        exerciseName = exercise.name,
                        category = exercise.category,
                        recordLift = exercise.recordLift,
                        loadType = if (exercise.recordLift != null) "percent" else "kg",
                        loadValue = if (exercise.recordLift != null) "70" else "40",
                    )
                    mutate(items + item)
                    editingKey = item.key
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.toast("Dodano: ${exercise.name}")
                }
            },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Wyjść bez zapisu na serwer?") },
            text = { Text("Szkic planu jest zapisany na telefonie i przywrócisz go przy ponownym otwarciu kreatora.") },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; onBack() }) { Text("Wyjdź") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Zostań") }
            },
        )
    }
}

@Composable
private fun PlanEditorBody(
    name: String,
    notes: String,
    kind: String,
    items: List<DraftItem>,
    exercises: List<ExerciseRow>,
    athletes: List<AthleteRow>,
    previewAthlete: AthleteRow?,
    previewRecords: Map<String, Double>,
    draftRestored: Boolean,
    onName: (String) -> Unit,
    onNotes: (String) -> Unit,
    onKind: (String) -> Unit,
    onSelectAthlete: (AthleteRow?) -> Unit,
    onEditItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onDuplicateItem: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onAddExercise: () -> Unit,
    onDiscardDraft: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Gest przeciągania żyje dłużej niż jedna kompozycja — musi widzieć
    // aktualną kolejność, inaczej zamiany liczyłyby się na starej liście.
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<String, Int>() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        if (draftRestored) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Przywrócono szkic zapisany na telefonie.",
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = onDiscardDraft) { Text("Odrzuć szkic") }
                    }
                }
            }
        }
        item {
            CreatorCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = onName,
                    label = { Text("Nazwa planu") },
                    placeholder = { Text("np. Rwanie + przysiad A") },
                    singleLine = true,
                    isError = name.isNotBlank() && name.trim().length < 2,
                    supportingText = if (name.isNotBlank() && name.trim().length < 2) {
                        { Text("Nazwa ma mieć co najmniej 2 znaki") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotes,
                    label = { Text("Notatka dla zawodnika (opcjonalnie)") },
                    minLines = 1,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentedChoice(
                    options = listOf("day" to "Plan dnia", "template" to "Szablon planu"),
                    selected = kind,
                    onSelect = onKind,
                )
                Text(
                    if (kind == "template") {
                        "Szablon przy przypisaniu tworzy kopię dnia — edycja szablonu nie zmieni już przypisanych treningów."
                    } else {
                        "Plan dnia przypiszesz zawodnikom na konkretną datę."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Ćwiczenia", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text(
                        "Dotknij ćwiczenia, aby edytować je w arkuszu. Przytrzymaj uchwyt, aby zmienić kolejność.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                Button(onClick = onAddExercise, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Dodaj", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (items.isEmpty()) {
            item {
                CreatorEmpty(
                    "Plan jest pusty",
                    "Dodaj pierwsze ćwiczenie ze słownika. Obciążenie ustawisz w kg albo jako procent rekordu, także innego ćwiczenia — np. ciągi na 150% rwania.",
                    "Dodaj ćwiczenie",
                ) { onAddExercise() }
            }
        }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            val isDragging = draggingKey == item.key
            Box(
                Modifier
                    .zIndex(if (isDragging) 2f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffset.roundToInt() else 0) }
                    .graphicsLayer {
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    }
                    .then(if (isDragging) Modifier.shadow(12.dp, RoundedCornerShape(20.dp)) else Modifier)
                    .onGloballyPositioned { itemHeights[item.key] = it.size.height }
                    .animateItem(),
            ) {
                PlanItemRow(
                    index = index,
                    item = item,
                    records = previewRecords,
                    onEdit = { onEditItem(item.key) },
                    onRemove = { onRemoveItem(item.key) },
                    onDuplicate = { onDuplicateItem(item.key) },
                    dragModifier = Modifier.pointerInput(item.key, items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingKey = item.key
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                draggingKey = null
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragCancel = {
                                draggingKey = null
                                dragOffset = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount.y
                                val current = currentItems.indexOfFirst { it.key == item.key }
                                if (current >= 0) {
                                    val next = currentItems.getOrNull(current + 1)
                                    val previous = currentItems.getOrNull(current - 1)
                                    val nextHeight = next?.let { itemHeights[it.key] } ?: 0
                                    val previousHeight = previous?.let { itemHeights[it.key] } ?: 0
                                    when {
                                        next != null && nextHeight > 0 && dragOffset > nextHeight / 2f -> {
                                            currentOnMove(current, current + 1)
                                            dragOffset -= nextHeight
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        previous != null && previousHeight > 0 && dragOffset < -previousHeight / 2f -> {
                                            currentOnMove(current, current - 1)
                                            dragOffset += previousHeight
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            },
                        )
                    },
                )
            }
        }
        item {
            OutlinedButton(
                onClick = onAddExercise,
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Dodaj ćwiczenie ze słownika", fontWeight = FontWeight.Bold)
            }
        }
        item {
            AthleteKgSelector(
                athletes = athletes,
                selected = previewAthlete,
                onSelect = onSelectAthlete,
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AthleteKgSelector(
    athletes: List<AthleteRow>,
    selected: AthleteRow?,
    onSelect: (AthleteRow?) -> Unit,
) {
    CreatorCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text("Przeliczanie % na kg", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    selected?.let { "Rekordy: ${it.displayName}" }
                        ?: "Wybierz zawodnika, aby widzieć kilogramy i talerze.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (athletes.isEmpty()) {
            Text(
                "Brak zawodników — procenty zapiszą się bez podglądu kg.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text("Bez zawodnika") },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                athletes.forEach { athlete ->
                    FilterChip(
                        selected = selected?.userId == athlete.userId,
                        onClick = { onSelect(athlete) },
                        label = { Text(athlete.displayName, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(shape = Pill, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                val background by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "segmentedChoice",
                )
                Surface(
                    shape = Pill,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = background),
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f).height(46.dp).clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(value)
                    },
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanItemRow(
    index: Int,
    item: DraftItem,
    records: Map<String, Double>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDuplicate: () -> Unit,
    dragModifier: Modifier,
) {
    val errors = PlanEditorLogic.validateItem(item)
    val resolved = PlanEditorLogic.resolvedKg(item, records)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                SlavTokens.BrandRedDeep,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${index + 1}",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.exerciseName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.sets.ifBlank { "?" }}×${item.reps.ifBlank { "?" }} · ${PlanEditorLogic.loadLabel(item)}" +
                        (resolved?.let { " · ${PlanEditorLogic.formatNumber(it)} kg" } ?: "") +
                        if ((item.restSeconds.toIntOrNull() ?: 0) > 0) " · przerwa ${item.restSeconds}s" else "",
                    color = if (errors.hasErrors) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje ćwiczenia")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edytuj") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Usuń", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = { menuOpen = false; confirmRemove = true },
                    )
                }
            }
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(dragModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.DragHandle,
                    contentDescription = "Przeciągnij, aby zmienić kolejność",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Usunąć ćwiczenie z planu?") },
            text = { Text("„${item.exerciseName}” zniknie z tego planu po zapisaniu.") },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Anuluj") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanItemEditorSheet(
    item: DraftItem,
    exercises: List<ExerciseRow>,
    records: Map<String, Double>,
    athleteName: String?,
    onDismiss: () -> Unit,
    onUpdate: ((DraftItem) -> DraftItem) -> Unit,
    onRemove: () -> Unit,
    onDuplicate: () -> Unit,
) {
    val errors = PlanEditorLogic.validateItem(item)
    val resolved = PlanEditorLogic.resolvedKg(item, records)
    var sourcePickerOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.exerciseName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Edycja ćwiczenia · zmiany zapisują się w szkicu planu",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                Button(onClick = onDismiss, shape = Pill, modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gotowe", fontWeight = FontWeight.ExtraBold)
                }
            }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        value = item.sets,
                        label = "Serie",
                        error = errors.sets,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(sets = value.filter { ch -> ch.isDigit() }.take(2)) } }
                    NumberField(
                        value = item.reps,
                        label = "Powtórzenia",
                        error = errors.reps,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(reps = value.filter { ch -> ch.isDigit() }.take(3)) } }
                    NumberField(
                        value = item.restSeconds,
                        label = "Przerwa (s)",
                        error = errors.rest,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(restSeconds = value.filter { ch -> ch.isDigit() }.take(4)) } }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(60, 90, 120, 180, 240).forEach { seconds ->
                        FilterChip(
                            selected = item.restSeconds == seconds.toString(),
                            onClick = { onUpdate { it.copy(restSeconds = seconds.toString()) } },
                            label = { Text("${seconds}s") },
                            shape = Pill,
                            modifier = Modifier.height(40.dp),
                        )
                    }
                }

                SegmentedChoice(
                    options = listOf("percent" to "% rekordu", "kg" to "Kilogramy"),
                    selected = item.loadType,
                    onSelect = { type ->
                        onUpdate {
                            it.copy(
                                loadType = type,
                                loadValue = if (type == "percent") {
                                    it.loadValue.takeIf { value ->
                                        (parseKg(value) ?: 0.0) in 30.0..200.0
                                    } ?: "70"
                                } else {
                                    resolved?.let { kg -> formatKgInput(kg) } ?: it.loadValue
                                },
                            )
                        }
                    },
                )

                if (item.loadType == "percent") {
                    val percent = parseKg(item.loadValue) ?: 70.0
                    val max = PlanEditorLogic.percentMax(item.sameExercisePercent)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Obciążenie",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            AnimatedKgText(
                                kg = resolved,
                                fallback = "${PlanEditorLogic.formatNumber(percent)}%",
                            )
                        }
                        Slider(
                            value = percent.toFloat().coerceIn(30f, max.toFloat()),
                            onValueChange = { value ->
                                val stepped = (value / 2.5f).roundToInt() * 2.5f
                                onUpdate { it.copy(loadValue = formatKgInput(stepped.toDouble())) }
                            },
                            valueRange = 30f..max.toFloat(),
                            steps = ((max - 30.0) / 2.5).toInt() - 1,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("30%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Text(
                                "${max.toInt()}%${if (item.sameExercisePercent) " tego ćwiczenia" else " innego ćwiczenia"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { sourcePickerOpen = true },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(Icons.Filled.FitnessCenter, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                item.percentExerciseName != null && !item.sameExercisePercent ->
                                    "Źródło: ${item.percentExerciseName}"
                                item.percentBasis != null ->
                                    "Baza: ${PlanEditorLogic.liftLabel(item.percentBasis)}"
                                else -> "Źródło: rekord tego ćwiczenia"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (percent > 100.0 && item.sameExercisePercent) {
                        Text(
                            "Powyżej 100% rekordu — upewnij się, że to celowe.",
                            color = warningColor(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NumberField(
                        value = item.loadValue,
                        label = if (item.loadType == "percent") "Procent (%)" else "Obciążenie (kg)",
                        error = errors.load,
                        decimal = true,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(loadValue = sanitizeDecimalInput(value)) } }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            athleteName?.let { "Dla: $it" } ?: "Bez zawodnika",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        AnimatedKgText(kg = resolved, fallback = "— kg")
                    }
                }
                if (item.loadType == "percent" && resolved == null) {
                    Text(
                        when {
                            athleteName == null ->
                                "Wybierz zawodnika powyżej, aby zobaczyć przeliczenie na kg i talerze."
                            item.effectiveBasis == null ->
                                "To ćwiczenie nie ma rekordu — wybierz ćwiczenie źródłowe z rekordem."
                            else ->
                                "Zawodnik nie ma rekordu ${PlanEditorLogic.liftLabel(item.effectiveBasis)} — procent zapisze się bez przeliczenia."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                AnimatedVisibility(visible = resolved != null) {
                    BarbellPlates(targetKg = resolved)
                }

                Text(
                    "Sekcja planu dnia",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                SegmentedChoice(
                    options = listOf("warmup" to "Rozgrzewka", "main" to "Trening główny"),
                    selected = item.section,
                    onSelect = { section -> onUpdate { it.copy(section = section) } },
                )
                OutlinedTextField(
                    value = item.notes,
                    onValueChange = { value -> onUpdate { it.copy(notes = value) } },
                    label = { Text("Notatka do ćwiczenia (opcjonalnie)") },
                    placeholder = { Text("np. technika, tempo, wskazówka") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDuplicate,
                        shape = Pill,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Duplikuj", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { confirmRemove = true },
                        shape = Pill,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Usuń", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }

        }
    }
    if (sourcePickerOpen) {
        SourcePickerSheet(
            item = item,
            exercises = exercises,
            onDismiss = { sourcePickerOpen = false },
            onPickExercise = { exercise ->
                onUpdate {
                    it.copy(
                        percentExerciseId = exercise.id,
                        percentExerciseName = exercise.name,
                        percentExerciseRecordLift = exercise.recordLift,
                        percentBasis = exercise.recordLift,
                    )
                }
                sourcePickerOpen = false
            },
            onPickBasis = { basis ->
                onUpdate {
                    it.copy(
                        percentExerciseId = null,
                        percentExerciseName = null,
                        percentExerciseRecordLift = null,
                        percentBasis = basis,
                    )
                }
                sourcePickerOpen = false
            },
            onPickOwn = {
                onUpdate {
                    it.copy(
                        percentExerciseId = null,
                        percentExerciseName = null,
                        percentExerciseRecordLift = null,
                        percentBasis = item.recordLift,
                    )
                }
                sourcePickerOpen = false
            },
        )
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Usunąć ćwiczenie z planu?") },
            text = { Text("„${item.exerciseName}” zniknie z tego planu po zapisaniu.") },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.height(72.dp),
    )
}

@Composable
private fun AnimatedKgText(kg: Double?, fallback: String) {
    val reducedMotion = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = (kg ?: 0.0).toFloat(),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "animatedKg",
    )
    Text(
        if (kg == null) fallback else "${PlanEditorLogic.formatNumber(animated.toDouble())} kg",
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
    )
}

private data class CreatorPlate(val kg: Double, val color: Color, val heightFraction: Float)

private fun creatorPlatesPerSide(targetKg: Double, barKg: Double = 20.0): List<CreatorPlate> {
    var remaining = ((targetKg - barKg) / 2.0).coerceAtLeast(0.0)
    val catalog = listOf(
        CreatorPlate(25.0, Color(0xFFD32F2F), 1.0f),
        CreatorPlate(20.0, Color(0xFF1565C0), 0.95f),
        CreatorPlate(15.0, Color(0xFFF9A825), 0.88f),
        CreatorPlate(10.0, Color(0xFF2E7D32), 0.78f),
        CreatorPlate(5.0, Color(0xFFECEFF1), 0.62f),
        CreatorPlate(2.5, Color(0xFFD32F2F), 0.5f),
        CreatorPlate(1.25, Color(0xFF90A4AE), 0.42f),
        CreatorPlate(0.5, Color(0xFFB0BEC5), 0.36f),
    )
    val result = mutableListOf<CreatorPlate>()
    for (plate in catalog) {
        while (remaining + 0.001 >= plate.kg && result.size < 8) {
            result += plate
            remaining -= plate.kg
        }
    }
    return result
}

@Composable
internal fun BarbellPlates(targetKg: Double?) {
    if (targetKg == null || targetKg <= 0.0) return
    val reducedMotion = rememberReducedMotion()
    val animatedKg by animateFloatAsState(
        targetValue = targetKg.toFloat(),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "barbellKg",
    )
    val plates = remember(animatedKg) { creatorPlatesPerSide(animatedKg.toDouble()) }
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(68.dp)) {
            val centerY = size.height / 2f
            val barHeight = 7f
            drawRect(
                barColor,
                topLeft = Offset(0f, centerY - barHeight / 2f),
                size = Size(size.width, barHeight),
            )
            val plateWidth = 13f
            val gap = 3f
            val totalWidth = plates.size * (plateWidth + gap)
            var leftX = size.width / 2f - 34f - totalWidth
            var rightX = size.width / 2f + 34f
            plates.forEach { plate ->
                val height = size.height * plate.heightFraction
                drawRect(plate.color, topLeft = Offset(leftX, centerY - height / 2f), size = Size(plateWidth, height))
                drawRect(plate.color, topLeft = Offset(rightX, centerY - height / 2f), size = Size(plateWidth, height))
                leftX += plateWidth + gap
                rightX += plateWidth + gap
            }
            drawRect(
                barColor.copy(alpha = 0.55f),
                topLeft = Offset(size.width / 2f - 34f, centerY - 11f),
                size = Size(68f, 22f),
            )
        }
        Text(
            if (plates.isEmpty()) {
                "Sam gryf 20 kg · cel ${PlanEditorLogic.formatNumber(targetKg)} kg"
            } else {
                "Gryf 20 kg + na stronę: " +
                    plates.joinToString(" + ") { PlanEditorLogic.formatNumber(it.kg) } +
                    " kg · razem ${PlanEditorLogic.formatNumber(targetKg)} kg"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExercisePickerSheet(
    exercises: List<ExerciseRow>,
    tags: List<TagRow>,
    alreadyInPlan: Set<String>,
    onDismiss: () -> Unit,
    onPick: (ExerciseRow) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var tagId by remember { mutableStateOf<String?>(null) }
    val filtered = exercises.filter { exercise ->
        !exercise.archived &&
            (query.isBlank() || exercise.name.contains(query, ignoreCase = true)) &&
            (category == null || exercise.category == category) &&
            (tagId == null || exercise.tags.any { it.id == tagId })
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Dodaj ćwiczenie", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Słownik ćwiczeń po polsku. Tapnij, aby dodać do planu — arkusz zostaje otwarty, możesz dodać kilka naraz.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj ćwiczenia") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = category == null,
                    onClick = { category = null },
                    label = { Text("Wszystkie") },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                PlanEditorLogic.categories.forEach { value ->
                    FilterChip(
                        selected = category == value,
                        onClick = { category = if (category == value) null else value },
                        label = { Text(PlanEditorLogic.categoryLabel(value)) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            if (tags.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tagId == tag.id,
                            onClick = { tagId = if (tagId == tag.id) null else tag.id },
                            label = { Text(tag.name) },
                            shape = Pill,
                            modifier = Modifier.height(40.dp),
                        )
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak ćwiczeń",
                            "Żadne ćwiczenie nie pasuje do wyszukiwania i filtrów. Zmień kryteria albo dodaj ćwiczenie do słownika w webie.",
                        )
                    }
                }
                items(filtered, key = { it.id }) { exercise ->
                    val inPlan = exercise.id in alreadyInPlan
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(exercise) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(exercise.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    listOfNotNull(
                                        PlanEditorLogic.categoryLabel(exercise.category),
                                        exercise.recordLift?.let { "rekord: ${PlanEditorLogic.liftLabel(it)}" },
                                        exercise.tags.takeIf { it.isNotEmpty() }
                                            ?.joinToString(", ") { it.name },
                                    ).joinToString(" · "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (inPlan) CreatorBadge("W planie", successColor())
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "Dodaj ${exercise.name}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcePickerSheet(
    item: DraftItem,
    exercises: List<ExerciseRow>,
    onDismiss: () -> Unit,
    onPickExercise: (ExerciseRow) -> Unit,
    onPickBasis: (String) -> Unit,
    onPickOwn: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val withRecord = exercises.filter { exercise ->
        !exercise.archived && exercise.recordLift != null &&
            (query.isBlank() || exercise.name.contains(query, ignoreCase = true))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Źródło procentu rekordu", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Procent może odnosić się do innego ćwiczenia — np. ciągi rwaniowe na 150% rwania. Dla tego samego ćwiczenia limit to 110%, dla innego 200%.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedButton(onClick = onPickOwn, shape = Pill, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(
                    "Rekord tego ćwiczenia (${item.exerciseName})",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Baza rekordu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlanEditorLogic.recordLifts.forEach { lift ->
                    FilterChip(
                        selected = item.percentBasis == lift && item.percentExerciseId == null,
                        onClick = { onPickBasis(lift) },
                        label = { Text(PlanEditorLogic.liftLabel(lift)) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj ćwiczenia źródłowego") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                Modifier.fillMaxWidth().height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (withRecord.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak ćwiczeń z rekordem",
                            "Ćwiczenie źródłowe musi mieć przypisany rekord w słowniku. Możesz też wybrać bazę rekordu powyżej.",
                        )
                    }
                }
                items(withRecord, key = { it.id }) { exercise ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().clickable { onPickExercise(exercise) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    "Rekord: ${PlanEditorLogic.liftLabel(exercise.recordLift)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                )
                            }
                            if (item.percentExerciseId == exercise.id) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrane", tint = successColor())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanAthletePreview(
    name: String,
    notes: String,
    items: List<DraftItem>,
    athletes: List<AthleteRow>,
    selectedAthlete: AthleteRow?,
    records: Map<String, Double>,
    onSelectAthlete: (AthleteRow?) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item {
            CreatorHero(
                title = name.ifBlank { "Plan bez nazwy" },
                body = notes.ifBlank { "Podgląd planu tak, jak zobaczy go zawodnik w aplikacji." },
                actionLabel = "Podgląd zawodnika",
                onAction = {},
            )
        }
        item {
            AthleteKgSelector(athletes = athletes, selected = selectedAthlete, onSelect = onSelectAthlete)
        }
        if (items.isEmpty()) {
            item {
                CreatorEmpty(
                    "Brak ćwiczeń",
                    "Dodaj ćwiczenia w edytorze, aby zobaczyć podgląd treningu zawodnika.",
                )
            }
        }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            val resolved = PlanEditorLogic.resolvedKg(item, records)
            CreatorCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.exerciseName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${item.sets}×${item.reps} · ${PlanEditorLogic.loadLabel(item)}" +
                                if ((item.restSeconds.toIntOrNull() ?: 0) > 0) {
                                    " · przerwa ${item.restSeconds}s"
                                } else {
                                    ""
                                },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        if (item.notes.isNotBlank()) {
                            Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                    AnimatedKgText(kg = resolved, fallback = "— kg")
                }
                if (resolved != null) BarbellPlates(targetKg = resolved)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ---------------------------------------------------------------------------
// Szablon tygodnia
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekTemplateEditorScreen(
    model: PlanCreatorViewModel,
    templateId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onNewPlan: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val existing = model.templates.firstOrNull { it.id == templateId }
    var name by remember(templateId) { mutableStateOf(existing?.name ?: "") }
    var days by remember(templateId) {
        mutableStateOf(existing?.days?.associate { it.weekday to it.planId } ?: emptyMap())
    }
    var pickerDay by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val activePlans = model.plans.filter { !it.archived }
    val error = PlanEditorLogic.validateWeekTemplate(name, days)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CreatorTopBar(
                title = if (templateId == null) "Nowy szablon tygodnia" else "Edytuj szablon tygodnia",
                subtitle = "Plany na 1–7 dni tygodnia",
                onBack = onBack,
            )
        },
        bottomBar = {
            CreatorBottomBar(
                summary = "${days.size} ${if (days.size == 1) "dzień" else "dni"} w szablonie",
                hint = error ?: "Gotowy do zapisania i przypisania zawodnikom.",
                error = saveError,
                actionLabel = if (saveError != null) "Zapisz ponownie" else "Zapisz szablon",
                busy = saving,
                onAction = {
                    if (error != null) {
                        model.toast(error)
                        return@CreatorBottomBar
                    }
                    scope.launch {
                        saving = true
                        saveError = null
                        try {
                            model.saveTemplate(templateId, name, days)
                            model.toast("Szablon „${name.trim()}” zapisany.")
                            onSaved()
                        } catch (e: Exception) {
                            saveError = ApiErrors.message(e)
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                CreatorCard {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nazwa szablonu") },
                        placeholder = { Text("np. Tydzień A — budowanie") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Wybierz plan na każdy dzień treningowy. Dni bez planu zostaw jako odpoczynek.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
            if (activePlans.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Najpierw utwórz plan",
                        "Szablon tygodnia składa się z planów dnia. Utwórz plan w kreatorze, a potem ułóż z niego tydzień.",
                        "Nowy plan",
                    ) { onNewPlan() }
                }
            }
            items((1..7).toList(), key = { it }) { weekday ->
                val planId = days[weekday]
                val plan = activePlans.firstOrNull { it.id == planId }
                    ?: model.plans.firstOrNull { it.id == planId }
                CreatorCard(onClick = { pickerDay = weekday }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (plan != null) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                PlanEditorLogic.weekDayNames[weekday - 1].take(2),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (plan != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                PlanEditorLogic.weekDayNames[weekday - 1],
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            Text(
                                plan?.let { "${it.name} · ${it.itemCount} ${exerciseWord(it.itemCount)}" }
                                    ?: "Odpoczynek — tapnij, aby wybrać plan",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (plan != null) {
                            IconButton(
                                onClick = { days = days - weekday },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Usuń plan z dnia",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = "Wybierz plan",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    pickerDay?.let { weekday ->
        PlanPickerSheet(
            title = "Plan na ${PlanEditorLogic.weekDayNames[weekday - 1].lowercase(Locale("pl"))}",
            plans = activePlans,
            selectedId = days[weekday],
            onDismiss = { pickerDay = null },
            onPick = { plan ->
                days = if (plan == null) days - weekday else days + (weekday to plan.id)
                pickerDay = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanPickerSheet(
    title: String,
    plans: List<PlanRow>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onPick: (PlanRow?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = plans.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj planu") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "Odpoczynek — bez planu",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedId == null) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrane", tint = successColor())
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak planów",
                            "Żaden aktywny plan nie pasuje do wyszukiwania. Utwórz plan w kreatorze.",
                        )
                    }
                }
                items(filtered, key = { it.id }) { plan ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(plan) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    "${plan.itemCount} ${exerciseWord(plan.itemCount)}" +
                                        if (plan.kind == "template") " · szablon planu" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                )
                            }
                            if (selectedId == plan.id) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrany", tint = successColor())
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Przypisywanie planu / szablonu i kopiowanie tygodnia
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignScreen(
    model: PlanCreatorViewModel,
    title: String,
    subtitle: String,
    weekMode: Boolean,
    onBack: () -> Unit,
    onAssign: suspend (LocalDate, List<String>, String?) -> Int,
) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
    var date by remember {
        mutableStateOf(
            if (weekMode) today.minusDays((today.dayOfWeek.value - 1).toLong()) else today,
        )
    }
    var selectedAthletes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var groupId by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val recipients = if (groupId != null) {
        model.athletes.count { it.groupId == groupId }
    } else {
        selectedAthletes.size
    }
    val ready = recipients > 0

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { CreatorTopBar(title = title, subtitle = subtitle, onBack = onBack) },
        bottomBar = {
            CreatorBottomBar(
                summary = if (ready) {
                    "$recipients ${if (recipients == 1) "zawodnik dostanie" else "zawodników dostanie"} powiadomienie"
                } else {
                    "Wybierz zawodników albo grupę"
                },
                hint = if (weekMode) {
                    "Tydzień od ${polishCreatorDate(date)} (poniedziałek)."
                } else {
                    "Data treningu: ${polishCreatorDate(date)}."
                },
                error = error,
                actionLabel = "Przypisz i powiadom",
                busy = busy,
                enabled = ready,
                onAction = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val assigned = onAssign(
                                date,
                                if (groupId == null) selectedAthletes.toList() else emptyList(),
                                groupId,
                            )
                            model.toast(
                                if (assigned > 0) {
                                    "Przypisano — zawodnicy dostali powiadomienie „Nowy plan”."
                                } else {
                                    "Ci zawodnicy mają już ten plan na wybrany termin."
                                },
                            )
                            onBack()
                        } catch (e: Exception) {
                            error = ApiErrors.message(e)
                        } finally {
                            busy = false
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                CreatorCard {
                    Text(
                        if (weekMode) "Początek tygodnia" else "Data treningu",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    OutlinedButton(
                        onClick = { showPicker = true },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(polishCreatorDate(date), fontWeight = FontWeight.Bold)
                    }
                    if (weekMode) {
                        Text(
                            "Szablon przypisze plany na dni tygodnia od tego poniedziałku. Każdy dzień tworzy osobną kopię planu.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            if (model.groups.isNotEmpty()) {
                item {
                    CreatorCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Grupa", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = groupId == null,
                                onClick = { groupId = null },
                                label = { Text("Wybrani zawodnicy") },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                            model.groups.forEach { group ->
                                FilterChip(
                                    selected = groupId == group.id,
                                    onClick = { groupId = group.id },
                                    label = {
                                        Text(
                                            "${group.name} (${model.athletes.count { it.groupId == group.id }})",
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                    shape = Pill,
                                    modifier = Modifier.height(44.dp),
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Zawodnicy (${selectedAthletes.size} wybranych)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
            }
            if (model.athletes.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Brak zawodników",
                        "Zawodnicy pojawią się tutaj, gdy będą mieli konta przypisane do Ciebie.",
                    )
                }
            }
            items(model.athletes, key = { it.userId }) { athlete ->
                val checked = athlete.userId in selectedAthletes
                val inGroup = groupId != null && athlete.groupId == groupId
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (checked || inGroup) 2.dp else 1.dp,
                        if (checked || inGroup) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().clickable(enabled = groupId == null) {
                        selectedAthletes = if (checked) {
                            selectedAthletes - athlete.userId
                        } else {
                            selectedAthletes + athlete.userId
                        }
                    },
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked || inGroup,
                            onCheckedChange = if (groupId == null) {
                                {
                                    selectedAthletes = if (checked) {
                                        selectedAthletes - athlete.userId
                                    } else {
                                        selectedAthletes + athlete.userId
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.size(48.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                listOfNotNull(
                                    athlete.weightCategory?.let { "kat. $it kg" },
                                    athlete.groupName,
                                ).joinToString(" · ").ifBlank { athlete.login },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        if (checked || inGroup) CreatorBadge("Wybrany", successColor())
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showPicker) {
        CreatorDatePicker(
            initial = date,
            onDismiss = { showPicker = false },
            onPick = { picked ->
                date = if (weekMode) {
                    picked.minusDays((picked.dayOfWeek.value - 1).toLong())
                } else {
                    picked
                }
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CopyWeekSheet(model: PlanCreatorViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
    var from by remember { mutableStateOf(today.minusDays((today.dayOfWeek.value - 1).toLong())) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Kopiuj tydzień przypisań", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Przypisania z wybranego tygodnia zostaną skopiowane o 7 dni do przodu dla zaznaczonych zawodników. Istniejące przypisania nie będą dublowane.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedButton(
                onClick = { showPicker = true },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Tydzień od ${polishCreatorDate(from)}", fontWeight = FontWeight.Bold)
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(model.athletes, key = { it.userId }) { athlete ->
                    val checked = athlete.userId in selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selected = if (checked) selected - athlete.userId else selected + athlete.userId
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selected = if (checked) selected - athlete.userId else selected + athlete.userId
                            },
                            modifier = Modifier.size(48.dp),
                        )
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (checked) CreatorBadge("Wybrany", successColor())
                    }
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val copied = model.copyWeek(from, selected.toList())
                            model.toast(
                                if (copied > 0) {
                                    "Skopiowano $copied przypisań na następny tydzień."
                                } else {
                                    "Brak przypisań do skopiowania w tym tygodniu."
                                },
                            )
                            onDismiss()
                        } catch (e: Exception) {
                            error = ApiErrors.message(e)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && selected.isNotEmpty(),
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Kopiuj na następny tydzień", fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showPicker) {
        CreatorDatePicker(
            initial = from,
            onDismiss = { showPicker = false },
            onPick = { picked ->
                from = picked.minusDays((picked.dayOfWeek.value - 1).toLong())
                showPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreatorTopBar(title: String, subtitle: String, onBack: () -> Unit) {
    TopAppBar(
        // Pod paskiem aplikacji trenera: bez insetu status bara (pusta dziura nad tytułem).
        windowInsets = WindowInsets(0, 0, 0, 0),
        title = {
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
internal fun CreatorBottomBar(
    summary: String,
    hint: String,
    error: String?,
    actionLabel: String,
    busy: Boolean,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(visible = error != null) {
                Text(
                    error ?: "",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(summary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        hint,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                Button(
                    onClick = onAction,
                    enabled = enabled && !busy,
                    shape = Pill,
                    modifier = Modifier.height(54.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(actionLabel, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreatorDatePicker(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { millis ->
                    onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                } ?: onDismiss()
            }) { Text("Wybierz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        },
    ) {
        DatePicker(state = state)
    }
}

internal fun polishCreatorDate(date: LocalDate): String =
    date.format(
        java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("pl", "PL")),
    ).replaceFirstChar { it.uppercase() }
