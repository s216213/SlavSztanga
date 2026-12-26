package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.SlavTokens
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg
import pl.cksslavia.slavsztanga.util.sanitizeDecimalInput
import kotlin.math.roundToInt

@Composable
internal fun PlanItemRow(
    index: Int,
    item: DraftItem,
    records: Map<String, Double>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDuplicate: () -> Unit,
    dragModifier: Modifier,
) {
    val errors = PlanEditorLogic.validateItem(item)
    val resolved = PlanEditorLogic.resolvedKg(item, records)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    CreatorCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                SlavTokens.BrandRedDeep,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${index + 1}",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.exerciseName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.sets.ifBlank { "?" }}×${item.reps.ifBlank { "?" }} · ${PlanEditorLogic.loadLabel(item)}" +
                        (resolved?.let { " · ${PlanEditorLogic.formatNumber(it)} kg" } ?: "") +
                        if ((item.restSeconds.toIntOrNull() ?: 0) > 0) " · przerwa ${item.restSeconds}s" else "",
                    color = if (errors.hasErrors) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Akcje ćwiczenia")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
                    DropdownMenuItem(
                        text = { Text("Edytuj") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplikuj") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Usuń", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = { menuOpen = false; confirmRemove = true },
                    )
                }
            }
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(dragModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.DragHandle,
                    contentDescription = "Przeciągnij, aby zmienić kolejność",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmRemove = false },
            title = { Text("Usunąć ćwiczenie z planu?") },
            text = { Text("„${item.exerciseName}” zniknie z tego planu po zapisaniu.") },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Anuluj") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanItemEditorSheet(
    item: DraftItem,
    exercises: List<ExerciseRow>,
    records: Map<String, Double>,
    athleteName: String?,
    onDismiss: () -> Unit,
    onUpdate: ((DraftItem) -> DraftItem) -> Unit,
    onRemove: () -> Unit,
    onDuplicate: () -> Unit,
) {
    val errors = PlanEditorLogic.validateItem(item)
    val resolved = PlanEditorLogic.resolvedKg(item, records)
    var sourcePickerOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        item.exerciseName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Edycja ćwiczenia · zmiany zapisują się w szkicu planu",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                Button(onClick = onDismiss, shape = Pill, modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gotowe", fontWeight = FontWeight.ExtraBold)
                }
            }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(
                        value = item.sets,
                        label = "Serie",
                        error = errors.sets,
                        modifier = Modifier.weight(1f),
                    ) { value ->
                        val clean = value.filter { ch -> ch.isDigit() }.take(2)
                        onUpdate {
                            val updated = it.copy(sets = clean)
                            clean.toIntOrNull()?.let { count ->
                                PlanEditorLogic.resizeSetLoads(updated, count)
                            } ?: updated
                        }
                    }
                    NumberField(
                        value = item.reps,
                        label = "Powtórzenia",
                        error = errors.reps,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(reps = value.filter { ch -> ch.isDigit() }.take(3)) } }
                    NumberField(
                        value = item.restSeconds,
                        label = "Przerwa (s)",
                        error = errors.rest,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(restSeconds = value.filter { ch -> ch.isDigit() }.take(4)) } }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(60, 90, 120, 180, 240).forEach { seconds ->
                        FilterChip(
                            selected = item.restSeconds == seconds.toString(),
                            onClick = { onUpdate { it.copy(restSeconds = seconds.toString()) } },
                            label = { Text("${seconds}s") },
                            shape = Pill,
                            modifier = Modifier.height(40.dp),
                        )
                    }
                }

                SegmentedChoice(
                    options = listOf("percent" to "% rekordu", "kg" to "Kilogramy"),
                    selected = item.loadType,
                    onSelect = { type ->
                        onUpdate {
                            val switched = it.copy(
                                loadType = type,
                                loadValue = if (type == "percent") {
                                    it.loadValue.takeIf { value ->
                                        (parseKg(value) ?: 0.0) in 30.0..200.0
                                    } ?: "70"
                                } else {
                                    resolved?.let { kg -> formatKgInput(kg) } ?: it.loadValue
                                },
                            )
                            if (switched.setLoads.isEmpty()) {
                                switched
                            } else {
                                PlanEditorLogic.enableSetLoads(switched.copy(setLoads = emptyList()))
                            }
                        }
                    },
                )

                if (item.loadType == "percent") {
                    val percent = parseKg(item.loadValue) ?: 70.0
                    val max = PlanEditorLogic.percentMax(item.sameExercisePercent)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Obciążenie",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            AnimatedKgText(
                                kg = resolved,
                                fallback = "${PlanEditorLogic.formatNumber(percent)}%",
                            )
                        }
                        Slider(
                            value = percent.toFloat().coerceIn(30f, max.toFloat()),
                            onValueChange = { value ->
                                val stepped = (value / 2.5f).roundToInt() * 2.5f
                                onUpdate { it.copy(loadValue = formatKgInput(stepped.toDouble())) }
                            },
                            valueRange = 30f..max.toFloat(),
                            steps = ((max - 30.0) / 2.5).toInt() - 1,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("30%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Text(
                                "${max.toInt()}%${if (item.sameExercisePercent) " tego ćwiczenia" else " innego ćwiczenia"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { sourcePickerOpen = true },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(Icons.Filled.FitnessCenter, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                item.percentExerciseName != null && !item.sameExercisePercent ->
                                    "Źródło: ${item.percentExerciseName}"
                                item.percentBasis != null ->
                                    "Baza: ${PlanEditorLogic.liftLabel(item.percentBasis)}"
                                else -> "Źródło: rekord tego ćwiczenia"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (percent > 100.0 && item.sameExercisePercent) {
                        Text(
                            "Powyżej 100% rekordu — upewnij się, że to celowe.",
                            color = warningColor(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NumberField(
                        value = item.loadValue,
                        label = if (item.loadType == "percent") "Procent (%)" else "Obciążenie (kg)",
                        error = errors.load,
                        decimal = true,
                        modifier = Modifier.weight(1f),
                    ) { value -> onUpdate { it.copy(loadValue = sanitizeDecimalInput(value)) } }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            athleteName?.let { "Dla: $it" } ?: "Bez zawodnika",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        AnimatedKgText(kg = resolved, fallback = "— kg")
                    }
                }
                SetLoadsSection(item = item, errors = errors, onUpdate = onUpdate)
                if (item.loadType == "percent" && resolved == null) {
                    Text(
                        when {
                            athleteName == null ->
                                "Wybierz zawodnika powyżej, aby zobaczyć przeliczenie na kg i talerze."
                            item.effectiveBasis == null ->
                                "To ćwiczenie nie ma rekordu — wybierz ćwiczenie źródłowe z rekordem."
                            else ->
                                "Zawodnik nie ma rekordu ${PlanEditorLogic.liftLabel(item.effectiveBasis)} — procent zapisze się bez przeliczenia."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                AnimatedVisibility(visible = resolved != null) {
                    BarbellPlates(targetKg = resolved)
                }

                Text(
                    "Sekcja planu dnia",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                SegmentedChoice(
                    options = listOf("warmup" to "Rozgrzewka", "main" to "Trening główny"),
                    selected = item.section,
                    onSelect = { section -> onUpdate { it.copy(section = section) } },
                )
                OutlinedTextField(
                    value = item.notes,
                    onValueChange = { value -> onUpdate { it.copy(notes = value) } },
                    label = { Text("Notatka do ćwiczenia (opcjonalnie)") },
                    placeholder = { Text("np. technika, tempo, wskazówka") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDuplicate,
                        shape = Pill,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Duplikuj", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { confirmRemove = true },
                        shape = Pill,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Usuń", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }

        }
    }
    if (sourcePickerOpen) {
        SourcePickerSheet(
            item = item,
            exercises = exercises,
            onDismiss = { sourcePickerOpen = false },
            onPickExercise = { exercise ->
                onUpdate {
                    it.copy(
                        percentExerciseId = exercise.id,
                        percentExerciseName = exercise.name,
                        percentExerciseRecordLift = exercise.recordLift,
                        percentBasis = exercise.recordLift,
                    )
                }
                sourcePickerOpen = false
            },
            onPickBasis = { basis ->
                onUpdate {
                    it.copy(
                        percentExerciseId = null,
                        percentExerciseName = null,
                        percentExerciseRecordLift = null,
                        percentBasis = basis,
                    )
                }
                sourcePickerOpen = false
            },
            onPickOwn = {
                onUpdate {
                    it.copy(
                        percentExerciseId = null,
                        percentExerciseName = null,
                        percentExerciseRecordLift = null,
                        percentBasis = item.recordLift,
                    )
                }
                sourcePickerOpen = false
            },
        )
    }
    if (confirmRemove) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmRemove = false },
            title = { Text("Usunąć ćwiczenie z planu?") },
            text = { Text("„${item.exerciseName}” zniknie z tego planu po zapisaniu.") },
            confirmButton = {
                TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text("Anuluj") }
            },
        )
    }
}
