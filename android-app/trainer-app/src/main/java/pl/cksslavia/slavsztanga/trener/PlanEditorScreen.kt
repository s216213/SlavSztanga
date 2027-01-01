package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.premiumBarContainerColor
import pl.cksslavia.slavsztanga.ui.premiumBarEdge
import pl.cksslavia.slavsztanga.util.formatKgInput
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanEditorScreen(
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
                        notes = item.notes,
                        tempo = item.tempo,
                        complexKey = item.complexKey,
                        setLoads = item.setLoads,
                        setLoadTypes = item.setLoadTypes,
                        setReps = item.setReps,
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

    // Wstecz: najpierw zamknij podgląd, potem (z potwierdzeniem) edytor.
    BackHandler {
        when {
            preview -> preview = false
            dirty -> confirmLeave = true
            else -> onBack()
        }
    }
    val planError = PlanEditorLogic.validatePlan(name, items)
    val totalSets = items.sumOf { it.sets.trim().toIntOrNull() ?: 0 }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.premiumBarEdge(top = false),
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
                    containerColor = premiumBarContainerColor(),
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
                                "${items.size} ${exerciseWord(items.size)} · $totalSets ${setsWord(totalSets)}",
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
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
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
