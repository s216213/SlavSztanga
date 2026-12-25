package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import java.util.Locale

@Composable
internal fun PlanAthletePreview(
    name: String,
    notes: String,
    items: List<DraftItem>,
    athletes: List<AthleteRow>,
    selectedAthlete: AthleteRow?,
    records: Map<String, Double>,
    onSelectAthlete: (AthleteRow?) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item {
            CreatorHero(
                title = name.ifBlank { "Plan bez nazwy" },
                body = notes.ifBlank { "Podgląd planu tak, jak zobaczy go zawodnik w aplikacji." },
                actionLabel = "Podgląd zawodnika",
                onAction = {},
            )
        }
        item {
            AthleteKgSelector(athletes = athletes, selected = selectedAthlete, onSelect = onSelectAthlete)
        }
        if (items.isEmpty()) {
            item {
                CreatorEmpty(
                    "Brak ćwiczeń",
                    "Dodaj ćwiczenia w edytorze, aby zobaczyć podgląd treningu zawodnika.",
                )
            }
        }
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            val resolved = PlanEditorLogic.resolvedKg(item, records)
            CreatorCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.exerciseName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "${item.sets}×${item.reps} · ${PlanEditorLogic.loadLabel(item)}" +
                                if ((item.restSeconds.toIntOrNull() ?: 0) > 0) {
                                    " · przerwa ${item.restSeconds}s"
                                } else {
                                    ""
                                },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        if (item.notes.isNotBlank()) {
                            Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                    AnimatedKgText(kg = resolved, fallback = "— kg")
                }
                if (resolved != null) BarbellPlates(targetKg = resolved)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ---------------------------------------------------------------------------
// Szablon tygodnia
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeekTemplateEditorScreen(
    model: PlanCreatorViewModel,
    templateId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onNewPlan: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val existing = model.templates.firstOrNull { it.id == templateId }
    var name by remember(templateId) { mutableStateOf(existing?.name ?: "") }
    var days by remember(templateId) {
        mutableStateOf(existing?.days?.associate { it.weekday to it.planId } ?: emptyMap())
    }
    var pickerDay by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val activePlans = model.plans.filter { !it.archived }
    val error = PlanEditorLogic.validateWeekTemplate(name, days)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CreatorTopBar(
                title = if (templateId == null) "Nowy szablon tygodnia" else "Edytuj szablon tygodnia",
                subtitle = "Plany na 1–7 dni tygodnia",
                onBack = onBack,
            )
        },
        bottomBar = {
            CreatorBottomBar(
                summary = "${days.size} ${if (days.size == 1) "dzień" else "dni"} w szablonie",
                hint = error ?: "Gotowy do zapisania i przypisania zawodnikom.",
                error = saveError,
                actionLabel = if (saveError != null) "Zapisz ponownie" else "Zapisz szablon",
                busy = saving,
                onAction = {
                    if (error != null) {
                        model.toast(error)
                        return@CreatorBottomBar
                    }
                    scope.launch {
                        saving = true
                        saveError = null
                        try {
                            model.saveTemplate(templateId, name, days)
                            model.toast("Szablon „${name.trim()}” zapisany.")
                            onSaved()
                        } catch (e: Exception) {
                            saveError = ApiErrors.message(e)
                        } finally {
                            saving = false
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                CreatorCard {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nazwa szablonu") },
                        placeholder = { Text("np. Tydzień A — budowanie") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Wybierz plan na każdy dzień treningowy. Dni bez planu zostaw jako odpoczynek.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
            if (activePlans.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Najpierw utwórz plan",
                        "Szablon tygodnia składa się z planów dnia. Utwórz plan w kreatorze, a potem ułóż z niego tydzień.",
                        "Nowy plan",
                    ) { onNewPlan() }
                }
            }
            items((1..7).toList(), key = { it }) { weekday ->
                val planId = days[weekday]
                val plan = activePlans.firstOrNull { it.id == planId }
                    ?: model.plans.firstOrNull { it.id == planId }
                CreatorCard(onClick = { pickerDay = weekday }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (plan != null) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                PlanEditorLogic.weekDayNames[weekday - 1].take(2),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (plan != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                PlanEditorLogic.weekDayNames[weekday - 1],
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            Text(
                                plan?.let { "${it.name} · ${it.itemCount} ${exerciseWord(it.itemCount)}" }
                                    ?: "Odpoczynek — tapnij, aby wybrać plan",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (plan != null) {
                            IconButton(
                                onClick = { days = days - weekday },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Usuń plan z dnia",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = "Wybierz plan",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    pickerDay?.let { weekday ->
        PlanPickerSheet(
            title = "Plan na ${PlanEditorLogic.weekDayNames[weekday - 1].lowercase(Locale("pl"))}",
            plans = activePlans,
            selectedId = days[weekday],
            onDismiss = { pickerDay = null },
            onPick = { plan ->
                days = if (plan == null) days - weekday else days + (weekday to plan.id)
                pickerDay = null
            },
        )
    }
}
