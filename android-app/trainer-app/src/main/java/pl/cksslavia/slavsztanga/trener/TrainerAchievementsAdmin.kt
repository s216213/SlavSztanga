package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.MinimalSheet
import pl.cksslavia.slavsztanga.ui.Pill
import javax.inject.Inject

data class AchievementDefRow(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    val rule: JsonObject? = null,
    val active: Boolean = true,
    val archived: Boolean = false,
    @SerializedName("sort_order") val sortOrder: Int = 0,
)

data class AchievementDefsOut(val achievements: List<AchievementDefRow> = emptyList())

internal val achievementCategories = listOf(
    "rekordy" to "Rekordy",
    "regularnosc" to "Regularność",
    "sinclair" to "Sinclair",
    "poczatek" to "Pierwsze kroki",
)

internal val achievementKinds = listOf(
    "snatch_kg" to "Rwanie, kg",
    "clean_and_jerk_kg" to "Podrzut, kg",
    "total_kg" to "Dwubój, kg",
    "sinclair" to "Sinclair, punkty",
    "streak" to "Seria obecności",
    "sessions" to "Liczba treningów",
    "first_session" to "Pierwszy trening",
    "first_record" to "Pierwszy rekord",
    "full_week" to "Pełny tydzień obecności",
)

private val bareKinds = setOf("first_session", "first_record", "full_week")

internal fun achievementRuleLabel(row: AchievementDefRow): String {
    val kind = row.rule?.get("type")?.asString ?: return row.category
    val label = achievementKinds.firstOrNull { it.first == kind }?.second ?: kind
    val amount = listOf("threshold", "count", "points")
        .firstNotNullOfOrNull { key -> row.rule?.get(key)?.takeIf { it.isJsonPrimitive }?.asDouble }
    return if (amount == null) label else "$label: ${amount.toString().replace('.', ',')}"
}

/** Zarządzanie odznakami przez trenera: edycja, archiwum, trwałe usunięcie. */
@HiltViewModel
class AchievementsAdminViewModel @Inject constructor(
    private val api: TrainerApi,
) : ViewModel() {
    var rows by mutableStateOf<List<AchievementDefRow>>(emptyList())
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var messageIsError by mutableStateOf(false)

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            try {
                rows = api.achievementDefs(includeArchived = true).achievements
            } catch (e: Exception) {
                show(ApiErrors.message(e, "Nie udało się wczytać osiągnięć."), error = true)
            } finally {
                loading = false
            }
        }
    }

    private fun show(text: String, error: Boolean = false) {
        message = text
        messageIsError = error
    }

    private fun run(okText: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
                rows = api.achievementDefs(includeArchived = true).achievements
                show(okText)
            } catch (e: Exception) {
                show(ApiErrors.message(e, "Nie udało się zapisać."), error = true)
            } finally {
                busy = false
            }
        }
    }

    fun save(id: String?, name: String, description: String, category: String, kind: String, threshold: String, onDone: () -> Unit) {
        val amount = threshold.trim().replace(',', '.').toDoubleOrNull()
        if (kind !in bareKinds && (amount == null || amount <= 0)) {
            show("Podaj próg większy od zera.", error = true)
            return
        }
        val rule = JsonObject().apply {
            addProperty("type", kind)
            when (kind) {
                in bareKinds -> Unit
                "streak", "sessions" -> addProperty("count", amount)
                "sinclair" -> addProperty("points", amount)
                else -> addProperty("threshold", amount)
            }
        }
        val body = JsonObject().apply {
            addProperty("name", name.trim())
            addProperty("description", description.trim())
            addProperty("category", category)
            add("rule", rule)
            addProperty("active", true)
        }
        run(if (id == null) "Dodano osiągnięcie" else "Zapisano osiągnięcie") {
            if (id == null) api.createAchievement(body) else api.patchAchievement(id, body)
            onDone()
        }
    }

    fun toggle(row: AchievementDefRow) = run(if (row.active) "Wyłączono osiągnięcie" else "Włączono osiągnięcie") {
        api.patchAchievement(row.id, JsonObject().apply { addProperty("active", !row.active) })
    }

    fun archive(row: AchievementDefRow) = run("Zarchiwizowano osiągnięcie") { api.archiveAchievement(row.id) }
    fun restore(row: AchievementDefRow) = run("Przywrócono osiągnięcie") { api.restoreAchievement(row.id) }
    fun deletePermanent(row: AchievementDefRow) = run("Usunięto na stałe") { api.deleteAchievementPermanent(row.id) }
}

/** Sekcja zarządzania odznakami w apce trenera (minimalizm: lista + arkusze). */
@Composable
internal fun AchievementsAdminSection(
    model: AchievementsAdminViewModel = hiltViewModel(),
) {
    var archivedTab by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AchievementDefRow?>(null) }
    var formOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AchievementDefRow?>(null) }
    LaunchedEffect(Unit) { model.refresh() }
    val visible = model.rows.filter { it.archived == archivedTab }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !archivedTab,
                onClick = { archivedTab = false },
                label = { Text("Aktywne (${model.rows.count { !it.archived }})", fontWeight = FontWeight.Bold) },
                shape = Pill,
            )
            FilterChip(
                selected = archivedTab,
                onClick = { archivedTab = true },
                label = { Text("Archiwum (${model.rows.count { it.archived }})", fontWeight = FontWeight.Bold) },
                shape = Pill,
            )
        }
        Button(
            onClick = { editing = null; formOpen = true },
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("  Nowe osiągnięcie", fontWeight = FontWeight.Bold)
        }
        model.message?.let {
            Text(
                it,
                color = if (model.messageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
            )
        }
        if (!model.loading && visible.isEmpty()) {
            Text(
                if (archivedTab) "Archiwum jest puste." else "Brak aktywnych osiągnięć.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        }
        visible.forEach { row ->
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = if (row.active && !row.archived) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${row.category} · ${achievementRuleLabel(row)}" +
                                when {
                                    row.archived -> " · archiwum"
                                    !row.active -> " · wyłączone"
                                    else -> ""
                                },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        if (row.description.isNotBlank()) {
                            Text(row.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (row.archived) {
                        OutlinedButton(onClick = { model.restore(row) }, shape = Pill) { Text("Przywróć") }
                        OutlinedButton(onClick = { confirmDelete = row }, shape = Pill) {
                            Text("Usuń na stałe", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        OutlinedButton(onClick = { editing = row; formOpen = true }, shape = Pill) { Text("Edytuj") }
                        OutlinedButton(onClick = { model.toggle(row) }, shape = Pill) {
                            Text(if (row.active) "Wyłącz" else "Włącz")
                        }
                        OutlinedButton(onClick = { model.archive(row) }, shape = Pill) { Text("Archiwizuj") }
                    }
                }
            }
        }
    }

    if (formOpen) {
        AchievementFormSheet(
            row = editing,
            busy = model.busy,
            onDismiss = { formOpen = false; editing = null },
            onSave = { name, description, category, kind, threshold ->
                model.save(editing?.id, name, description, category, kind, threshold) {
                    formOpen = false
                    editing = null
                }
            },
        )
    }
    confirmDelete?.let { row ->
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            onDismissRequest = { confirmDelete = null },
            title = { Text("Usunąć na stałe?") },
            text = { Text("„${row.name}” zniknie razem ze zdobytymi odznakami zawodników. Tej operacji nie da się cofnąć.") },
            confirmButton = {
                TextButton(onClick = { model.deletePermanent(row); confirmDelete = null }) {
                    Text("Usuń na stałe", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun AchievementFormSheet(
    row: AchievementDefRow?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit,
) {
    var name by remember(row?.id) { mutableStateOf(row?.name ?: "") }
    var description by remember(row?.id) { mutableStateOf(row?.description ?: "") }
    var category by remember(row?.id) { mutableStateOf(row?.category ?: "rekordy") }
    var kind by remember(row?.id) {
        mutableStateOf(row?.rule?.get("type")?.asString ?: "snatch_kg")
    }
    var threshold by remember(row?.id) {
        mutableStateOf(
            listOf("threshold", "count", "points")
                .firstNotNullOfOrNull { key -> row?.rule?.get(key)?.takeIf { it.isJsonPrimitive }?.asDouble }
                ?.toString()?.replace('.', ',') ?: "80",
        )
    }
    MinimalSheet(
        title = if (row == null) "Nowe osiągnięcie" else "Edytuj osiągnięcie",
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(name, { name = it }, label = { Text("Nazwa") }, singleLine = true,
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { description = it }, label = { Text("Opis") },
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        Text("Kategoria", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            achievementCategories.forEach { (value, label) ->
                FilterChip(selected = category == value, onClick = { category = value },
                    label = { Text(label) }, shape = Pill)
            }
        }
        Text("Warunek", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            achievementKinds.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (value, label) ->
                        FilterChip(selected = kind == value, onClick = { kind = value },
                            label = { Text(label, fontSize = 12.sp) }, shape = Pill)
                    }
                }
            }
        }
        if (kind !in bareKinds) {
            OutlinedTextField(
                threshold, { threshold = it },
                label = { Text("Próg") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = { onSave(name, description, category, kind, threshold) },
            enabled = !busy && name.trim().length >= 2,
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(if (row == null) "Dodaj" else "Zapisz", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = onDismiss, shape = Pill, modifier = Modifier.fillMaxWidth()) {
            Text("Anuluj")
        }
    }
}
