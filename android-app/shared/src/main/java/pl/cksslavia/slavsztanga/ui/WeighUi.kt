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
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.data.WeighAssessment
import pl.cksslavia.slavsztanga.data.WeighLogic
import pl.cksslavia.slavsztanga.data.WeighStatus
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import kotlin.math.round

/** Kolor statusu ważenia względem kategorii. */
@Composable
fun weighStatusColor(status: WeighStatus): Color = when (status) {
    WeighStatus.IN_CATEGORY -> successColor()
    WeighStatus.CLOSE -> warningColor()
    WeighStatus.OVER -> MaterialTheme.colorScheme.error
    WeighStatus.NO_CATEGORY, WeighStatus.NO_WEIGHT ->
        MaterialTheme.colorScheme.onSurfaceVariant
}

/** Krótki status masy vs kategoria (kropka + etykieta + zapas/nadwyżka). */
@Composable
fun WeighStatusChip(bodyWeightKg: Double?, category: String?) {
    val assessment = WeighLogic.assess(bodyWeightKg, category)
    StatusDot(weighStatusColor(assessment.status), weighStatusText(assessment, bodyWeightKg, category))
}

fun weighStatusText(
    assessment: WeighAssessment,
    bodyWeightKg: Double?,
    category: String?,
): String {
    val mass = insightKg(bodyWeightKg)
    val cat = category?.takeIf { it.isNotBlank() }?.let { "kat. $it" }
    val delta = assessment.deltaKg?.let { value ->
        when {
            value > 0 -> "+${insightNumber(value)} kg nad limitem"
            value < 0 -> "zapas ${insightNumber(-value)} kg"
            else -> "dokładnie na limicie"
        }
    }
    return listOfNotNull(mass, cat, assessment.label, delta).joinToString(" · ")
}

/**
 * Ważenie zawodnika w arkuszu: duża masa, steppery co 0,1 kg,
 * podgląd statusu kategorii i jeden przycisk zapisu.
 * Ukryte, gdy flaga weigh_in_reminders jest wyłączona.
 */
@Composable
fun WeighInSheet(
    onDismiss: () -> Unit,
    model: InsightsViewModel = hiltViewModel(),
) {
    if (!LocalFeatureFlags.current.weighInReminders) return
    LaunchedEffect(Unit) { model.load(null) }
    var input by remember(model.latestBodyWeightKg) {
        mutableStateOf(model.latestBodyWeightKg?.let { formatKgInput(it) } ?: "")
    }
    val weight = parseKg(input)?.takeIf { it in 20.0..300.0 }
    val assessment = WeighLogic.assess(weight, model.weightCategory)

    MinimalSheet(title = "Ważenie", onDismiss = onDismiss) {
        Text(
            "Wpisz dzisiejszą masę — wpływa na Sinclair i status kategorii.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { input = formatKgInput(stepWeight(weight, -0.1)) },
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Mniej o 0,1 kg", modifier = Modifier.size(28.dp))
            }
            Text(
                insightKg(weight),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 40.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { input = formatKgInput(stepWeight(weight, 0.1)) },
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Więcej o 0,1 kg", modifier = Modifier.size(28.dp))
            }
        }
        OutlinedTextField(
            input,
            { input = sanitizeDecimalInput(it) },
            label = { Text("Masa ciała (kg)") },
            placeholder = { Text("np. 64,5") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(
                weighStatusColor(assessment.status),
                weighStatusText(assessment, weight, model.weightCategory),
            )
        }
        model.weighInfo?.let {
            Text(
                it,
                color = if (it.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor(),
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            )
        }
        Button(
            onClick = {
                weight?.let { kg -> model.weighIn(kg) { ok -> if (ok) onDismiss() } }
            },
            enabled = weight != null && !model.weighBusy,
            // Wyłączony przycisk (brak masy) ma być widoczny, nie przezroczysty.
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            ),
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (model.weighBusy) {
                CircularProgressIndicator(
                    Modifier.size(20.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text("  Zapisywanie…", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Filled.MonitorWeight, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("  Zapisz masę", fontWeight = FontWeight.Bold)
            }
        }
        if (model.bodyEntries.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ostatnie pomiary", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                model.bodyEntries.sortedByDescending { it.recordedOn }.take(3).forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            insightDate(entry.recordedOn),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        Text(insightKg(entry.weightKg), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun stepWeight(current: Double?, delta: Double): Double {
    val base = current ?: 65.0
    return (round((base + delta) * 10.0) / 10.0).coerceIn(20.0, 300.0)
}
