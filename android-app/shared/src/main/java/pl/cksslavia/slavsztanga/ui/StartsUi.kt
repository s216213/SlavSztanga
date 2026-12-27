package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import pl.cksslavia.slavsztanga.data.AthleteStart
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import java.time.LocalDate

/**
 * Historia startów: minimalna lista (zawody + dwubój), szczegóły
 * i formularz historycznego startu w arkuszach modalnych.
 * Zawodnik widzi swoje starty; trener widzi i dodaje ([canAdd]).
 */
@Composable
fun StartsSection(
    athleteId: String?,
    athleteName: String = "",
    canAdd: Boolean = false,
    model: InsightsViewModel = hiltViewModel(),
) {
    if (!LocalFeatureFlags.current.startHistory) return
    LaunchedEffect(athleteId) { model.load(athleteId, athleteName) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<AthleteStart?>(null) }
    var adding by remember { mutableStateOf(false) }
    val visible = model.starts.filter {
        query.isBlank() ||
            it.competition.contains(query, ignoreCase = true) ||
            it.date.contains(query) ||
            it.category.orEmpty().contains(query, ignoreCase = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CollapsibleHeader(
            "starts-history", "Historia startów", count = model.starts.size,
            action = if (canAdd) {
                {
                    Button(
                        onClick = { adding = true },
                        shape = Pill,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Dodaj start", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            } else null,
        ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        model.addInfo?.let {
            Text(
                it,
                color = if (it.startsWith("Nie")) MaterialTheme.colorScheme.error else successColor(),
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
            )
        }
        when {
            model.startsLoading && model.starts.isEmpty() ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
            model.startsError != null && model.starts.isEmpty() -> MinimalEmptyState(
                Icons.Filled.EmojiEvents,
                "Nie udało się wczytać startów",
                model.startsError.orEmpty(),
                "Spróbuj ponownie",
            ) { model.refresh() }
            model.starts.isEmpty() -> MinimalEmptyState(
                Icons.Filled.EmojiEvents,
                "Brak startów",
                if (canAdd) {
                    "Dodaj pierwszy historyczny start zawodnika."
                } else {
                    "Twoje starty w zawodach pojawią się tutaj."
                },
                if (canAdd) "Dodaj start" else null,
                if (canAdd) ({ adding = true }) else null,
            )
            else -> {
                if (model.starts.size > 4) {
                    MinimalSearchField(query, { query = it }, "Szukaj zawodów")
                }
                if (visible.isEmpty()) {
                    MinimalEmptyState(
                        Icons.Filled.EmojiEvents,
                        "Nic tu nie ma",
                        "Żaden start nie pasuje do wyszukiwania.",
                        "Wyczyść wyszukiwanie",
                    ) { query = "" }
                }
                visible.forEach { start ->
                    PremiumAccentCard(onClick = { detail = start }) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    start.competition.ifBlank { "Zawody" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                )
                                Text(
                                    listOfNotNull(
                                        insightDate(start.date),
                                        start.category?.let { "kat. $it" },
                                        start.place?.let { "miejsce $it" },
                                    ).joinToString(" · "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    insightKg(start.total),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "dwubój",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        }
    }
    detail?.let { start ->
        MinimalSheet(
            title = start.competition.ifBlank { "Start w zawodach" },
            onDismiss = { detail = null },
        ) { StartDetail(start) }
    }
    if (adding) {
        MinimalSheet(title = "Dodaj historyczny start", onDismiss = { adding = false }) {
            StartForm(
                busy = model.addBusy,
                defaultCategory = model.weightCategory,
                onSave = { body -> model.addStart(body) { ok -> if (ok) adding = false } },
            )
        }
    }
}

@Composable
private fun StartDetail(start: AthleteStart) {
    Text(
        listOfNotNull(
            insightDate(start.date),
            start.category?.let { "kategoria $it" },
            start.place?.let { "miejsce $it" },
        ).joinToString(" · "),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 14.sp,
    )
    AttemptsRow("Rwanie", start.snatchAttempts, start.snatchKg)
    AttemptsRow("Podrzut", start.cleanAndJerkAttempts, start.cleanAndJerkKg)
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    DetailRow("Dwubój", insightKg(start.total))
    start.sinclair?.let { DetailRow("Sinclair", "${insightNumber(it)} pkt") }
    start.bodyWeightKg?.let { DetailRow("Masa na ważeniu", insightKg(it)) }
    if (start.notes.isNotBlank()) {
        Text(start.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
private fun AttemptsRow(label: String, attempts: List<Double?>, best: Double?) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            when {
                attempts.isNotEmpty() -> attempts.joinToString(" · ") { insightKg(it) }
                best != null -> insightKg(best)
                else -> "—"
            },
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 15.sp,
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
    }
}

/** Formularz historycznego startu trenera (arkusz, jedna akcja zapisu). */
@Composable
private fun StartForm(
    busy: Boolean,
    defaultCategory: String?,
    onSave: (JsonObject) -> Unit,
) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var competition by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(defaultCategory.orEmpty()) }
    var snatch by remember { mutableStateOf(listOf("", "", "")) }
    var jerk by remember { mutableStateOf(listOf("", "", "")) }
    var bodyWeight by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    val dateOk = runCatching { LocalDate.parse(date) }.isSuccess
    val total = listOf(snatch, jerk).map { attempts ->
        attempts.mapNotNull { parseKg(it) }.maxOrNull()
    }
    val canSave = !busy && dateOk && competition.isNotBlank() &&
        (total[0] != null || total[1] != null)

    OutlinedTextField(
        date, { date = it.trim() },
        label = { Text("Data (RRRR-MM-DD)") },
        singleLine = true,
        isError = date.isNotBlank() && !dateOk,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        competition, { competition = it },
        label = { Text("Zawody") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        category, { category = it },
        label = { Text("Kategoria wagowa (np. 65)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    AttemptsFields("Próby rwania (kg)", snatch) { snatch = it }
    AttemptsFields("Próby podrzutu (kg)", jerk) { jerk = it }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            bodyWeight, { bodyWeight = sanitizeDecimalInput(it) },
            label = { Text("Masa (kg)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            place, { place = it.filter { ch -> ch.isDigit() }.take(3) },
            label = { Text("Miejsce") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
        )
    }
    if (total[0] != null && total[1] != null) {
        Text(
            "Dwubój: ${insightKg(total[0]!! + total[1]!!)}",
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 16.sp,
        )
    }
    Button(
        onClick = {
            onSave(
                JsonObject().apply {
                    addProperty("date", date)
                    addProperty("competition", competition.trim())
                    category.trim().takeIf { it.isNotEmpty() }
                        ?.let { addProperty("category", it) }
                    add("snatch_attempts", attemptsJson(snatch))
                    add("clean_and_jerk_attempts", attemptsJson(jerk))
                    total[0]?.let { addProperty("snatch_kg", it) }
                    total[1]?.let { addProperty("clean_and_jerk_kg", it) }
                    if (total[0] != null && total[1] != null) {
                        addProperty("total_kg", total[0]!! + total[1]!!)
                    }
                    parseKg(bodyWeight)?.let { addProperty("body_weight_kg", it) }
                    place.toIntOrNull()?.let { addProperty("place", it) }
                },
            )
        },
        enabled = canSave,
        shape = Pill,
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                Modifier.size(20.dp), strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Text("  Zapisywanie…", fontWeight = FontWeight.Bold)
        } else {
            Text("Zapisz start", fontWeight = FontWeight.Bold)
        }
    }
    OutlinedButton(
        onClick = {
            date = LocalDate.now().toString()
            competition = ""
            snatch = listOf("", "", "")
            jerk = listOf("", "", "")
            bodyWeight = ""
            place = ""
        },
        shape = Pill,
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) { Text("Wyczyść formularz") }
}

@Composable
private fun AttemptsFields(
    label: String,
    values: List<String>,
    onChange: (List<String>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEachIndexed { index, value ->
                OutlinedTextField(
                    value,
                    { raw ->
                        onChange(values.mapIndexed { i, old ->
                            if (i == index) sanitizeDecimalInput(raw) else old
                        })
                    },
                    label = { Text("${index + 1}. próba") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun attemptsJson(values: List<String>): JsonArray = JsonArray().apply {
    values.forEach { raw -> parseKg(raw)?.let { add(it) } }
}
