package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
                    modifier = Modifier.height(48.dp),
                )
                SetLoadField(
                    itemKey = item.key,
                    index = index,
                    value = value,
                    percent = (item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent",
                    modifier = Modifier.weight(1f),
                ) { parsed ->
                    onUpdate {
                        it.copy(setLoads = it.setLoads.mapIndexed { i, old -> if (i == index) parsed else old })
                    }
                }
                SetRepsField(
                    itemKey = item.key,
                    index = index,
                    value = item.setReps.getOrNull(index) ?: item.reps.toIntOrNull() ?: 1,
                    modifier = Modifier.width(92.dp),
                ) { parsed ->
                    onUpdate {
                        val reps = List(it.setLoads.size) { i -> it.setReps.getOrNull(i) ?: it.reps.toIntOrNull() ?: 1 }
                        it.copy(setReps = reps.mapIndexed { i, old -> if (i == index) parsed else old })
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

/**
 * Pole ciężaru serii edytowalne jako tekst: da się wyczyścić i pisać
 * ułamki („62,” -> „62,5”). Puste/błędne pole pokazuje błąd i nie
 * nadpisuje modelu; po utracie fokusu wraca ostatnia poprawna wartość.
 */
@Composable
private fun SetLoadField(
    itemKey: String,
    index: Int,
    value: Double,
    percent: Boolean,
    modifier: Modifier = Modifier,
    onParsed: (Double) -> Unit,
) {
    var text by remember(itemKey, index) { mutableStateOf(formatKgInput(value)) }
    var focused by remember(itemKey, index) { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        if (!focused && parseKg(text) != value) text = formatKgInput(value)
    }
    val parsed = parseKg(text)
    NumberField(
        value = text,
        label = if (percent) "Procent (%)" else "Ciężar (kg)",
        error = if (parsed == null) "Wpisz liczbę" else null,
        decimal = true,
        modifier = modifier,
        onFocusLost = { focused = false; if (parseKg(text) == null) text = formatKgInput(value) },
    ) { raw ->
        focused = true
        text = sanitizeDecimalInput(raw)
        parseKg(text)?.let(onParsed)
    }
}

/** Pole powtórzeń serii jako tekst: czyszczenie dozwolone, zakres 1–100. */
@Composable
private fun SetRepsField(
    itemKey: String,
    index: Int,
    value: Int,
    modifier: Modifier = Modifier,
    onParsed: (Int) -> Unit,
) {
    var text by remember(itemKey, index) { mutableStateOf(value.toString()) }
    var focused by remember(itemKey, index) { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        if (!focused && text.toIntOrNull() != value) text = value.toString()
    }
    val parsed = text.toIntOrNull()?.takeIf { it in 1..100 }
    NumberField(
        value = text,
        label = "Powt.",
        error = if (parsed == null) "1–100" else null,
        decimal = false,
        modifier = modifier,
        onFocusLost = {
            focused = false
            if (text.toIntOrNull()?.takeIf { it in 1..100 } == null) text = value.toString()
        },
    ) { raw ->
        focused = true
        text = raw.filter { it.isDigit() }.take(3)
        text.toIntOrNull()?.takeIf { it in 1..100 }?.let(onParsed)
    }
}
