package pl.cksslavia.slavsztanga.trener

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import pl.cksslavia.slavsztanga.ui.Pill
import kotlin.math.roundToInt

@Composable
internal fun PlanEditorBody(
    name: String,
    notes: String,
    kind: String,
    items: List<DraftItem>,
    exercises: List<ExerciseRow>,
    athletes: List<AthleteRow>,
    previewAthlete: AthleteRow?,
    previewRecords: Map<String, Double>,
    draftRestored: Boolean,
    onName: (String) -> Unit,
    onNotes: (String) -> Unit,
    onKind: (String) -> Unit,
    onSelectAthlete: (AthleteRow?) -> Unit,
    onEditItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onDuplicateItem: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onAddExercise: () -> Unit,
    onDiscardDraft: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Gest przeciągania żyje dłużej niż jedna kompozycja — musi widzieć
    // aktualną kolejność, inaczej zamiany liczyłyby się na starej liście.
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<String, Int>() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        if (draftRestored) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Przywrócono szkic zapisany na telefonie.",
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = onDiscardDraft) { Text("Odrzuć szkic") }
                    }
                }
            }
        }
        item {
            CreatorCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = onName,
                    label = { Text("Nazwa planu") },
                    placeholder = { Text("np. Rwanie + przysiad A") },
                    singleLine = true,
                    isError = name.isNotBlank() && name.trim().length < 2,
                    supportingText = if (name.isNotBlank() && name.trim().length < 2) {
                        { Text("Nazwa ma mieć co najmniej 2 znaki") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotes,
                    label = { Text("Notatka dla zawodnika (opcjonalnie)") },
                    minLines = 1,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentedChoice(
                    options = listOf("day" to "Plan dnia", "template" to "Szablon planu"),
                    selected = kind,
                    onSelect = onKind,
                )
                Text(
                    if (kind == "template") {
                        "Szablon przy przypisaniu tworzy kopię dnia — edycja szablonu nie zmieni już przypisanych treningów."
                    } else {
                        "Plan dnia przypiszesz zawodnikom na konkretną datę."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Ćwiczenia", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text(
                        "Dotknij ćwiczenia, aby edytować je w arkuszu. Przytrzymaj uchwyt, aby zmienić kolejność.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                Button(onClick = onAddExercise, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Dodaj", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (items.isEmpty()) {
            item {
                CreatorEmpty(
                    "Plan jest pusty",
                    "Dodaj pierwsze ćwiczenie ze słownika. Obciążenie ustawisz w kg albo jako procent rekordu, także innego ćwiczenia — np. ciągi na 150% rwania.",
                    "Dodaj ćwiczenie",
                ) { onAddExercise() }
            }
        }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            val isDragging = draggingKey == item.key
            Box(
                Modifier
                    .zIndex(if (isDragging) 2f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffset.roundToInt() else 0) }
                    .graphicsLayer {
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    }
                    .then(if (isDragging) Modifier.shadow(12.dp, RoundedCornerShape(20.dp)) else Modifier)
                    .onGloballyPositioned { itemHeights[item.key] = it.size.height }
                    .animateItem(),
            ) {
                PlanItemRow(
                    index = index,
                    item = item,
                    records = previewRecords,
                    onEdit = { onEditItem(item.key) },
                    onRemove = { onRemoveItem(item.key) },
                    onDuplicate = { onDuplicateItem(item.key) },
                    dragModifier = Modifier.pointerInput(item.key, items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingKey = item.key
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                draggingKey = null
                                dragOffset = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragCancel = {
                                draggingKey = null
                                dragOffset = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount.y
                                val current = currentItems.indexOfFirst { it.key == item.key }
                                if (current >= 0) {
                                    val next = currentItems.getOrNull(current + 1)
                                    val previous = currentItems.getOrNull(current - 1)
                                    val nextHeight = next?.let { itemHeights[it.key] } ?: 0
                                    val previousHeight = previous?.let { itemHeights[it.key] } ?: 0
                                    when {
                                        next != null && nextHeight > 0 && dragOffset > nextHeight / 2f -> {
                                            currentOnMove(current, current + 1)
                                            dragOffset -= nextHeight
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        previous != null && previousHeight > 0 && dragOffset < -previousHeight / 2f -> {
                                            currentOnMove(current, current - 1)
                                            dragOffset += previousHeight
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            },
                        )
                    },
                )
            }
        }
        item {
            OutlinedButton(
                onClick = onAddExercise,
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Dodaj ćwiczenie ze słownika", fontWeight = FontWeight.Bold)
            }
        }
        item {
            AthleteKgSelector(
                athletes = athletes,
                selected = previewAthlete,
                onSelect = onSelectAthlete,
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
internal fun AthleteKgSelector(
    athletes: List<AthleteRow>,
    selected: AthleteRow?,
    onSelect: (AthleteRow?) -> Unit,
) {
    CreatorCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text("Przeliczanie % na kg", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    selected?.let { "Rekordy: ${it.displayName}" }
                        ?: "Wybierz zawodnika, aby widzieć kilogramy i talerze.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (athletes.isEmpty()) {
            Text(
                "Brak zawodników — procenty zapiszą się bez podglądu kg.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text("Bez zawodnika") },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                athletes.forEach { athlete ->
                    FilterChip(
                        selected = selected?.userId == athlete.userId,
                        onClick = { onSelect(athlete) },
                        label = { Text(athlete.displayName, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(shape = Pill, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                val background by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "segmentedChoice",
                )
                Surface(
                    shape = Pill,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = background),
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f).height(46.dp).clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(value)
                    },
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
