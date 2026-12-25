package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import pl.cksslavia.slavsztanga.data.RecordSubmission
import pl.cksslavia.slavsztanga.data.RecordSubmissionBody
import pl.cksslavia.slavsztanga.data.RecordSubmissionDecisionBody
import pl.cksslavia.slavsztanga.data.SlavApi
import java.time.LocalDate
import javax.inject.Inject

/** Osiem zgłaszalnych bojów (dziewiąty, dwubój, liczy się sam). */
val SS_SUBMITTABLE_LIFTS: List<Pair<String, String>> = listOf(
    "snatch" to "Rwanie",
    "clean_and_jerk" to "Podrzut",
    "back_squat" to "Przysiad tylny",
    "front_squat" to "Przysiad przedni",
    "deadlift" to "Martwy ciąg",
    "clean" to "Zarzut",
    "jerk" to "Wybicie podrzutowe",
    "power_snatch" to "Rwanie siłowe",
)

@HiltViewModel
class RecordSubmissionsViewModel @Inject constructor(
    private val api: SlavApi,
) : ViewModel() {
    var submissions by mutableStateOf<List<RecordSubmission>>(emptyList())
    var loading by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    fun load() {
        viewModelScope.launch {
            loading = true
            try {
                submissions = api.recordSubmissions().submissions
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                loading = false
            }
        }
    }

    fun submit(body: RecordSubmissionBody, onDone: () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.submitRecord(body)
                message = "Zgłoszenie wysłane — trener zaakceptuje albo odrzuci."
                load()
                onDone()
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }

    fun decide(id: String, accepted: Boolean) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.decideRecordSubmission(
                    id,
                    RecordSubmissionDecisionBody(
                        decision = if (accepted) "accepted" else "rejected",
                    ),
                )
                message = if (accepted) "Rekord zaakceptowany." else "Zgłoszenie odrzucone."
                load()
            } catch (e: Exception) {
                message = ApiErrors.message(e)
            } finally {
                busy = false
            }
        }
    }
}

private fun statusLabel(status: String): String = when (status) {
    "accepted" -> "zaakceptowane"
    "rejected" -> "odrzucone"
    else -> "czeka na trenera"
}

/**
 * Arkusz zgłoszeń rekordów: formularz (bój/kg/data/notatka) + lista
 * własnych zgłoszeń ze statusem. Trener dostaje dodatkowo przyciski
 * decyzji przy oczekujących zgłoszeniach swoich zawodników.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordSubmissionsSheet(
    trainerMode: Boolean,
    model: RecordSubmissionsViewModel = hiltViewModel(),
    // onDismiss na końcu: wywołania używają trailing lambda, a ta
    // wiąże się tylko z ostatnim parametrem funkcyjnym.
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { model.load() }
    var lift by remember { mutableStateOf("snatch") }
    var weight by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var note by remember { mutableStateOf("") }
    MinimalSheet(title = "Zgłoszenia rekordów", onDismiss = onDismiss) {
        model.message?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        if (!trainerMode) {
            Text("Zgłoś rekord do akceptacji trenera", fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SS_SUBMITTABLE_LIFTS.forEach { (key, label) ->
                    FilterChip(
                        selected = lift == key,
                        onClick = { lift = key },
                        label = { Text(label) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    label = { Text("Ciężar (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Data RRRR-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Notatka (opcjonalnie)") },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val kg = weight.replace(',', '.').toDoubleOrNull()
                    if (kg == null || kg <= 0) {
                        model.message = "Podaj ciężar większy od zera."
                    } else {
                        model.submit(
                            RecordSubmissionBody(
                                lift = lift,
                                weightKg = kg,
                                achievedOn = date.trim(),
                                note = note.trim().ifBlank { null },
                            ),
                        ) { weight = "" }
                    }
                },
                enabled = !model.busy,
                shape = Pill,
                modifier = Modifier.fillMaxWidth().heightIn(min = SsTokens.minTouchTarget),
            ) { Text("Wyślij zgłoszenie", fontWeight = FontWeight.Bold) }
        }
        Text(
            if (trainerMode) "Zgłoszenia zawodników" else "Twoje zgłoszenia",
            fontWeight = FontWeight.Bold,
        )
        when {
            model.loading && model.submissions.isEmpty() -> SsSkeletonCard()
            model.submissions.isEmpty() -> Text(
                "Brak zgłoszeń rekordów.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            else -> model.submissions.forEach { row ->
                GlassAccentCard {
                    Text(
                        "${row.displayName.takeIf { trainerMode && it.isNotBlank() }?.plus(" · ") ?: ""}" +
                            "${row.liftLabel ?: row.lift} ${stage2KgLabel(row.weightKg)} kg",
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${row.achievedOn} · ${statusLabel(row.status)}" +
                            if (row.note.isNotBlank()) " · ${row.note}" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    if (trainerMode && row.status == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { model.decide(row.id, accepted = true) },
                                enabled = !model.busy,
                                shape = Pill,
                                modifier = Modifier.weight(1f),
                            ) { Text("Akceptuj") }
                            OutlinedButton(
                                onClick = { model.decide(row.id, accepted = false) },
                                enabled = !model.busy,
                                shape = Pill,
                                modifier = Modifier.weight(1f),
                            ) { Text("Odrzuć") }
                        }
                    }
                }
            }
        }
    }
}
