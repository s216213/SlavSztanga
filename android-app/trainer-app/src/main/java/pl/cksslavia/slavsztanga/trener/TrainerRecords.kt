package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.MinimalSheet
import pl.cksslavia.slavsztanga.ui.Pill

/** Historia rekordów zawodnika do edycji w karcie trenera. */
/** Pełna historia rekordów; błąd sieci leci do wywołującego (nie pusta lista). */
internal suspend fun TrainerViewModel.athleteRecords(athleteId: String): List<RecordHistoryRow> =
    api.records(athleteId).history

/** Trener uzupełnia rekord zawodnika; onDone odświeża kartę zawodnika. */
internal fun TrainerViewModel.addRecord(
    athleteId: String,
    lift: String,
    weightKg: Double,
    achievedOn: String,
    onDone: () -> Unit,
) {
    if (busy) return
    viewModelScope.launch {
        busy = true
        try {
            api.addRecord(AddRecordBody(athleteId, lift, weightKg, achievedOn))
            toast("Rekord zapisany.")
            onDone()
            refresh()
        } catch (e: Exception) {
            toast(ApiErrors.message(e, "Nie udało się zapisać rekordu."))
        } finally {
            busy = false
        }
    }
}

/** Trener edytuje stary rekord zawodnika (ciężar i data). */
internal fun TrainerViewModel.editRecord(
    recordId: String,
    weightKg: Double,
    achievedOn: String,
    onDone: () -> Unit,
) {
    if (busy) return
    viewModelScope.launch {
        busy = true
        try {
            api.editRecord(recordId, EditRecordBody(weightKg, achievedOn))
            toast("Rekord zaktualizowany.")
            onDone()
            refresh()
        } catch (e: Exception) {
            toast(ApiErrors.message(e, "Nie udało się zaktualizować rekordu."))
        } finally {
            busy = false
        }
    }
}

/** Trener usuwa na stałe rekord zawodnika. */
internal fun TrainerViewModel.deleteRecord(
    recordId: String,
    onDone: () -> Unit,
) {
    if (busy) return
    viewModelScope.launch {
        busy = true
        try {
            api.deleteRecord(recordId)
            toast("Rekord usunięty.")
            onDone()
            refresh()
        } catch (e: Exception) {
            toast(ApiErrors.message(e, "Nie udało się usunąć rekordu."))
        } finally {
            busy = false
        }
    }
}

@Composable
internal fun RecordHistorySection(
    records: List<RecordHistoryRow>,
    busy: Boolean,
    error: String? = null,
    onRetry: () -> Unit = {},
    onEdit: (RecordHistoryRow) -> Unit,
    onDelete: (RecordHistoryRow) -> Unit,
) {
    CollapsibleHeader("trainer-record-history", "Historia rekordów", count = records.size) {
    if (error != null && records.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            OutlinedButton(onClick = onRetry, shape = Pill, modifier = Modifier.height(48.dp)) {
                Text("Spróbuj ponownie", fontWeight = FontWeight.Bold)
            }
        }
    } else if (records.isEmpty()) {
        Text(
            "Brak wpisanych rekordów.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
    } else {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        records.forEach { record ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${liftLabel(record.lift)} ${kg(record.weightKg)}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Text(
                        record.achievedOn,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                if (record.lift != "total") {
                    OutlinedButton(
                        onClick = { onEdit(record) },
                        enabled = !busy,
                        shape = Pill,
                        modifier = Modifier.height(48.dp),
                    ) { Text("Edytuj", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { onDelete(record) },
                        enabled = !busy,
                        shape = Pill,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(
                            "Usuń",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
internal fun EditRecordSheet(
    athleteName: String,
    record: RecordHistoryRow,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (weightKg: Double, achievedOn: String) -> Unit,
) {
    var weight by remember(record.id) {
        mutableStateOf(record.weightKg.toString().replace('.', ','))
    }
    var date by remember(record.id) { mutableStateOf(record.achievedOn) }
    val parsedWeight = weight.replace(',', '.').toDoubleOrNull()
    val weightValid = parsedWeight != null && parsedWeight in 0.5..500.0
    val dateValid = runCatching { LocalDate.parse(date) }.isSuccess
    MinimalSheet(title = "Edytuj rekord — $athleteName", onDismiss = onDismiss) {
        Text(liftLabel(record.lift), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(
            weight,
            { weight = it },
            label = { Text("Ciężar (kg)") },
            isError = weight.isNotBlank() && !weightValid,
            supportingText = {
                if (weight.isNotBlank() && !weightValid) Text("Podaj ciężar 0,5–500 kg.")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
        )
        OutlinedTextField(
            date,
            { date = it },
            label = { Text("Data (RRRR-MM-DD)") },
            isError = !dateValid,
            supportingText = { if (!dateValid) Text("Podaj datę w formacie RRRR-MM-DD.") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
        )
        Button(
            onClick = { if (weightValid && dateValid) onSave(parsedWeight!!, date) },
            enabled = !busy && weightValid && dateValid,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Pill,
        ) { Text("Zapisz zmiany", fontWeight = FontWeight.Bold) }
    }
}
