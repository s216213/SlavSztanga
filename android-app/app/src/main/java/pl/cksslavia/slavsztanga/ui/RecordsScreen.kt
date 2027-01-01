package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.util.totalTrend

@Composable
private fun LiftRecordCard(
    title: String,
    value: Double?,
    achievedOn: String?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = premiumCardElevation(),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = if (value == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            AnimatedKgText(value, fontSize = 30.sp)
            Text(
                if (value == null) "Brak rekordu" else "Rekord z ${polishDate(achievedOn)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun RecordsScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { model.loadRecords() }
    val records = model.records
    val current = records?.current
    val history = records?.history.orEmpty().filterNot { it.archived }
    val latestSnatch = history.filter { it.lift == "snatch" }.maxByOrNull { it.achievedOn }
    val latestCleanAndJerk = history.filter { it.lift == "clean_and_jerk" }.maxByOrNull { it.achievedOn }
    val hasAnyRecord = current?.total != null || history.isNotEmpty()
    val totalTrend = remember(history) {
        var bestSnatch: Double? = null
        var bestCleanAndJerk: Double? = null
        history.sortedBy { it.achievedOn }.mapNotNull { row ->
            when (row.lift) {
                "snatch" -> bestSnatch = maxOf(bestSnatch ?: row.weightKg, row.weightKg)
                "clean_and_jerk" -> bestCleanAndJerk = maxOf(bestCleanAndJerk ?: row.weightKg, row.weightKg)
            }
            val snatch = bestSnatch
            val cleanAndJerk = bestCleanAndJerk
            if (snatch != null && cleanAndJerk != null) snatch + cleanAndJerk else null
        }
    }
    var deletingRecord by remember { mutableStateOf<pl.cksslavia.slavsztanga.data.RecordHistory?>(null) }
    var editingRecord by remember { mutableStateOf<pl.cksslavia.slavsztanga.data.RecordHistory?>(null) }
    val bodyEntries = model.bodyEntries.sortedBy { it.recordedOn }
    val latestBody = bodyEntries.lastOrNull()
    val previousBody = bodyEntries.dropLast(1).lastOrNull()
    val bodyDelta = if (latestBody != null && previousBody != null) {
        latestBody.weightKg - previousBody.weightKg
    } else {
        null
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = nestedAboveBottomBarInsets(), topBar = { SubBar("Rekordy życiowe", onBack, showBack = false) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (model.loading && records == null) {
                SkeletonBlock(190.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { SkeletonBlock(132.dp) }
                    Box(Modifier.weight(1f)) { SkeletonBlock(132.dp) }
                }
                SkeletonBlock(180.dp)
                SkeletonBlock(220.dp)
            } else {
                model.recordsError?.let { error ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Nie udało się wczytać danych", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            OutlinedButton(onClick = { model.loadRecords() }, shape = Pill, modifier = Modifier.height(48.dp)) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Spróbuj ponownie")
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = premiumCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "DWUBÓJ",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    )
                                    Text("Suma rwania i podrzutu", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                    Icon(
                                        Icons.Filled.EmojiEvents,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(11.dp).size(26.dp),
                                    )
                                }
                            }
                            AnimatedKgText(current?.total, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                InfoChip("Sinclair ${decimalText(current?.sinclair)}", emphasized = current?.sinclair != null)
                                InfoChip("Masa ${kgText(current?.bodyWeightKg ?: latestBody?.weightKg)}")
                            }
                            Text(
                                when {
                                    current?.sinclair != null ->
                                        "Sinclair porównuje dwubój z uwzględnieniem masy ciała i płci — im wyższy, tym lepszy wynik względny."
                                    current?.total == null ->
                                        "Po zapisaniu pierwszych rekordów zobaczysz tutaj sumę dwuboju i wynik Sinclair."
                                    current.bodyWeightKg == null ->
                                        "Dodaj masę ciała poniżej, aby obliczyć wynik Sinclair."
                                    else -> "Uzupełnij płeć w profilu zawodnika, aby obliczyć wynik Sinclair."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                if (!hasAnyRecord) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(14.dp).size(30.dp),
                                )
                            }
                            Text("Brak rekordów", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            Text(
                                "Rekordy pojawią się po zalogowaniu treningu i potwierdzeniu najlepszych podejść.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            )
                            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text("Wróć do treningu")
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiftRecordCard("Rwanie", current?.snatch, latestSnatch?.achievedOn, Modifier.weight(1f))
                    LiftRecordCard("Podrzut", current?.cleanAndJerk, latestCleanAndJerk?.achievedOn, Modifier.weight(1f))
                }

                val otherRecords = listOfNotNull(
                    current?.backSquat?.let { "Przysiad tylny" to it },
                    current?.frontSquat?.let { "Przysiad przedni" to it },
                    current?.deadlift?.let { "Martwy ciąg" to it },
                )
                if (otherRecords.isNotEmpty()) {
                    CollapsibleHeader("records-other", "Pozostałe rekordy", count = otherRecords.size) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            otherRecords.forEachIndexed { index, (label, value) ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(label, fontWeight = FontWeight.Medium)
                                    Text(kgText(value), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    }
                }

                CollapsibleHeader("records-trend", "Trend dwuboju", subtitle = "Najlepsza suma osiągana na kolejnych etapach historii") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    shadowElevation = premiumCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (totalTrend.size >= 2) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Początek ${kgText(totalTrend.first())}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text("Teraz ${kgText(totalTrend.last())}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                            }
                            GradientLineChart(
                                values = totalTrend,
                                chartDescription = "Trend dwuboju od ${kgText(totalTrend.first())} do ${kgText(totalTrend.last())}",
                                scaleFromZero = false,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Wykres pojawi się, gdy historia będzie zawierała co najmniej dwa etapy dwuboju.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
                }

                CollapsibleHeader("records-history", "Historia rekordów", count = history.size, subtitle = if (history.isEmpty()) null else "Ostatnie potwierdzone wyniki") {
                if (history.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Historia jest jeszcze pusta.",
                            modifier = Modifier.padding(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            // Pełna historia, bez ucinania do 12 wpisów.
                            history.forEachIndexed { index, row ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                            Icon(
                                                Icons.Filled.EmojiEvents,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(8.dp).size(20.dp),
                                            )
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(liftLabel(row.lift), fontWeight = FontWeight.Bold, maxLines = 1)
                                            Text(shortPolishDate(row.achievedOn), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                        }
                                        Text(kgText(row.weightKg), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                    }
                                    if (row.lift != "total") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { editingRecord = row },
                                                enabled = model.editingRecordId == null,
                                                shape = Pill,
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) { Text("Edytuj", fontWeight = FontWeight.Bold) }
                                            OutlinedButton(
                                                onClick = { deletingRecord = row },
                                                enabled = model.deletingRecordId == null,
                                                shape = Pill,
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) {
                                                Text("Usuń", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }

                deletingRecord?.let { row ->
                    AlertDialog(
                        onDismissRequest = { deletingRecord = null },
                        title = { Text("Usunąć rekord na stałe?") },
                        text = {
                            Text(
                                "${liftLabel(row.lift)} ${kgText(row.weightKg)} z ${shortPolishDate(row.achievedOn)}. " +
                                    "Tego nie da się cofnąć, a bieżący rekord przeliczy się z pozostałej historii.",
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    model.deleteRecord(row.id)
                                    deletingRecord = null
                                },
                                enabled = model.deletingRecordId == null,
                                shape = Pill,
                            ) { Text("Usuń") }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { deletingRecord = null }, shape = Pill) {
                                Text("Anuluj")
                            }
                        },
                    )
                }

                model.info?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                editingRecord?.let { row ->
                    var weight by remember(row.id) {
                        mutableStateOf(row.weightKg.toString().replace('.', ','))
                    }
                    var date by remember(row.id) { mutableStateOf(row.achievedOn) }
                    val parsedWeight = weight.replace(',', '.').toDoubleOrNull()
                    val weightValid = parsedWeight != null && parsedWeight in 0.5..500.0
                    val dateValid = runCatching { java.time.LocalDate.parse(date) }.isSuccess
                    AlertDialog(
                        onDismissRequest = { editingRecord = null },
                        title = { Text("Edytuj rekord — ${liftLabel(row.lift)}") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                androidx.compose.material3.OutlinedTextField(
                                    weight, { weight = it },
                                    label = { Text("Ciężar (kg)") },
                                    isError = weight.isNotBlank() && !weightValid,
                                    supportingText = {
                                        if (weight.isNotBlank() && !weightValid) Text("Podaj ciężar 0,5–500 kg.")
                                    },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                androidx.compose.material3.OutlinedTextField(
                                    date, { date = it },
                                    label = { Text("Data (RRRR-MM-DD)") },
                                    isError = !dateValid,
                                    supportingText = {
                                        if (!dateValid) Text("Podaj datę w formacie RRRR-MM-DD.")
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    if (weightValid && dateValid) {
                                        model.editRecord(row.id, parsedWeight!!, date) { editingRecord = null }
                                    }
                                },
                                enabled = model.editingRecordId == null && weightValid && dateValid,
                                shape = Pill,
                            ) { Text("Zapisz zmiany") }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { editingRecord = null }, shape = Pill) { Text("Anuluj") }
                        },
                    )
                }
                RecordsBodyWeightSection(model, bodyEntries, latestBody, bodyDelta, current?.bodyWeightKg)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
