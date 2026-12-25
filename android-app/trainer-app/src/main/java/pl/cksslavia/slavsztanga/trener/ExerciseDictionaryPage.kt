package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.ui.CollapsibleHeader
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.glassCardBorder
import pl.cksslavia.slavsztanga.ui.glassCardElevation
import pl.cksslavia.slavsztanga.ui.warningColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseDictionaryPage(
    model: ExerciseDictionaryViewModel = hiltViewModel(),
) {
    var section by remember { mutableStateOf("exercises") }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ExerciseRow?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ExerciseRow?>(null) }
    var editingTag by remember { mutableStateOf<TagRow?>(null) }
    var creatingTag by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { model.refresh() }

    val visible = model.exercises.filter { row ->
        (showArchived || !row.archived) &&
            (category == null || row.category == category) &&
            (query.isBlank() ||
                row.name.contains(query, ignoreCase = true) ||
                row.tags.any { it.name.contains(query, ignoreCase = true) })
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Ćwiczenia używane w planach jednodniowych i programach długoterminowych. " +
                "Tagi to partie mięśniowe i oznaczenia pomocnicze.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        model.message?.let { text ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (model.messageIsError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text,
                        color = if (model.messageIsError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        model.deleteConflict?.let { row ->
                            Button(
                                onClick = { model.archiveExercise(row) },
                                enabled = !model.busy,
                                shape = Pill,
                                modifier = Modifier.height(44.dp),
                            ) {
                                Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(" Archiwizuj zamiast usuwać", fontWeight = FontWeight.Bold)
                            }
                        }
                        TextButton(onClick = { model.dismissMessage() }) { Text("Zamknij") }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = section == "exercises",
                onClick = { section = "exercises" },
                label = { Text("Ćwiczenia (${model.exercises.count { !it.archived }})", fontWeight = FontWeight.Bold) },
                shape = Pill,
                modifier = Modifier.height(44.dp),
            )
            FilterChip(
                selected = section == "tags",
                onClick = { section = "tags" },
                label = { Text("Tagi (${model.tags.count { !it.archived }})", fontWeight = FontWeight.Bold) },
                shape = Pill,
                modifier = Modifier.height(44.dp),
            )
            Spacer(Modifier.weight(1f))
            if (section == "exercises") {
                Button(
                    onClick = { creating = true },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Nowe", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { creatingTag = true },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Nowy tag", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (model.loading) {
            repeat(4) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().height(84.dp),
                ) {}
            }
        } else if (section == "exercises") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj ćwiczenia lub tagu") },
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
                    label = { Text("Wszystkie", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                exerciseCategories.forEach { (id, label) ->
                    FilterChip(
                        selected = category == id,
                        onClick = { category = if (category == id) null else id },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = !showArchived },
                    label = { Text("Archiwum", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
            }
            if (visible.isEmpty()) {
                EmptyState(
                    Icons.Filled.Search,
                    "Brak ćwiczeń",
                    if (query.isNotBlank() || category != null) {
                        "Żadne ćwiczenie nie pasuje do filtrów. Zmień wyszukiwanie albo dodaj nowe."
                    } else {
                        "Dodaj pierwsze ćwiczenie do słownika."
                    },
                    "Nowe ćwiczenie",
                ) { creating = true }
            }
            visible.groupBy { it.category }.forEach { (cat, rows) ->
                CollapsibleHeader(id = "dictionary-$cat", title = categoryLabel(cat), count = rows.size) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { row ->
                            ExerciseDictionaryCard(
                                row = row,
                                busy = model.busy,
                                onEdit = { editing = row },
                                onArchiveToggle = {
                                    if (row.archived) model.restoreExercise(row) else model.archiveExercise(row)
                                },
                                onDelete = { deleting = row },
                            )
                        }
                    }
                }
            }
        } else {
            if (model.tags.isEmpty()) {
                EmptyState(
                    Icons.Filled.Add,
                    "Brak tagów",
                    "Tagi (np. nogi, plecy, technika) pomagają filtrować słownik przy układaniu planu.",
                    "Nowy tag",
                ) { creatingTag = true }
            }
            model.tags.forEach { tag ->
                Card {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tag.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            val used = model.exercises.count { ex -> ex.tags.any { it.id == tag.id } }
                            Text(
                                "Używany w $used ćwiczeniach",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        if (tag.archived) Badge("Archiwum", warningColor())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editingTag = tag },
                            enabled = !model.busy,
                            shape = Pill,
                            modifier = Modifier.height(44.dp),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" Edytuj", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (tag.archived) model.restoreTag(tag) else model.archiveTag(tag)
                            },
                            enabled = !model.busy,
                            shape = Pill,
                            modifier = Modifier.height(44.dp),
                        ) {
                            Icon(
                                if (tag.archived) Icons.Filled.Restore else Icons.Filled.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                if (tag.archived) " Przywróć" else " Archiwizuj",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        ExerciseFormSheet(
            model = model,
            initial = editing,
            onDismiss = {
                creating = false
                editing = null
            },
        )
    }
    if (creatingTag || editingTag != null) {
        TagFormSheet(
            model = model,
            initial = editingTag,
            onDismiss = {
                creatingTag = false
                editingTag = null
            },
        )
    }
    deleting?.let { row ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { deleting = null },
            title = { Text("Usunąć ćwiczenie na stałe?") },
            text = {
                Text(
                    "„${row.name}” zniknie ze słownika bezpowrotnie. Jeśli jest używane " +
                        "w planach albo dzienniku, serwer odmówi (409) i zaproponuje archiwizację.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        model.deleteExercise(row)
                    },
                ) { Text("Usuń na stałe", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun ExerciseDictionaryCard(
    row: ExerciseRow,
    busy: Boolean,
    onEdit: () -> Unit,
    onArchiveToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder()
            ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        categoryLabel(row.category) +
                            (recordLiftLabel(row.recordLift)?.let { " · % rekordu: $it" } ?: "") +
                            if (!row.videoUrl.isNullOrBlank()) " · wideo" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                if (row.archived) Badge("Archiwum", warningColor())
            }
            if (row.description.isNotBlank()) {
                Text(
                    row.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (row.tags.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.tags.forEach { tag -> Badge(tag.name, MaterialTheme.colorScheme.primary) }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Edytuj", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onArchiveToggle,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(
                        if (row.archived) Icons.Filled.Restore else Icons.Filled.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (row.archived) " Przywróć" else " Archiwizuj",
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onDelete,
                    enabled = !busy,
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(" Usuń", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
