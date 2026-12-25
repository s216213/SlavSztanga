package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.ScheduleItem
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseSetCard(
    index: Int,
    model: TodayViewModel,
    item: ScheduleItem,
    draft: ItemDraft,
    targetKg: Double?,
    currentSet: Int,
    expandedNotes: Set<Int>,
    onCurrentSetChange: (Int) -> Unit,
    onExpandedNotesChange: (Set<Int>) -> Unit,
    onStartRest: () -> Unit,
) {
    // Karta bieżącej serii (tryb skupienia)
    draft.sets.forEachIndexed { setIndex, set ->
        if (setIndex != currentSet.coerceIn(0, (draft.sets.size - 1).coerceAtLeast(0))) return@forEachIndexed
        val skipped = set.outcome == SetOutcome.SKIPPED
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                when (set.outcome) {
                    SetOutcome.SUCCESS -> successColor().copy(alpha = 0.55f)
                    SetOutcome.FAILED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    SetOutcome.SKIPPED -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = when (set.outcome) {
                            SetOutcome.SUCCESS -> successColor()
                            SetOutcome.FAILED -> MaterialTheme.colorScheme.primary
                            SetOutcome.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = when (set.outcome) {
                            SetOutcome.SUCCESS -> onSuccessColor()
                            SetOutcome.FAILED -> MaterialTheme.colorScheme.onPrimary
                            SetOutcome.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("${setIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Seria ${setIndex + 1}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Cel: ${item.reps} powt." + (targetKg?.let { " · ${kgText(it)}" } ?: ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                        )
                    }
                    StatusBadge(
                        when (set.outcome) {
                            SetOutcome.SUCCESS -> "Udana"
                            SetOutcome.FAILED -> "Nieudana"
                            SetOutcome.SKIPPED -> "Pominięta"
                        },
                        when (set.outcome) {
                            SetOutcome.SUCCESS -> successColor()
                            SetOutcome.FAILED -> MaterialTheme.colorScheme.primary
                            SetOutcome.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                OutcomeSelector(set.outcome) { outcome ->
                    model.patchSet(index, setIndex) { it.copy(outcome = outcome) }
                }
                if (!skipped) {
                    // Szybkie wypełnienie jednym tapnięciem: ostatnie
                    // wartości zamiast pisania na klawiaturze.
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item.previous?.let { previous ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    model.patchSet(index, setIndex) {
                                        it.copy(
                                            repsText = previous.reps.toString(),
                                            weightText = formatKgInput(previous.weightKg),
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        "Jak poprzednio ${kgText(previous.weightKg)} × ${previous.reps}",
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    model.patchSet(index, setIndex) {
                                        it.copy(
                                            repsText = previous.reps.toString(),
                                            weightText = formatKgInput(previous.weightKg + 2.5),
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        "+2,5 kg od poprzedniego (${kgText(previous.weightKg + 2.5)})",
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                        }
                        if (setIndex > 0) {
                            val prevSet = draft.sets[setIndex - 1]
                            FilterChip(
                                selected = false,
                                onClick = {
                                    model.patchSet(index, setIndex) {
                                        it.copy(
                                            repsText = prevSet.repsText,
                                            weightText = prevSet.weightText,
                                            rir = prevSet.rir,
                                        )
                                    }
                                },
                                label = { Text("Jak seria $setIndex", fontWeight = FontWeight.Bold) },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                        }
                        targetKg?.let { goal ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    model.patchSet(index, setIndex) {
                                        it.copy(
                                            repsText = item.reps.toString(),
                                            weightText = formatKgInput(goal),
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        "Cel planu ${kgText(goal)} × ${item.reps}",
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            )
                        }
                    }
                }
                if (!skipped) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            set.repsText,
                            { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                model.patchSet(index, setIndex) { it.copy(repsText = digits) }
                            },
                            label = { Text("Powt.") },
                            modifier = Modifier.weight(0.8f).height(60.dp),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(width = 52.dp, height = 60.dp)
                                .clickable { model.step(index, setIndex, -1) },
                        ) {
                            Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Minus 2,5 kg", modifier = Modifier.size(20.dp))
                                Text("2,5", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        OutlinedTextField(
                            set.weightText,
                            { raw -> model.patchSet(index, setIndex) { it.copy(weightText = sanitizeDecimalInput(raw)) } },
                            label = { Text("kg") },
                            modifier = Modifier.weight(1f).height(60.dp),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(width = 52.dp, height = 60.dp)
                                .clickable { model.step(index, setIndex, 1) },
                        ) {
                            Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Plus 2,5 kg", modifier = Modifier.size(20.dp))
                                Text("2,5", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                        OutlinedTextField(
                            set.rir,
                            { raw -> model.patchSet(index, setIndex) { it.copy(rir = sanitizeDecimalInput(raw)) } },
                            label = { Text("RIR") },
                            modifier = Modifier.weight(0.8f).height(60.dp),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Przyciski −/+ zmieniają ciężar o 2,5 kg. RIR = powtórzenia w zapasie.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            set.rpe,
                            { raw -> model.patchSet(index, setIndex) { it.copy(rpe = sanitizeDecimalInput(raw)) } },
                            label = { Text("RPE") },
                            modifier = Modifier.width(96.dp).height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
                if (!skipped) {
                    val isLastSet = setIndex >= draft.sets.size - 1
                    Button(
                        onClick = {
                            model.patchSet(index, setIndex) {
                                it.copy(outcome = SetOutcome.SUCCESS)
                            }
                            if (isLastSet) {
                                model.saveItem(index)
                            } else {
                                onCurrentSetChange(setIndex + 1)
                                if (item.restSeconds > 0) {
                                    onStartRest()
                                }
                            }
                        },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = successColor(),
                            contentColor = onSuccessColor(),
                        ),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(
                            if (isLastSet) {
                                " Udana — zapisz ćwiczenie"
                            } else {
                                " Udana — następna seria" +
                                    if (item.restSeconds > 0) " i start przerwy" else ""
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                    }
                }
                val noteExpanded = setIndex in expandedNotes || set.note.isNotBlank()
                if (noteExpanded) {
                    OutlinedTextField(
                        set.note,
                        { raw -> model.patchSet(index, setIndex) { it.copy(note = raw) } },
                        label = { Text("Notatka do serii (opcjonalna)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                    )
                } else {
                    Text(
                        "+ Dodaj notatkę",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        modifier = Modifier.clickable { onExpandedNotesChange(expandedNotes + setIndex) }
                            .padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}
