package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput

/** Osobny ciężar i powtórzenia każdej serii: przełącznik i pola per seria (kg albo % rekordu). */
@Composable
internal fun SetLoadsSection(
    item: DraftItem,
    errors: ItemErrors,
    onUpdate: ((DraftItem) -> DraftItem) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Osobny ciężar i powtórzenia każdej serii", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                if (item.loadType == "percent") {
                    "Serie mogą mieszać % rekordu i kg."
                } else {
                    "Serie mogą mieszać kg i % rekordu."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        Switch(
            checked = item.setLoads.isNotEmpty(),
            onCheckedChange = { enabled ->
                onUpdate {
                    if (enabled) {
                        PlanEditorLogic.enableSetLoads(it)
                    } else {
                        it.copy(setLoads = emptyList(), setLoadTypes = emptyList(), setReps = emptyList())
                    }
                }
            },
        )
    }
    if (item.setLoads.isNotEmpty()) {
        item.setLoads.forEachIndexed { index, value ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Seria ${index + 1}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.width(72.dp),
                )
                FilterChip(
                    selected = (item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent",
                    onClick = {
                        onUpdate {
                            val types = List(it.setLoads.size) { i -> it.setLoadTypes.getOrNull(i) ?: it.loadType }
                            it.copy(setLoadTypes = types.mapIndexed { i, old ->
                                if (i == index) if (old == "percent") "kg" else "percent" else old
                            })
                        }
                    },
                    label = { Text(if ((item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent") "%" else "kg") },
                )
                NumberField(
                    value = formatKgInput(value),
                    label = if ((item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent") "Procent (%)" else "Ciężar (kg)",
                    error = null,
                    decimal = true,
                    modifier = Modifier.weight(1f),
                ) { raw ->
                    parseKg(sanitizeDecimalInput(raw))?.let { parsed ->
                        onUpdate {
                            it.copy(
                                setLoads = it.setLoads.mapIndexed { i, old ->
                                    if (i == index) parsed else old
                                },
                            )
                        }
                    }
                }
                NumberField(
                    value = (item.setReps.getOrNull(index) ?: item.reps.toIntOrNull() ?: 1).toString(),
                    label = "Powt.",
                    error = null,
                    decimal = false,
                    modifier = Modifier.width(76.dp),
                ) { raw ->
                    raw.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 100)?.let { parsed ->
                        onUpdate {
                            val reps = List(it.setLoads.size) { i -> it.setReps.getOrNull(i) ?: it.reps.toIntOrNull() ?: 1 }
                            it.copy(setReps = reps.mapIndexed { i, old -> if (i == index) parsed else old })
                        }
                    }
                }
            }
        }
        if (errors.load != null) {
            Text(
                errors.load,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
