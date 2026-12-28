package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion

private sealed interface CreatorRoute {
    data object Hub : CreatorRoute
    data class Editor(val planId: String?) : CreatorRoute
    data class TemplateEditor(val templateId: String?) : CreatorRoute
    data class AssignPlan(val plan: PlanRow) : CreatorRoute
    data class AssignTemplate(val template: WeekTemplateRow) : CreatorRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanCreatorRoot(
    model: PlanCreatorViewModel = hiltViewModel(),
    onSubpageChange: (Boolean) -> Unit = {},
) {
    // Trasa kreatora przeżywa obrót (kodowana jako tekst); edytor
    // odtwarza szkic z telefonu, przypisywanie szuka planu po id.
    var routeKey by rememberSaveable { mutableStateOf("hub") }
    val route: CreatorRoute = when {
        routeKey == "editor:new" -> CreatorRoute.Editor(null)
        routeKey.startsWith("editor:") -> CreatorRoute.Editor(routeKey.removePrefix("editor:"))
        routeKey == "template:new" -> CreatorRoute.TemplateEditor(null)
        routeKey.startsWith("template:") -> CreatorRoute.TemplateEditor(routeKey.removePrefix("template:"))
        routeKey.startsWith("assign-plan:") ->
            model.plans.firstOrNull { it.id == routeKey.removePrefix("assign-plan:") }
                ?.let { CreatorRoute.AssignPlan(it) } ?: CreatorRoute.Hub
        routeKey.startsWith("assign-template:") ->
            model.templates.firstOrNull { it.id == routeKey.removePrefix("assign-template:") }
                ?.let { CreatorRoute.AssignTemplate(it) } ?: CreatorRoute.Hub
        else -> CreatorRoute.Hub
    }
    fun setRoute(next: CreatorRoute) {
        routeKey = when (next) {
            CreatorRoute.Hub -> "hub"
            is CreatorRoute.Editor -> "editor:${next.planId ?: "new"}"
            is CreatorRoute.TemplateEditor -> "template:${next.templateId ?: "new"}"
            is CreatorRoute.AssignPlan -> "assign-plan:${next.plan.id}"
            is CreatorRoute.AssignTemplate -> "assign-template:${next.template.id}"
        }
    }
    LaunchedEffect(routeKey) { onSubpageChange(routeKey != "hub") }
    // Wstecz z przypisywania/szablonu wraca do listy planów, nie zamyka apki.
    // Edytor rejestruje własny, głębszy BackHandler z potwierdzeniem wyjścia.
    BackHandler(enabled = route is CreatorRoute.AssignPlan || route is CreatorRoute.AssignTemplate || route is CreatorRoute.TemplateEditor) {
        setRoute(CreatorRoute.Hub)
    }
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
                        onNewPlan = { setRoute(CreatorRoute.Editor(null)) },
                        onEditPlan = { setRoute(CreatorRoute.Editor(it.id)) },
                        onAssignPlan = { setRoute(CreatorRoute.AssignPlan(it)) },
                        onNewTemplate = { setRoute(CreatorRoute.TemplateEditor(null)) },
                        onEditTemplate = { setRoute(CreatorRoute.TemplateEditor(it.id)) },
                        onAssignTemplate = { setRoute(CreatorRoute.AssignTemplate(it)) },
                    )
                    is CreatorRoute.Editor -> PlanEditorScreen(
                        model = model,
                        planId = current.planId,
                        onBack = { setRoute(CreatorRoute.Hub) },
                        onSaved = { setRoute(CreatorRoute.Hub) },
                    )
                    is CreatorRoute.TemplateEditor -> WeekTemplateEditorScreen(
                        model = model,
                        templateId = current.templateId,
                        onBack = { setRoute(CreatorRoute.Hub) },
                        onSaved = { setRoute(CreatorRoute.Hub) },
                        onNewPlan = { setRoute(CreatorRoute.Editor(null)) },
                    )
                    is CreatorRoute.AssignPlan -> AssignScreen(
                        model = model,
                        title = "Przypisz plan",
                        subtitle = current.plan.name,
                        weekMode = false,
                        onBack = { setRoute(CreatorRoute.Hub) },
                        onAssign = { date, athleteIds, groupId ->
                            model.assignPlan(current.plan.id, date, athleteIds, groupId)
                        },
                    )
                    is CreatorRoute.AssignTemplate -> AssignScreen(
                        model = model,
                        title = "Przypisz szablon tygodnia",
                        subtitle = current.template.name,
                        weekMode = true,
                        onBack = { setRoute(CreatorRoute.Hub) },
                        onAssign = { date, athleteIds, groupId ->
                            model.assignTemplate(current.template.id, date, athleteIds, groupId)
                        },
                    )
                }
            }
        }
    }
}
