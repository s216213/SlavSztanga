package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import pl.cksslavia.slavsztanga.ui.MinimalSheet
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import java.time.LocalDate

/** Arkusze i drobne elementy karty zawodnika (wydzielone z TrainerAthletesTab). */
@Composable
internal fun AddRecordSheet(
    athleteName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (lift: String, weightKg: Double, achievedOn: String) -> Unit,
) {
    var lift by remember { mutableStateOf(recordLifts.first().first) }
    var menuOpen by remember { mutableStateOf(false) }
    var weight by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    val parsedWeight = weight.replace(',', '.').toDoubleOrNull()
    val weightValid = parsedWeight != null && parsedWeight in 0.5..500.0
    val dateValid = runCatching { LocalDate.parse(date) }.isSuccess
    MinimalSheet(title = "Dodaj rekord — $athleteName", onDismiss = onDismiss) {
        Box {
            OutlinedButton(
                onClick = { menuOpen = true },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(liftLabel(lift), fontWeight = FontWeight.Bold) }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
            ) {
                recordLifts.forEach { (key, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            lift = key
                            menuOpen = false
                        },
                    )
                }
            }
        }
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
            onClick = { if (weightValid && dateValid) onSave(lift, parsedWeight!!, date) },
            enabled = !busy && weightValid && dateValid,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Pill,
        ) { Text("Zapisz rekord", fontWeight = FontWeight.Bold) }
    }
}

@Composable
internal fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

internal fun liftLabel(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk" -> "Podrzut"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    "total" -> "Dwubój"
    else -> "Inne ćwiczenie"
}

@Composable
internal fun AttendanceActions(model: TrainerViewModel, athleteId: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.mark(athleteId, true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Obecny", color = successColor(), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            }
            OutlinedButton(onClick = { model.mark(athleteId, false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Nieobecny", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            }
        }
        OutlinedButton(onClick = { model.mark(athleteId, false, excused = true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("Usprawiedliwiony", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------
// Więcej: hub kategorii i osobne strony (ranking/obecność/grupy/…)
// ---------------------------------------------------------------------------
