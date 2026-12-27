package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.ui.rememberSectionOpen
import pl.cksslavia.slavsztanga.ui.CollapsibleHeaderRow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.StaggeredItem
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion
import pl.cksslavia.slavsztanga.ui.successColor
import java.util.Locale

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
    // Wyraźny podział jak w webie: treningi jednodniowe vs plany długoterminowe.
    var section by remember { mutableStateOf("day") }
    var confirmDeleteProgram by remember { mutableStateOf<pl.cksslavia.slavsztanga.data.ProgramSummary?>(null) }
    val (programsOpen, togglePrograms) = rememberSectionOpen("trainer-plans-programs")
    val (dayPlansOpen, toggleDayPlans) = rememberSectionOpen("trainer-plans-day")
    val (templatesOpen, toggleTemplates) = rememberSectionOpen("trainer-plans-templates")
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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = section == "day",
                    onClick = { section = "day" },
                    label = { Text("Dzień", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
                FilterChip(
                    selected = section == "longterm",
                    onClick = {
                        section = "longterm"
                        model.loadPrograms()
                    },
                    label = { Text("Bloki", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
                FilterChip(
                    selected = section == "templates",
                    onClick = { section = "templates" },
                    label = { Text("Szablony", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
            }
            Button(onClick = onNewPlan, shape = Pill, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("+ Plan", fontWeight = FontWeight.Bold)
            }
        }
        if (section == "longterm") {
            item {
                CollapsibleHeaderRow(programsOpen, togglePrograms, "Bloki", count = model.programs.size)
            }
            if (programsOpen) {
            item {
                CreatorHero(
                    title = "Bloki",
                    body = "Programy wielotygodniowe z blokami i progresją. Tutaj widzisz listę i realizację; " +
                        "układanie i publikowanie programu odbywa się w wersji webowej, a treningi z programu " +
                        "trafiają do zawodnika jako treningi jednodniowe.",
                    actionLabel = "Odśwież programy",
                    onAction = { model.loadPrograms() },
                )
            }
            if (model.programsLoading && model.programs.isEmpty()) {
                items(3) { CreatorSkeleton() }
            } else if (model.programsError != null && model.programs.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Nie udało się wczytać programów",
                        model.programsError ?: "Sprawdź połączenie i spróbuj ponownie.",
                        "Odśwież",
                    ) { model.loadPrograms() }
                }
            } else if (model.programs.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Brak planów długoterminowych",
                        "Program wielotygodniowy utworzysz w wersji webowej (Plany długoterminowe). " +
                            "Po publikacji zobaczysz go tutaj wraz z realizacją.",
                        "Odśwież",
                    ) { model.loadPrograms() }
                }
            }
            items(model.programs, key = { it.id }) { program ->
                val realization = model.programRealizations[program.id]
                CreatorCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(program.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                listOfNotNull(
                                    program.athleteName?.takeIf { it.isNotBlank() },
                                    program.targetEventName?.takeIf { it.isNotBlank() }?.let { "cel: $it" },
                                    "${program.weeks} tyg.",
                                    program.startDate?.let { "od $it" },
                                    program.currentWeek?.let { "tydzień $it z ${program.weeks}" },
                                ).joinToString(" · "),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        CreatorBadge(
                            when (program.status) {
                                "published" -> "Opublikowany"
                                "draft" -> "Szkic"
                                "archived" -> "Archiwum"
                                else -> program.status
                            },
                            if (program.status == "published") successColor()
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (realization != null) {
                        Text(
                            "Realizacja: ${realization.done}/${realization.planned} treningów" +
                                " · opuszczone ${realization.missed}" +
                                if (realization.extraSessions > 0) {
                                    " · dodatkowe ${realization.extraSessions}"
                                } else {
                                    ""
                                },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = {
                                (realization.completionPercent / 100.0).toFloat().coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                                .clip(Pill),
                            color = successColor(),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Text(
                            "Ukończono ${"%.0f".format(Locale("pl"), realization.completionPercent)}% zaplanowanych treningów",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    } else {
                        Text(
                            "Brak danych o realizacji (program jeszcze nie wystartował albo brak połączenia).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    if (program.status == "draft") {
                        OutlinedButton(
                            onClick = { confirmDeleteProgram = program },
                            shape = Pill,
                        ) {
                            Text(
                                "Usuń szkic",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            }
        }
        if (section == "day") {
        item {
            CollapsibleHeaderRow(dayPlansOpen, toggleDayPlans, "Plany dnia", count = visiblePlans.size)
        }
        if (dayPlansOpen) {
        item {
            CreatorHero(
                title = "Plany dnia",
                body = "Plany dnia i szablony tygodnia: układaj ćwiczenia przeciąganiem i przypisuj je zawodnikom z powiadomieniem.",
                actionLabel = "Odśwież",
                onAction = { model.refresh() },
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
                        modifier = Modifier.height(48.dp),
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
        }
        }
        if (section == "templates") {
        item {
            CollapsibleHeaderRow(
                templatesOpen, toggleTemplates, "Szablony tygodnia",
                count = model.templates.size,
                subtitle = "Ułóż plany na 1–7 dni i przypisuj cały tydzień naraz.",
                action = if (model.templates.isNotEmpty()) {
                    {
                        OutlinedButton(onClick = onNewTemplate, shape = Pill, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Nowy", fontWeight = FontWeight.Bold)
                        }
                    }
                } else null,
            )
        }
        if (templatesOpen) {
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
        }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
    if (copyWeekOpen) {
        CopyWeekSheet(model = model, onDismiss = { copyWeekOpen = false })
    }
    confirmDeleteProgram?.let { program ->
        AlertDialog(
            onDismissRequest = { confirmDeleteProgram = null },
            title = { Text("Usunąć szkic programu?") },
            text = {
                Text(
                    "Szkic „${program.name}” zostanie usunięty na stałe. " +
                        "Wygenerowane sesje szkicu też znikną.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.deleteProgramDraft(program)
                        confirmDeleteProgram = null
                    },
                ) {
                    Text(
                        "Usuń szkic",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteProgram = null }) { Text("Anuluj") }
            },
        )
    }
}
