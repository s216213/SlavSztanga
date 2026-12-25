package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.StartPlan
import pl.cksslavia.slavsztanga.data.StartPlanBody
import pl.cksslavia.slavsztanga.data.StartStepBody
import javax.inject.Inject

@HiltViewModel
class StartPlanViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var plan by mutableStateOf<StartPlan?>(null)
    var loading by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    private var loadedKey: String? = null

    fun load(eventId: String, athleteId: String) {
        val key = "$eventId/$athleteId"
        if (loadedKey == key && plan != null) return
        loadedKey = key
        viewModelScope.launch {
            loading = true
            try {
                plan = api.startPlans(eventId).plans.firstOrNull { it.athleteId == athleteId }
                if (plan == null) message = "Brak planu startu dla tego zawodnika."
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun save(eventId: String, athleteId: String, body: StartPlanBody, onDone: () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                plan = api.saveStartPlan(eventId, athleteId, body).plan
                message = "Zapisano plan startu. Zawodnik dostał powiadomienie personalne."
                onDone()
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }
}

private data class StepDraft(
    val lift: String,
    val kind: String,
    val weight: String,
    val reps: String,
    val minutes: String,
)

private fun draftsFromPlan(plan: StartPlan): List<StepDraft> = plan.steps.filter { it.kind == "attempt" }.map { step ->
    StepDraft(
        lift = step.lift,
        kind = step.kind,
        weight = step.weightKg.toString().replace(".", ","),
        reps = step.reps.toString(),
        minutes = step.minutesBefore?.toString() ?: "",
    )
}

private fun draftsFromSuggestion(plan: StartPlan): List<StepDraft> = buildList {
    plan.suggestions.forEach { suggestion ->
        suggestion.attemptsKg.forEach { attempt ->
            add(StepDraft(suggestion.lift, "attempt", stage2KgLabel(attempt), "1", ""))
        }
    }
}

@Composable
private fun StartPlanTimeline(plan: StartPlan) {
    listOf("snatch" to "Rwanie", "clean_and_jerk" to "Podrzut").forEach { (lift, label) ->
        val attempts = plan.steps.filter { it.lift == lift && it.kind == "attempt" }
        val suggestion = plan.suggestions.firstOrNull { it.lift == lift }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            suggestion?.let {
                Text(it.rationale, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            if (attempts.isNotEmpty()) {
                Text(
                    "Kolejność podejść",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                attempts.forEachIndexed { index, step ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Próba ${index + 1}: ${stage2KgLabel(step.weightKg)} kg" +
                                    if (index == 0) " · deklarowana" else "",
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            PlateBarbell(step.weightKg, plan.barKg, plan.collarKg)
                        }
                    }
                }
            } else {
                Text(
                    "Brak zapisanych prób." +
                        (suggestion?.attemptsKg?.takeIf { it.isNotEmpty() }?.let {
                            " Podpowiedź: ${it.joinToString(" / ") { kg -> stage2KgLabel(kg) }} kg."
                        } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/**
 * Sekcja planu startu w szczegółach zawodów. Trener edytuje próby; zawodnik widzi własny plan z talerzami na pomoście.
 */
@Composable
fun StartPlanSection(
    eventId: String,
    athleteId: String,
    canManage: Boolean,
    model: StartPlanViewModel = hiltViewModel(key = "start-$eventId-$athleteId"),
) {
    LaunchedEffect(eventId, athleteId) { model.load(eventId, athleteId) }
    var editing by remember(eventId, athleteId) { mutableStateOf(false) }
    var competitionMode by remember(eventId, athleteId) { mutableStateOf(false) }
    val plan = model.plan
    var drafts by remember(plan?.saved, plan?.steps) {
        mutableStateOf(
            when {
                plan == null -> emptyList()
                plan.saved -> draftsFromPlan(plan)
                else -> draftsFromSuggestion(plan)
            },
        )
    }
    var bar by remember(plan?.barKg) { mutableStateOf(plan?.barKg ?: 20.0) }
    var collars by remember(plan?.collarKg) { mutableStateOf((plan?.collarKg ?: 2.5) > 0) }
    var notes by remember(plan?.notes) { mutableStateOf(plan?.notes ?: "") }

    Stage2Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Plan startu", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            plan?.let {
                Pill(
                    if (it.saved) "Zapisany" else "Tylko podpowiedź",
                    if (it.saved) successColor() else warningColor(),
                )
                Pill("Gryf ${stage2KgLabel(it.barKg)} kg", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            if (canManage && plan != null) {
                OutlinedButton(onClick = { editing = !editing }) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(if (editing) " Ukryj" else " Edytuj")
                }
            }
        }
        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        when {
            model.loading && plan == null -> SsSkeletonCard()
            plan == null -> Unit
            !editing -> {
                if (plan.notes.isNotBlank()) {
                    Text(plan.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                if (LocalFeatureFlags.current.competitionMode) {
                    FilterChip(
                        selected = competitionMode,
                        onClick = { competitionMode = !competitionMode },
                        label = { Text("Tryb zawodów (bez talerzy)") },
                    )
                }
                if (competitionMode && LocalFeatureFlags.current.competitionMode) {
                    SsCompetitionMode(
                        attempts = plan.steps
                            .filter { it.kind == "attempt" }
                            .groupBy { it.lift }
                            .flatMap { (lift, steps) ->
                                steps.mapIndexed { index, step ->
                                    SsCompetitionAttempt(
                                        liftLabel = if (lift == "snatch") "Rwanie" else "Podrzut",
                                        attemptNo = index + 1,
                                        weightKg = step.weightKg,
                                        declared = index == 0,
                                    )
                                }
                            },
                    )
                } else {
                    StartPlanTimeline(plan)
                }
            }
            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = bar == 20.0, onClick = { bar = 20.0 }, label = { Text("Gryf 20 kg") })
                    FilterChip(selected = bar == 15.0, onClick = { bar = 15.0 }, label = { Text("Gryf 15 kg") })
                    FilterChip(
                        selected = collars,
                        onClick = { collars = !collars },
                        label = { Text("Zaciski 2,5 kg") },
                    )
                }
                OutlinedButton(
                    onClick = { drafts = draftsFromSuggestion(plan) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Użyj podpowiedzi z rekordów i formy") }
                listOf("snatch" to "Rwanie", "clean_and_jerk" to "Podrzut").forEach { (lift, label) ->
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    plan.suggestions.firstOrNull { it.lift == lift }?.let {
                        Text(it.rationale, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    listOf("attempt" to "Próby (maks. 3)").forEach { (kind, kindLabel) ->
                        Text(
                            kindLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        drafts.forEachIndexed { index, draft ->
                            if (draft.lift == lift && draft.kind == kind) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            value = draft.weight,
                                            onValueChange = { value ->
                                                drafts = drafts.mapIndexed { i, row ->
                                                    if (i == index) row.copy(weight = value) else row
                                                }
                                            },
                                            label = { Text("kg") },
                                            modifier = Modifier.weight(1f),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        )
                                        OutlinedTextField(
                                            value = draft.reps,
                                            onValueChange = { value ->
                                                drafts = drafts.mapIndexed { i, row ->
                                                    if (i == index) row.copy(reps = value) else row
                                                }
                                            },
                                            label = { Text("powt.") },
                                            modifier = Modifier.width(76.dp),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        )
                                        IconButton(onClick = {
                                            drafts = drafts.filterIndexed { i, _ -> i != index }
                                        }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Usuń krok",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                    if (kind == "attempt") {
                                        draft.weight.replace(",", ".").toDoubleOrNull()
                                            ?.takeIf { it > 0 }?.let { kg ->
                                                PlateBarbell(kg, bar, if (collars) 2.5 else 0.0)
                                            }
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                drafts = drafts + StepDraft(
                                    lift,
                                    kind,
                                    "80",
                                    "1",
                                    "",
                                )
                            },
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Próba")
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notatki do startu") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Button(
                    enabled = !model.busy,
                    onClick = {
                        val steps = drafts.mapNotNull { draft ->
                            draft.weight.replace(",", ".").toDoubleOrNull()
                                ?.takeIf { it > 0 }?.let { kg ->
                                    StartStepBody(
                                        lift = draft.lift,
                                        kind = draft.kind,
                                        weightKg = kg,
                                        reps = draft.reps.toIntOrNull()?.coerceIn(1, 20) ?: 1,
                                        minutesBefore = draft.minutes.toIntOrNull(),
                                    )
                                }
                        }
                        if (steps.size != drafts.size) {
                            model.message = "Każdy krok musi mieć ciężar większy od zera."
                        } else {
                            model.save(
                                eventId,
                                athleteId,
                                StartPlanBody(
                                    barKg = bar,
                                    collarKg = if (collars) 2.5 else 0.0,
                                    notes = notes,
                                    steps = steps,
                                ),
                            ) { editing = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (model.busy) "Zapisywanie…" else "Zapisz plan startu", fontWeight = FontWeight.Bold) }
                Text(
                    "Pierwsza próba każdego boju aktualizuje deklarację zgłoszenia.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Trener: progresja
// ---------------------------------------------------------------------------
