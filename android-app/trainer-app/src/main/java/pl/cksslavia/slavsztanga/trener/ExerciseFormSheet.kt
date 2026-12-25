package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.ui.Pill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseFormSheet(
    model: ExerciseDictionaryViewModel,
    initial: ExerciseRow?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var category by remember(initial?.id) {
        mutableStateOf(initial?.category?.takeIf { it.isNotBlank() } ?: "akcesoria")
    }
    var videoUrl by remember(initial?.id) { mutableStateOf(initial?.videoUrl ?: "") }
    var recordLift by remember(initial?.id) { mutableStateOf(initial?.recordLift) }
    var selectedTags by remember(initial?.id) {
        mutableStateOf(initial?.tags?.map { it.id }?.toSet() ?: emptySet())
    }
    var newTag by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val activeTags = model.tags.filter { !it.archived }

    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (initial == null) "Nowe ćwiczenie" else "Edytuj ćwiczenie",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nazwa (po polsku)") },
                placeholder = { Text("np. Rwanie z podwyższenia") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Kategoria", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                exerciseCategories.forEach { (id, label) ->
                    FilterChip(
                        selected = category == id,
                        onClick = { category = id },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            Text("Procent liczony od rekordu", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = recordLift == null,
                    onClick = { recordLift = null },
                    label = { Text("Brak", fontWeight = FontWeight.Bold) },
                    shape = Pill,
                    modifier = Modifier.height(44.dp),
                )
                recordLifts.forEach { (id, label) ->
                    FilterChip(
                        selected = recordLift == id,
                        onClick = { recordLift = if (recordLift == id) null else id },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        shape = Pill,
                        modifier = Modifier.height(44.dp),
                    )
                }
            }
            Text("Tagi (partie mięśniowe)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (activeTags.isEmpty()) {
                Text(
                    "Brak tagów — dodaj pierwszy poniżej.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            } else {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    activeTags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in selectedTags,
                            onClick = {
                                selectedTags = if (tag.id in selectedTags) {
                                    selectedTags - tag.id
                                } else {
                                    selectedTags + tag.id
                                }
                            },
                            label = { Text(tag.name, fontWeight = FontWeight.Bold) },
                            shape = Pill,
                            modifier = Modifier.height(44.dp),
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newTag,
                    onValueChange = { newTag = it },
                    label = { Text("Nowy tag") },
                    placeholder = { Text("np. nogi") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            model.createTag(newTag)?.let { tag ->
                                selectedTags = selectedTags + tag.id
                                newTag = ""
                            }
                        }
                    },
                    enabled = !model.busy && newTag.trim().length >= 2,
                    shape = Pill,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Tag", fontWeight = FontWeight.Bold)
                }
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Opis / wskazówki (opcjonalnie)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )
            OutlinedTextField(
                value = videoUrl,
                onValueChange = { videoUrl = it },
                label = { Text("Link wideo https:// (opcjonalnie)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            localError?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("Anuluj", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        localError = when {
                            name.trim().length < 2 -> "Nazwa musi mieć co najmniej 2 znaki."
                            videoUrl.isNotBlank() && !videoUrl.trim().startsWith("https://") ->
                                "Link wideo musi zaczynać się od https://"
                            else -> null
                        }
                        if (localError == null) {
                            scope.launch {
                                val saved = model.saveExercise(
                                    id = initial?.id,
                                    name = name,
                                    description = description,
                                    category = category,
                                    videoUrl = videoUrl,
                                    recordLift = recordLift,
                                    tagIds = selectedTags.toList(),
                                )
                                if (saved) onDismiss()
                            }
                        }
                    },
                    enabled = !model.busy,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    if (model.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (initial == null) "Dodaj ćwiczenie" else "Zapisz zmiany",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Box(Modifier.height(4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagFormSheet(
    model: ExerciseDictionaryViewModel,
    initial: TagRow?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (initial == null) "Nowy tag" else "Edytuj tag",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nazwa tagu") },
                placeholder = { Text("np. plecy") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("Anuluj", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        scope.launch {
                            val saved = if (initial == null) {
                                model.createTag(name) != null
                            } else {
                                model.renameTag(initial.id, name)
                            }
                            if (saved) onDismiss()
                        }
                    },
                    enabled = !model.busy && name.trim().length >= 2,
                    shape = Pill,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text(
                        if (initial == null) "Dodaj tag" else "Zapisz tag",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
