package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.util.adjustKg
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput

/**
 * Szybkie logowanie serii w arkuszu (propozycja 3): wszystkie serie
 * ćwiczenia w jednym miejscu, steppery zamiast klawiatury,
 * jeden przycisk zapisu. Pełne szczegóły (RPE/RIR/notatki/przerwa)
 * zostają na ekranie ćwiczenia pod „Szczegóły".
 */
@Composable
internal fun QuickLogSheet(
    itemIndex: Int,
    model: TodayViewModel,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val draft = model.drafts.getOrNull(itemIndex) ?: return
    val item = draft.item
    val saveState = model.saveStates[item.itemId]
    val done = item.itemId in model.logged
    // Arkusz zamyka się dopiero po potwierdzeniu zapisu (online/offline);
    // błąd zostaje widoczny w arkuszu.
    LaunchedEffect(saveState) {
        if (saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE) {
            onDismiss()
        }
    }
    MinimalSheet(title = item.exerciseName, onDismiss = onDismiss) {
        Text(
            "Cel: ${item.sets} × ${item.reps}" + when {
                    item.loadType == "percent" && item.resolvedKg != null ->
                        " · ${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"} = ${kgText(item.resolvedKg)}"
                    item.loadType == "percent" ->
                        " · ${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"}"
                    else -> item.resolvedKg?.let { " · ${kgText(it)}" } ?: ""
                },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        draft.sets.forEachIndexed { setIndex, set ->
            if (setIndex > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Seria ${setIndex + 1}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    StatusDot(
                        when (set.outcome) {
                            SetOutcome.SUCCESS -> successColor()
                            SetOutcome.FAILED -> MaterialTheme.colorScheme.primary
                            SetOutcome.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        when (set.outcome) {
                            SetOutcome.SUCCESS -> "Udana"
                            SetOutcome.FAILED -> "Nieudana"
                            SetOutcome.SKIPPED -> "Pominięta"
                        },
                    )
                }
                if (set.outcome != SetOutcome.SKIPPED) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Stepper(
                            label = "powt.",
                            value = set.repsText,
                            onMinus = {
                                val reps = (set.repsText.toIntOrNull() ?: 0) - 1
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(repsText = reps.coerceAtLeast(0).toString())
                                }
                            },
                            onPlus = {
                                val reps = (set.repsText.toIntOrNull() ?: 0) + 1
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(repsText = reps.coerceAtMost(100).toString())
                                }
                            },
                            onValueChange = { raw ->
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(repsText = raw.filter { ch -> ch.isDigit() }.take(3))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Stepper(
                            label = "kg",
                            value = set.weightText,
                            onMinus = {
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(
                                        weightText = formatKgInput(
                                            adjustKg(parseKg(it.weightText) ?: 0.0, -1),
                                        ),
                                    )
                                }
                            },
                            onPlus = {
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(
                                        weightText = formatKgInput(
                                            adjustKg(parseKg(it.weightText) ?: 0.0, 1),
                                        ),
                                    )
                                }
                            },
                            onValueChange = { raw ->
                                model.patchSet(itemIndex, setIndex) {
                                    it.copy(weightText = sanitizeDecimalInput(raw))
                                }
                            },
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                }
                OutcomeSelector(set.outcome) { outcome ->
                    model.patchSet(itemIndex, setIndex) { it.copy(outcome = outcome) }
                }
            }
        }
        model.saveMessages[item.itemId]?.let { message ->
            Text(
                message,
                color = if (saveState == ItemSaveState.ERROR) {
                    MaterialTheme.colorScheme.error
                } else {
                    successColor()
                },
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
            )
        }
        Button(
            onClick = { model.saveItem(itemIndex) },
            enabled = saveState != ItemSaveState.SAVING && !done,
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            when {
                saveState == ItemSaveState.SAVING -> {
                    CircularProgressIndicator(
                        Modifier.size(20.dp), strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text("  Zapisywanie…", fontWeight = FontWeight.Bold)
                }
                done -> {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text("  Zalogowano", fontWeight = FontWeight.Bold)
                }
                else -> Text("Zapisz ćwiczenie", fontWeight = FontWeight.Bold)
            }
        }
        OutlinedButton(
            onClick = onOpenDetails,
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) { Text("Szczegóły: RPE, notatki, przerwa") }
    }
}

@Composable
private fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMinus, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Mniej ($label)")
        }
        OutlinedTextField(
            value,
            onValueChange,
            label = { Text(label, fontSize = 11.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onPlus, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "Więcej ($label)")
        }
    }
}
