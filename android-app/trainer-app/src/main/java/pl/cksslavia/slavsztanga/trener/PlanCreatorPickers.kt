package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion
import pl.cksslavia.slavsztanga.ui.glassCardElevation
import pl.cksslavia.slavsztanga.ui.successColor

@Composable
internal fun NumberField(
    value: String,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.height(72.dp),
    )
}

@Composable
internal fun AnimatedKgText(kg: Double?, fallback: String) {
    val reducedMotion = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = (kg ?: 0.0).toFloat(),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "animatedKg",
    )
    Text(
        if (kg == null) fallback else "${PlanEditorLogic.formatNumber(animated.toDouble())} kg",
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
    )
}

private data class CreatorPlate(val kg: Double, val color: Color, val heightFraction: Float)

private fun creatorPlatesPerSide(targetKg: Double, barKg: Double = 20.0): List<CreatorPlate> {
    var remaining = ((targetKg - barKg) / 2.0).coerceAtLeast(0.0)
    val catalog = listOf(
        CreatorPlate(25.0, Color(0xFFD32F2F), 1.0f),
        CreatorPlate(20.0, Color(0xFF1565C0), 0.95f),
        CreatorPlate(15.0, Color(0xFFF9A825), 0.88f),
        CreatorPlate(10.0, Color(0xFF2E7D32), 0.78f),
        CreatorPlate(5.0, Color(0xFFECEFF1), 0.62f),
        CreatorPlate(2.5, Color(0xFFD32F2F), 0.5f),
        CreatorPlate(1.25, Color(0xFF90A4AE), 0.42f),
        CreatorPlate(0.5, Color(0xFFB0BEC5), 0.36f),
    )
    val result = mutableListOf<CreatorPlate>()
    for (plate in catalog) {
        while (remaining + 0.001 >= plate.kg && result.size < 8) {
            result += plate
            remaining -= plate.kg
        }
    }
    return result
}

@Composable
internal fun BarbellPlates(targetKg: Double?) {
    if (targetKg == null || targetKg <= 0.0) return
    val reducedMotion = rememberReducedMotion()
    val animatedKg by animateFloatAsState(
        targetValue = targetKg.toFloat(),
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "barbellKg",
    )
    val plates = remember(animatedKg) { creatorPlatesPerSide(animatedKg.toDouble()) }
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(68.dp)) {
            val centerY = size.height / 2f
            val barHeight = 7f
            drawRect(
                barColor,
                topLeft = Offset(0f, centerY - barHeight / 2f),
                size = Size(size.width, barHeight),
            )
            val plateWidth = 13f
            val gap = 3f
            val totalWidth = plates.size * (plateWidth + gap)
            var leftX = size.width / 2f - 34f - totalWidth
            var rightX = size.width / 2f + 34f
            plates.forEach { plate ->
                val height = size.height * plate.heightFraction
                drawRect(plate.color, topLeft = Offset(leftX, centerY - height / 2f), size = Size(plateWidth, height))
                drawRect(plate.color, topLeft = Offset(rightX, centerY - height / 2f), size = Size(plateWidth, height))
                leftX += plateWidth + gap
                rightX += plateWidth + gap
            }
            drawRect(
                barColor.copy(alpha = 0.55f),
                topLeft = Offset(size.width / 2f - 34f, centerY - 11f),
                size = Size(68f, 22f),
            )
        }
        Text(
            if (plates.isEmpty()) {
                "Sam gryf 20 kg · cel ${PlanEditorLogic.formatNumber(targetKg)} kg"
            } else {
                "Gryf 20 kg + na stronę: " +
                    plates.joinToString(" + ") { PlanEditorLogic.formatNumber(it.kg) } +
                    " kg · razem ${PlanEditorLogic.formatNumber(targetKg)} kg"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExercisePickerSheet(
    exercises: List<ExerciseRow>,
    tags: List<TagRow>,
    alreadyInPlan: Set<String>,
    onDismiss: () -> Unit,
    onPick: (ExerciseRow) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var tagId by remember { mutableStateOf<String?>(null) }
    val filtered = exercises.filter { exercise ->
        !exercise.archived &&
            (query.isBlank() || exercise.name.contains(query, ignoreCase = true)) &&
            (category == null || exercise.category == category) &&
            (tagId == null || exercise.tags.any { it.id == tagId })
    }
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Dodaj ćwiczenie", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Słownik ćwiczeń po polsku. Tapnij, aby dodać do planu — arkusz zostaje otwarty, możesz dodać kilka naraz.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj ćwiczenia") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = category == null,
                    onClick = { category = null },
                    label = { Text("Wszystkie") },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                PlanEditorLogic.categories.forEach { value ->
                    FilterChip(
                        selected = category == value,
                        onClick = { category = if (category == value) null else value },
                        label = { Text(PlanEditorLogic.categoryLabel(value)) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            if (tags.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tagId == tag.id,
                            onClick = { tagId = if (tagId == tag.id) null else tag.id },
                            label = { Text(tag.name) },
                            shape = Pill,
                            modifier = Modifier.height(40.dp),
                        )
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak ćwiczeń",
                            "Żadne ćwiczenie nie pasuje do wyszukiwania i filtrów. Zmień kryteria albo dodaj ćwiczenie do słownika w webie.",
                        )
                    }
                }
                items(filtered, key = { it.id }) { exercise ->
                    val inPlan = exercise.id in alreadyInPlan
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        shadowElevation = glassCardElevation(),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(exercise) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(exercise.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    listOfNotNull(
                                        PlanEditorLogic.categoryLabel(exercise.category),
                                        exercise.recordLift?.let { "rekord: ${PlanEditorLogic.liftLabel(it)}" },
                                        exercise.tags.takeIf { it.isNotEmpty() }
                                            ?.joinToString(", ") { it.name },
                                    ).joinToString(" · "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (inPlan) CreatorBadge("W planie", successColor())
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "Dodaj ${exercise.name}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourcePickerSheet(
    item: DraftItem,
    exercises: List<ExerciseRow>,
    onDismiss: () -> Unit,
    onPickExercise: (ExerciseRow) -> Unit,
    onPickBasis: (String) -> Unit,
    onPickOwn: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val withRecord = exercises.filter { exercise ->
        !exercise.archived && exercise.recordLift != null &&
            (query.isBlank() || exercise.name.contains(query, ignoreCase = true))
    }
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Źródło procentu rekordu", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(
                "Procent może odnosić się do innego ćwiczenia — np. ciągi rwaniowe na 150% rwania. Dla tego samego ćwiczenia limit to 110%, dla innego 200%.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            OutlinedButton(onClick = onPickOwn, shape = Pill, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(
                    "Rekord tego ćwiczenia (${item.exerciseName})",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Baza rekordu", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlanEditorLogic.recordLifts.forEach { lift ->
                    FilterChip(
                        selected = item.percentBasis == lift && item.percentExerciseId == null,
                        onClick = { onPickBasis(lift) },
                        label = { Text(PlanEditorLogic.liftLabel(lift)) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj ćwiczenia źródłowego") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                Modifier.fillMaxWidth().height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (withRecord.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak ćwiczeń z rekordem",
                            "Ćwiczenie źródłowe musi mieć przypisany rekord w słowniku. Możesz też wybrać bazę rekordu powyżej.",
                        )
                    }
                }
                items(withRecord, key = { it.id }) { exercise ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        shadowElevation = glassCardElevation(),
                        modifier = Modifier.fillMaxWidth().clickable { onPickExercise(exercise) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    "Rekord: ${PlanEditorLogic.liftLabel(exercise.recordLift)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                )
                            }
                            if (item.percentExerciseId == exercise.id) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrane", tint = successColor())
                            }
                        }
                    }
                }
            }
        }
    }
}
