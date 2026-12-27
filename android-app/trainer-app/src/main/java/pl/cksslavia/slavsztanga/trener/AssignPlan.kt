package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import pl.cksslavia.slavsztanga.data.ApiErrors
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.premiumCardElevation
import pl.cksslavia.slavsztanga.ui.successColor
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanPickerSheet(
    title: String,
    plans: List<PlanRow>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onPick: (PlanRow?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = plans.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true)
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
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Szukaj planu") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "Odpoczynek — bez planu",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            if (selectedId == null) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrane", tint = successColor())
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        CreatorEmpty(
                            "Brak planów",
                            "Żaden aktywny plan nie pasuje do wyszukiwania. Utwórz plan w kreatorze.",
                        )
                    }
                }
                items(filtered, key = { it.id }) { plan ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(plan) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(
                                    "${plan.itemCount} ${exerciseWord(plan.itemCount)}" +
                                        if (plan.kind == "template") " · szablon planu" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                )
                            }
                            if (selectedId == plan.id) {
                                Icon(Icons.Filled.Check, contentDescription = "Wybrany", tint = successColor())
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Przypisywanie planu / szablonu i kopiowanie tygodnia
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignScreen(
    model: PlanCreatorViewModel,
    title: String,
    subtitle: String,
    weekMode: Boolean,
    onBack: () -> Unit,
    onAssign: suspend (LocalDate, List<String>, String?) -> Int,
) {
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(ZoneId.of("Europe/Warsaw"))
    var date by remember {
        mutableStateOf(
            if (weekMode) today.minusDays((today.dayOfWeek.value - 1).toLong()) else today,
        )
    }
    var selectedAthletes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var groupId by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val recipients = if (groupId != null) {
        model.athletes.count { it.groupId == groupId }
    } else {
        selectedAthletes.size
    }
    val ready = recipients > 0

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { CreatorTopBar(title = title, subtitle = subtitle, onBack = onBack) },
        bottomBar = {
            CreatorBottomBar(
                summary = if (ready) {
                    "$recipients ${if (recipients == 1) "zawodnik dostanie" else "zawodników dostanie"} powiadomienie"
                } else {
                    "Wybierz zawodników albo grupę"
                },
                hint = if (weekMode) {
                    "Tydzień od ${polishCreatorDate(date)} (poniedziałek)."
                } else {
                    "Data treningu: ${polishCreatorDate(date)}."
                },
                error = error,
                actionLabel = "Przypisz i powiadom",
                busy = busy,
                enabled = ready,
                onAction = {
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val assigned = onAssign(
                                date,
                                if (groupId == null) selectedAthletes.toList() else emptyList(),
                                groupId,
                            )
                            model.toast(
                                if (assigned > 0) {
                                    "Przypisano — zawodnicy dostali powiadomienie „Nowy plan”."
                                } else {
                                    "Ci zawodnicy mają już ten plan na wybrany termin."
                                },
                            )
                            onBack()
                        } catch (e: Exception) {
                            error = ApiErrors.message(e)
                        } finally {
                            busy = false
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
                    Text(
                        if (weekMode) "Początek tygodnia" else "Data treningu",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    OutlinedButton(
                        onClick = { showPicker = true },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(polishCreatorDate(date), fontWeight = FontWeight.Bold)
                    }
                    if (weekMode) {
                        Text(
                            "Szablon przypisze plany na dni tygodnia od tego poniedziałku. Każdy dzień tworzy osobną kopię planu.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            if (model.groups.isNotEmpty()) {
                item {
                    CreatorCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Grupa", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = groupId == null,
                                onClick = { groupId = null },
                                label = { Text("Wybrani zawodnicy") },
                                shape = Pill,
                                modifier = Modifier.height(48.dp),
                            )
                            model.groups.forEach { group ->
                                FilterChip(
                                    selected = groupId == group.id,
                                    onClick = { groupId = group.id },
                                    label = {
                                        Text(
                                            "${group.name} (${model.athletes.count { it.groupId == group.id }})",
                                            fontWeight = FontWeight.Bold,
                                        )
                                    },
                                    shape = Pill,
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Zawodnicy (${selectedAthletes.size} wybranych)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
            }
            if (model.athletes.isEmpty()) {
                item {
                    CreatorEmpty(
                        "Brak zawodników",
                        "Zawodnicy pojawią się tutaj, gdy będą mieli konta przypisane do Ciebie.",
                    )
                }
            }
            items(model.athletes, key = { it.userId }) { athlete ->
                val checked = athlete.userId in selectedAthletes
                val inGroup = groupId != null && athlete.groupId == groupId
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (checked || inGroup) 2.dp else 1.dp,
                        if (checked || inGroup) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().clickable(enabled = groupId == null) {
                        selectedAthletes = if (checked) {
                            selectedAthletes - athlete.userId
                        } else {
                            selectedAthletes + athlete.userId
                        }
                    },
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked || inGroup,
                            onCheckedChange = if (groupId == null) {
                                {
                                    selectedAthletes = if (checked) {
                                        selectedAthletes - athlete.userId
                                    } else {
                                        selectedAthletes + athlete.userId
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.size(48.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                listOfNotNull(
                                    athlete.weightCategory?.let { "kat. $it kg" },
                                    pl.cksslavia.slavsztanga.util.AthleteGroups.label(athlete.groupNames, athlete.groupName),
                                ).joinToString(" · ").ifBlank { athlete.login },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        if (checked || inGroup) CreatorBadge("Wybrany", successColor())
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showPicker) {
        CreatorDatePicker(
            initial = date,
            onDismiss = { showPicker = false },
            onPick = { picked ->
                date = if (weekMode) {
                    picked.minusDays((picked.dayOfWeek.value - 1).toLong())
                } else {
                    picked
                }
                showPicker = false
            },
        )
    }
}
