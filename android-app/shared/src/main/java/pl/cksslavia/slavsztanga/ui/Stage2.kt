package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import pl.cksslavia.slavsztanga.data.AthleteReadiness
import pl.cksslavia.slavsztanga.data.CheckinBody
import pl.cksslavia.slavsztanga.data.GenerateProgressionBody
import pl.cksslavia.slavsztanga.data.ProgressionProposal
import pl.cksslavia.slavsztanga.data.ReadinessAlert
import pl.cksslavia.slavsztanga.data.ReadinessCheckin
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.data.StartPlan
import pl.cksslavia.slavsztanga.data.StartPlanBody
import pl.cksslavia.slavsztanga.data.StartStepBody
import pl.cksslavia.slavsztanga.util.platesPerSide
import pl.cksslavia.slavsztanga.util.readinessLabel
import pl.cksslavia.slavsztanga.util.readinessScore
import javax.inject.Inject

/**
 * Etap 2 mobilny (wspólny :shared): plan startu na zawodach z talerzami na
 * pomoście, propozycje progresji do akceptacji trenera i codzienna
 * gotowość zawodnika. Kolory z motywu — akcent użytkownika i ciemny motyw
 * trenera działają bez zmian.
 */

private fun kgLabel(value: Double?): String =
    value?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace(".", ",") }
        ?: "—"

private fun plateColor(kg: Double): Color = when {
    kg >= 25 -> Color(0xFFE11D48)
    kg >= 20 -> Color(0xFF2563EB)
    kg >= 15 -> Color(0xFFEAB308)
    kg >= 10 -> Color(0xFF16A34A)
    kg >= 5 -> Color(0xFFF8FAFC)
    kg >= 2.5 -> Color(0xFFDC2626)
    kg >= 2 -> Color(0xFF3B82F6)
    kg >= 1.5 -> Color(0xFFFACC15)
    kg >= 1 -> Color(0xFF22C55E)
    else -> Color(0xFFE2E8F0)
}

@Composable
private fun Stage2Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Wizualizacja sztangi: gryf, talerze IWF na obie strony i zaciski. */
@Composable
fun PlateBarbell(kg: Double, barKg: Double = 20.0, collarKg: Double = 2.5) {
    val load = platesPerSide(kg, barKg, collarKg)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .semantics {
                    contentDescription =
                        "Sztanga ${kgLabel(kg)} kg, na stronę " +
                            load.platesPerSide.joinToString(" + ") { kgLabel(it) }
                },
        ) {
            // Lewa strona (od zewnątrz do środka), gryf, prawa strona.
            load.platesPerSide.reversed().forEach { plate ->
                Box(
                    Modifier
                        .width(if (plate >= 10) 10.dp else 7.dp)
                        .height((30 + minOf(plate, 25.0) * 1.8).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(plateColor(plate)),
                )
                Spacer(Modifier.width(2.dp))
            }
            if (collarKg > 0) {
                Box(
                    Modifier.width(6.dp).height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF9CA3AF)),
                )
                Spacer(Modifier.width(2.dp))
            }
            Box(
                Modifier.width(64.dp).height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFD1D5DB)),
            )
            Spacer(Modifier.width(2.dp))
            if (collarKg > 0) {
                Box(
                    Modifier.width(6.dp).height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF9CA3AF)),
                )
                Spacer(Modifier.width(2.dp))
            }
            load.platesPerSide.forEach { plate ->
                Box(
                    Modifier
                        .width(if (plate >= 10) 10.dp else 7.dp)
                        .height((30 + minOf(plate, 25.0) * 1.8).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(plateColor(plate)),
                )
                Spacer(Modifier.width(2.dp))
            }
        }
        Text(
            buildString {
                append(
                    if (load.platesPerSide.isEmpty()) {
                        "sam gryf ${kgLabel(barKg)} kg"
                    } else {
                        "na stronę: ${load.platesPerSide.joinToString(" + ") { kgLabel(it) }} kg"
                    },
                )
                if (collarKg > 0) append(" · zaciski ${kgLabel(collarKg)} kg")
                if (!load.exact) {
                    append(" · brakuje ${kgLabel(load.remainderKg)} kg (załadowano ${kgLabel(load.loadedKg)} kg)")
                }
            },
            color = if (load.exact) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                warningColor()
            },
            fontSize = 12.sp,
        )
    }
}

/** Kalkulator talerzy na pomoście. */
@Composable
fun PlateCalculatorCard() {
    var kg by remember { mutableStateOf("100") }
    var bar by remember { mutableStateOf(20.0) }
    var collars by remember { mutableStateOf(true) }
    val value = kg.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 }
    Stage2Card {
        Text("Kalkulator talerzy na pomoście", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Wpisz ciężar próby — pokażemy talerze na jedną stronę w kolejności zakładania.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = kg,
                onValueChange = { kg = it },
                label = { Text("Ciężar (kg)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = bar == 20.0, onClick = { bar = 20.0 }, label = { Text("Gryf 20 kg") })
            FilterChip(selected = bar == 15.0, onClick = { bar = 15.0 }, label = { Text("Gryf 15 kg") })
            FilterChip(
                selected = collars,
                onClick = { collars = !collars },
                label = { Text("Zaciski 2,5 kg") },
            )
        }
        if (value != null) {
            PlateBarbell(value, bar, if (collars) 2.5 else 0.0)
        } else {
            Text("Podaj ciężar większy od zera.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------
// Plan startu na zawodach
// ---------------------------------------------------------------------------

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

private fun draftsFromPlan(plan: StartPlan): List<StepDraft> = plan.steps.map { step ->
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
        suggestion.warmup.forEach { step ->
            add(
                StepDraft(
                    suggestion.lift,
                    "warmup",
                    step.weightKg.toString().replace(".", ","),
                    step.reps.toString(),
                    step.minutesBefore.toString(),
                ),
            )
        }
        suggestion.attemptsKg.forEach { attempt ->
            add(StepDraft(suggestion.lift, "attempt", kgLabel(attempt), "1", ""))
        }
    }
}

@Composable
private fun StartPlanTimeline(plan: StartPlan) {
    listOf("snatch" to "Rwanie", "clean_and_jerk" to "Podrzut").forEach { (lift, label) ->
        val warmup = plan.steps.filter { it.lift == lift && it.kind == "warmup" }
        val attempts = plan.steps.filter { it.lift == lift && it.kind == "attempt" }
        val suggestion = plan.suggestions.firstOrNull { it.lift == lift }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            suggestion?.let {
                Text(it.rationale, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            if (warmup.isNotEmpty()) {
                Text(
                    "Rozgrzewka",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                warmup.forEach { step ->
                    Text(
                        "${kgLabel(step.weightKg)} kg × ${step.reps}" +
                            (step.minutesBefore?.let { " · $it min przed próbą" } ?: ""),
                        fontSize = 14.sp,
                    )
                }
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
                                "Próba ${index + 1}: ${kgLabel(step.weightKg)} kg" +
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
                            " Podpowiedź: ${it.joinToString(" / ") { kg -> kgLabel(kg) }} kg."
                        } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/**
 * Sekcja planu startu w szczegółach zawodów. Trener edytuje rozgrzewkę
 * i próby; zawodnik widzi własny plan z talerzami na pomoście.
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
                Pill("Gryf ${kgLabel(it.barKg)} kg", MaterialTheme.colorScheme.onSurfaceVariant)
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
            model.loading && plan == null ->
                Text("Wczytywanie planu startu…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            plan == null -> Unit
            !editing -> {
                if (plan.notes.isNotBlank()) {
                    Text(plan.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                StartPlanTimeline(plan)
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
                    listOf("warmup" to "Rozgrzewka", "attempt" to "Próby (maks. 3)").forEach { (kind, kindLabel) ->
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
                                        if (kind == "warmup") {
                                            OutlinedTextField(
                                                value = draft.minutes,
                                                onValueChange = { value ->
                                                    drafts = drafts.mapIndexed { i, row ->
                                                        if (i == index) row.copy(minutes = value) else row
                                                    }
                                                },
                                                label = { Text("min przed") },
                                                modifier = Modifier.width(92.dp),
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            )
                                        }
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
                                    if (kind == "attempt") "80" else "40",
                                    "1",
                                    if (kind == "warmup") "10" else "",
                                )
                            },
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(if (kind == "warmup") " Krok rozgrzewki" else " Próba")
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
// Gotowość zawodnika
// ---------------------------------------------------------------------------

@HiltViewModel
class ReadinessViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var history by mutableStateOf<List<ReadinessCheckin>>(emptyList())
    var today by mutableStateOf<ReadinessCheckin?>(null)
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                val data = api.readinessMe(30)
                history = data.history
                today = data.today
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun save(body: CheckinBody) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val result = api.readinessCheckin(body)
                message = if (result.notifiedCoach) {
                    "Zapisano check-in (${result.checkin.score}/100). Trener dostał alert gotowości."
                } else {
                    "Zapisano check-in. Gotowość ${result.checkin.score}/100."
                }
                val data = api.readinessMe(30)
                history = data.history
                today = data.today
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
private fun ScoreBar(score: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(readinessLabel(score), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(
                "$score/100",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        LinearProgressIndicator(
            progress = { score / 100f },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)),
            color = when {
                score >= 70 -> successColor()
                score >= 50 -> warningColor()
                else -> MaterialTheme.colorScheme.error
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun ScalePicker(
    label: String,
    value: Int,
    low: String,
    high: String,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { option ->
                FilterChip(
                    selected = value == option,
                    onClick = { onChange(option) },
                    label = { Text(option.toString(), fontWeight = FontWeight.Bold) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row {
            Text(low, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Text(high, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

/** Codzienny check-in gotowości (aplikacja zawodnika). */
@Composable
fun ReadinessCard(
    compact: Boolean = false,
    model: ReadinessViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { model.load() }
    var sleep by remember(model.today?.id) {
        mutableStateOf((model.today?.sleepHours ?: 7.5).toFloat())
    }
    var quality by remember(model.today?.id) { mutableStateOf(model.today?.sleepQuality ?: 4) }
    var pain by remember(model.today?.id) { mutableStateOf(model.today?.pain ?: 1) }
    var fatigue by remember(model.today?.id) { mutableStateOf(model.today?.fatigue ?: 2) }
    var note by remember(model.today?.id) { mutableStateOf(model.today?.note ?: "") }
    val preview = readinessScore(sleep.toDouble(), quality, pain, fatigue)

    Stage2Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Gotowość na dziś", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Pill(
                if (model.today != null) "Check-in zapisany" else "Brak check-inu",
                if (model.today != null) successColor() else warningColor(),
            )
        }
        Text(
            "Sen, ból i zmęczenie w 20 sekund. Przy bólu ≥ 4, śnie < 5 h albo zmęczeniu ≥ 4 " +
                "trener dostaje powiadomienie personalne.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        ScoreBar(preview.score)
        if (preview.alert) {
            Pill(
                "Alert trenera: ${preview.reasons.joinToString(", ")}",
                MaterialTheme.colorScheme.error,
            )
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sen", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "${kgLabel(sleep.toDouble())} h",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = sleep,
                onValueChange = { sleep = (it * 2).toInt() / 2f },
                valueRange = 0f..12f,
                steps = 23,
            )
        }
        ScalePicker("Jakość snu", quality, "1 — fatalna", "5 — świetna") { quality = it }
        ScalePicker("Ból", pain, "1 — brak", "5 — silny") { pain = it }
        ScalePicker("Zmęczenie", fatigue, "1 — świeży", "5 — wykończony") { fatigue = it }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Notatka (opcjonalnie)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(
            enabled = !model.busy,
            onClick = {
                model.save(
                    CheckinBody(
                        sleepHours = sleep.toDouble(),
                        sleepQuality = quality,
                        pain = pain,
                        fatigue = fatigue,
                        note = note.trim(),
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text(
                when {
                    model.busy -> "Zapisywanie…"
                    model.today != null -> "Zapisz zmiany check-inu"
                    else -> "Zapisz check-in"
                },
                fontWeight = FontWeight.Bold,
            )
        }
        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (!compact && model.history.isNotEmpty()) {
            Text("Gotowość / forma (30 dni)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            GradientLineChart(
                values = model.history.map { it.score.toDouble() },
                chartDescription = "Wykres gotowości, ostatni wynik ${model.history.last().score} na 100",
                scaleFromZero = true,
                heightDp = 150,
            )
            model.history.reversed().take(10).forEach { row ->
                Text(
                    "${row.checkinDate} · ${row.score}/100 · sen ${kgLabel(row.sleepHours)} h " +
                        "(jakość ${row.sleepQuality}/5) · ból ${row.pain}/5 · zmęczenie ${row.fatigue}/5" +
                        (row.note?.takeIf { it.isNotBlank() }?.let { " · „$it”" } ?: ""),
                    color = if (row.alert) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadinessScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Gotowość zawodnika", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ReadinessCard()
            MonthlyReportCard(coach = false)
            PlateCalculatorCard()
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Trener: progresja + gotowość drużyny
// ---------------------------------------------------------------------------

@HiltViewModel
class CoachStage2ViewModel @Inject constructor(private val api: SlavApi) : ViewModel() {
    var proposals by mutableStateOf<List<ProgressionProposal>>(emptyList())
    var athletes by mutableStateOf<List<AthleteReadiness>>(emptyList())
    var alerts by mutableStateOf<List<ReadinessAlert>>(emptyList())
    var loading by mutableStateOf(true)
    var busyId by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                // Generowanie propozycji z dziennika niczego samo nie zmienia
                // w planie — decyduje trener jednym tapnięciem.
                runCatching { api.generateProgression(GenerateProgressionBody()) }.getOrNull()
                proposals = api.progressionProposals("pending").proposals
                athletes = runCatching { api.readinessAthletes(30).athletes }.getOrDefault(emptyList())
                alerts = runCatching { api.readinessAlerts().alerts }.getOrDefault(emptyList())
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun decide(proposal: ProgressionProposal, accept: Boolean) {
        if (busyId != null) return
        viewModelScope.launch {
            busyId = proposal.id
            try {
                val result = if (accept) {
                    api.acceptProposal(proposal.id)
                } else {
                    api.rejectProposal(proposal.id)
                }
                message = when {
                    !accept -> "Odrzucono propozycję. Plan bez zmian."
                    result.appliedAssignments > 0 ->
                        "Zaakceptowano. Zastosowano w ${result.appliedAssignments} przypisaniach na najbliższe 7 dni."
                    else -> "Zaakceptowano ciężar — wejdzie do kolejnych planów."
                }
                proposals = api.progressionProposals("pending").proposals
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busyId = null
            }
        }
    }
}

/** Sekcja trenera: propozycje progresji, alerty i gotowość drużyny. */
@Composable
fun CoachStage2Section(model: CoachStage2ViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.load() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Progresja i gotowość", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Stage2Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Propozycje progresji", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (model.proposals.isNotEmpty()) {
                    Pill("${model.proposals.size} do decyzji", infoColor())
                }
            }
            Text(
                "Z zaliczonych i nieudanych serii dziennika z ostatnich 14 dni. Nic nie zmienia " +
                    "się samo — akceptacja stosuje ciężar w przypisaniach na najbliższe 7 dni.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            when {
                model.loading && model.proposals.isEmpty() ->
                    Text("Liczenie propozycji z dziennika…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                model.proposals.isEmpty() ->
                    Text(
                        "Brak propozycji do decyzji. Pojawią się po co najmniej 3 seriach roboczych ćwiczenia.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                else -> model.proposals.forEach { proposal ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(proposal.athleteName, fontWeight = FontWeight.Bold)
                                    Text(
                                        proposal.exerciseName,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                    )
                                }
                                Pill(
                                    when (proposal.direction) {
                                        "up" -> "Progresja"
                                        "deload" -> "Deload"
                                        else -> "Utrzymanie"
                                    },
                                    when (proposal.direction) {
                                        "up" -> successColor()
                                        "deload" -> MaterialTheme.colorScheme.error
                                        else -> warningColor()
                                    },
                                )
                            }
                            Text(
                                "${kgLabel(proposal.currentKg)} → ${kgLabel(proposal.proposedKg)} kg" +
                                    if (proposal.deltaKg != 0.0) {
                                        " (${if (proposal.deltaKg > 0) "+" else ""}${kgLabel(proposal.deltaKg)} kg)"
                                    } else {
                                        ""
                                    },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(proposal.rationale, fontSize = 13.sp)
                            Text(
                                "Serie: ${proposal.successSets} zaliczonych, ${proposal.failedSets} nieudanych " +
                                    "(${(proposal.successRate * 100).toInt()}%)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = model.busyId == null,
                                    onClick = { model.decide(proposal, true) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Akceptuj", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    enabled = model.busyId == null,
                                    onClick = { model.decide(proposal, false) },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Odrzuć")
                                }
                            }
                        }
                    }
                }
            }
        }

        Stage2Card {
            Text(
                "Alerty gotowości (${model.alerts.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Text(
                "Ból ≥ 4, sen < 5 h albo zmęczenie ≥ 4 z dziś/wczoraj.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            if (model.alerts.isEmpty()) {
                Text("Brak alertów — drużyna wygląda na gotową.", color = successColor(), fontSize = 13.sp)
            } else {
                model.alerts.forEach { alert ->
                    Text(alert.detail, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
            }
        }

        model.athletes.forEach { athlete ->
            Stage2Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    athlete.groupName?.let {
                        Pill(it, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    athlete.latest?.takeIf { it.alert }?.let {
                        Pill(it.alertReasons.joinToString(", "), MaterialTheme.colorScheme.error)
                    }
                }
                val latest = athlete.latest
                if (latest == null) {
                    Text(
                        "Brak check-inów z ostatnich 30 dni.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                } else {
                    ScoreBar(latest.score)
                    Text(
                        "${latest.checkinDate}: sen ${kgLabel(latest.sleepHours)} h " +
                            "(jakość ${latest.sleepQuality}/5) · ból ${latest.pain}/5 · " +
                            "zmęczenie ${latest.fatigue}/5" +
                            (latest.note?.takeIf { it.isNotBlank() }?.let { " · „$it”" } ?: ""),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    Text(
                        "Średnia 30 dni: ${athlete.averageScore?.let { "${kgLabel(it)}/100" } ?: "—"} · " +
                            "check-inów: ${athlete.checkins}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    if (athlete.history.size > 1) {
                        GradientLineChart(
                            values = athlete.history.map { it.score.toDouble() },
                            chartDescription = "Gotowość: ${athlete.displayName}, ostatni wynik ${latest.score} na 100",
                            scaleFromZero = true,
                            heightDp = 130,
                        )
                    }
                }
            }
        }
        MonthlyReportCard(coach = true)
        PlateCalculatorCard()
    }
}
