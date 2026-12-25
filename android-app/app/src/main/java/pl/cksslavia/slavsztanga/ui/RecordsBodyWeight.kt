package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.BodyWeightEntry
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import java.time.LocalDate

@Composable
internal fun RecordsBodyWeightSection(
    model: ListViewModel,
    bodyEntries: List<BodyWeightEntry>,
    latestBody: BodyWeightEntry?,
    bodyDelta: Double?,
    currentBodyWeightKg: Double?,
) {
    SectionTitle("Masa ciała", "Aktualna masa wpływa na wynik Sinclair")
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ostatni pomiar", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Text(kgText(latestBody?.weightKg ?: currentBodyWeightKg), fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
                    Text(
                        latestBody?.let { polishDate(it.recordedOn) } ?: "Brak zapisanej masy",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                bodyDelta?.let { delta ->
                    InfoChip(
                        when {
                            delta > 0 -> "+${decimalText(delta, 1)} kg"
                            delta < 0 -> "${decimalText(delta, 1)} kg"
                            else -> "Bez zmiany"
                        },
                        emphasized = true,
                    )
                }
            }
            var bodyRange by androidx.compose.runtime.remember {
                mutableStateOf("all")
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "all" to "Od początku",
                    "year" to "1 rok",
                    "6m" to "6 mies.",
                    "3m" to "3 mies.",
                    "1m" to "1 mies.",
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = bodyRange == key,
                        onClick = { bodyRange = key },
                        label = { Text(label, fontSize = 12.sp) },
                        shape = Pill,
                        modifier = Modifier.height(38.dp),
                    )
                }
            }
            val rangedEntries = pl.cksslavia.slavsztanga.util.WeightGoal.filterRange(
                bodyEntries.mapNotNull { entry ->
                    runCatching { LocalDate.parse(entry.recordedOn) }.getOrNull()
                        ?.let { it to entry.weightKg }
                },
                bodyRange,
            )
            if (rangedEntries.size >= 2) {
                GradientLineChart(
                    values = rangedEntries.map { it.second },
                    chartDescription = "Historia masy ciała od ${kgText(rangedEntries.first().second)} do ${kgText(rangedEntries.last().second)}",
                    scaleFromZero = false,
                    targetValue = model.bodyTargetKg,
                )
            }
            model.bodyTargetKg?.let { target ->
                val forecast = pl.cksslavia.slavsztanga.util.WeightGoal.forecast(
                    rangedEntries,
                    target,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "Cel: ${kgText(target)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                        if (forecast != null) {
                            Text(
                                when {
                                    forecast.remainingKg == 0.0 -> "Cel osiągnięty."
                                    forecast.remainingKg > 0 ->
                                        "Do celu pozostało: +${decimalText(forecast.remainingKg, 1)} kg"
                                    else ->
                                        "Do celu pozostało: ${decimalText(forecast.remainingKg, 1)} kg"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            )
                            Text(
                                forecast.etaDate?.let { eta ->
                                    "Prognoza osiągnięcia celu: ${polishDate(eta.toString())}" +
                                        " (tempo ${decimalText(forecast.kgPerWeek, 2)} kg/tydz.)"
                                } ?: "Brak prognozy — trend z wybranego zakresu nie prowadzi do celu.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    model.bodyTargetInput,
                    { model.bodyTargetInput = sanitizeDecimalInput(it) },
                    label = { Text("Cel masy (kg)") },
                    placeholder = { Text("np. 65") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedButton(
                    onClick = { model.saveBodyTarget() },
                    shape = Pill,
                    modifier = Modifier.height(50.dp),
                ) {
                    Text("Zapisz cel", fontWeight = FontWeight.Bold)
                }
            }
            model.info?.let { message ->
                Text(
                    message,
                    color = if (message.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor(),
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                )
            }
            OutlinedTextField(
                model.body,
                { model.body = sanitizeDecimalInput(it) },
                label = { Text("Nowa masa ciała (kg)") },
                placeholder = { Text("np. 64,5") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                enabled = !model.savingBody,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { model.saveBody() }),
            )
            Button(
                onClick = { model.saveBody() },
                enabled = !model.savingBody,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = Pill,
            ) {
                if (model.savingBody) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Zapisywanie…")
                } else {
                    Icon(Icons.Filled.MonitorWeight, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Zapisz masę")
                }
            }
            if (bodyEntries.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                Text("Ostatnie wpisy", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                bodyEntries.asReversed().take(5).forEach { entry ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(kgText(entry.weightKg), fontWeight = FontWeight.Bold)
                            Text(shortPolishDate(entry.recordedOn), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        IconButton(
                            onClick = { model.deleteBody(entry) },
                            enabled = model.deletingBodyDate == null,
                            modifier = Modifier.size(44.dp),
                        ) {
                            if (model.deletingBodyDate == entry.recordedOn) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Usuń wpis masy z ${shortPolishDate(entry.recordedOn)}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
