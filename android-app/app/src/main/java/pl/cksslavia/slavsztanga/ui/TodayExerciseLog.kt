package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pl.cksslavia.slavsztanga.ui.LocalFeatureFlags
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseLog(
    index: Int,
    model: TodayViewModel,
    onBack: () -> Unit,
    onOpenExercise: (Int) -> Unit = {},
) {
    val draft = model.drafts.getOrNull(index) ?: return
    val item = draft.item
    val context = LocalContext.current
    var restLeft by remember(item.itemId) { mutableIntStateOf(0) }
    var restRunning by remember(item.itemId) { mutableStateOf(false) }
    var expandedNotes by remember(item.itemId) { mutableStateOf<Set<Int>>(emptySet()) }
    // Tryb skupienia: jedna seria na ekranie, chipsy przełączają serię.
    var currentSet by remember(item.itemId) { mutableIntStateOf(0) }
    var restFinished by remember(item.itemId) { mutableStateOf(false) }
    val saveState = model.saveStates[item.itemId] ?: ItemSaveState.IDLE
    val restBackground = LocalFeatureFlags.current.isEnabled("rest_timer_background")
    LaunchedEffect(item.itemId) {
        if (!restBackground) return@LaunchedEffect
        val restored = RestTimerStore.remainingSeconds(context, item.itemId)
        if (restored > 0) {
            restLeft = restored
            restRunning = true
            restFinished = false
        }
    }
    LaunchedEffect(restRunning) {
        if (restRunning && restBackground && restLeft > 0) {
            RestTimerStore.start(context, item.itemId, restLeft)
        }
    }
    LaunchedEffect(restRunning, restLeft) {
        if (!restRunning || restLeft <= 0) return@LaunchedEffect
        delay(1000)
        val next = if (restBackground) RestTimerStore.remainingSeconds(context, item.itemId) else restLeft - 1
        restLeft = next
        if (next == 0) {
            restRunning = false
            restFinished = true
            if (restBackground) RestTimerStore.clear(context)
            signalRest(context)
        } else if (restBackground) {
            RestTimerStore.notify(context, next)
        }
    }
    // Po zapisaniu ćwiczenia automatycznie proponujemy/startujemy przerwę.
    LaunchedEffect(saveState) {
        if ((saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE) &&
            item.restSeconds > 0 && restLeft == 0
        ) {
            restLeft = item.restSeconds
            restFinished = false
            restRunning = true
        }
    }
    val targetKg = item.resolvedKg
        ?: draft.sets.firstOrNull()?.let { parseKg(it.weightText) }
        ?: if (item.loadType == "kg") item.loadValue else null
    val completedSets = draft.sets.count { it.outcome == SetOutcome.SUCCESS }
    val tonnage = draft.sets.filter { it.outcome != SetOutcome.SKIPPED }.sumOf { set ->
        (set.repsText.toIntOrNull() ?: 0) * (parseKg(set.weightText) ?: 0.0)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Nagłówek ćwiczenia
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.exerciseName, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text(loadLine(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
            StatusBadge(
                "$completedSets/${draft.sets.size} udanych",
                if (completedSets == draft.sets.size && draft.sets.isNotEmpty()) successColor() else MaterialTheme.colorScheme.primary,
            )
        }
        // Nawigacja trybu skupienia: poprzednie / następne ćwiczenie.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { onOpenExercise(index - 1) },
                enabled = index > 0,
                shape = Pill,
                modifier = Modifier.height(44.dp),
            ) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Poprzednie", fontWeight = FontWeight.Medium)
            }
            Text(
                "${index + 1}/${model.drafts.size}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { onOpenExercise(index + 1) },
                enabled = index < model.drafts.size - 1,
                shape = Pill,
                modifier = Modifier.height(44.dp),
            ) {
                Text("Następne ćwiczenie", fontWeight = FontWeight.Medium)
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        if (item.notes.isNotBlank()) {
            Text(item.notes, fontWeight = FontWeight.Medium, fontSize = 16.sp)
        }
        OutlinedButton(
            onClick = { model.skipExercise(index) },
            shape = Pill,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text("Pomiń całe ćwiczenie", fontWeight = FontWeight.Bold)
        }
        item.previous?.let { previous ->
            Text(
                "Poprzedni wynik: ${kgText(previous.weightKg)} × ${previous.reps}" +
                    (previous.rir?.let { " @RIR ${formatKgInput(it)}" } ?: "") +
                    " · ${polishDate(previous.date)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        // Celebracja rekordu od razu po zapisie, na górze trybu skupienia.
        PrCandidates(model)
        val setsProgress by animateFloatAsState(
            targetValue = if (draft.sets.isEmpty()) 0f else completedSets.toFloat() / draft.sets.size.toFloat(),
            animationSpec = tween(500, easing = FastOutSlowInEasing),
            label = "setsProgress",
        )
        LinearProgressIndicator(
            progress = { setsProgress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
            color = successColor(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        // Cel i talerze
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            shadowElevation = glassCardElevation(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoChip("${item.sets} serie × ${item.reps} powt.")
                    InfoChip(
                        when {
                            item.setLoads.isNotEmpty() ->
                                                item.setLoads.withIndex().joinToString(" / ") { (i, v) ->
                                                    if (item.setLoadTypes.getOrNull(i) == "percent") "${v.toInt()}%" + (item.setResolvedKg.getOrNull(i)?.let { " = ${kgText(it)}" } ?: "")
                                                    else kgText(v)
                                                }
                                            item.loadType == "percent" && item.resolvedKg != null ->
                                "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"} = ${kgText(item.resolvedKg)}"
                            item.loadType == "percent" -> "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"}"
                            else -> kgText(item.loadValue)
                        },
                        emphasized = true,
                    )
                    if (item.restSeconds > 0) InfoChip("przerwa ${item.restSeconds}s")
                }
                BarbellPlates(targetKg)
                if (item.notes.isNotBlank()) {
                    Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
            }
        }
        if (item.loadType == "percent" && item.resolvedKg == null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Schedule, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Brak rekordu źródłowego", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Procentu nie da się przeliczyć na kg. Wpisz ciężar ręcznie w seriach poniżej — użyj przycisków −/+ 2,5 kg.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        // Chipsy serii: ✓ udana, numer bieżącej, reszta do zrobienia.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            draft.sets.forEachIndexed { setIndex, set ->
                val selected = setIndex == currentSet.coerceIn(0, (draft.sets.size - 1).coerceAtLeast(0))
                Surface(
                    shape = CircleShape,
                    color = when {
                        set.outcome == SetOutcome.SUCCESS && setIndex != currentSet -> successColor()
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when {
                        set.outcome == SetOutcome.SUCCESS && setIndex != currentSet -> onSuccessColor()
                        selected -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(44.dp).clickable { currentSet = setIndex },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (set.outcome == SetOutcome.SUCCESS && setIndex != currentSet) {
                            Icon(Icons.Filled.Check, contentDescription = "Seria ${setIndex + 1} udana", modifier = Modifier.size(20.dp))
                        } else {
                            Text("${setIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { model.addSet(index) }, shape = Pill, modifier = Modifier.height(44.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Seria", fontWeight = FontWeight.Medium)
            }
        }
        ExerciseSetCard(
            index, model, item, draft, targetKg, currentSet, expandedNotes,
            onCurrentSetChange = { currentSet = it },
            onExpandedNotesChange = { expandedNotes = it },
            onStartRest = {
                restLeft = item.restSeconds
                restFinished = false
                restRunning = true
            },
        )
        ExerciseRestTimer(
            index, model, item, draft, currentSet, restLeft, restRunning, restFinished,
            onCurrentSetChange = { currentSet = it },
            onRestLeftChange = { restLeft = it },
            onRestRunningChange = { restRunning = it },
            onRestFinishedChange = { restFinished = it },
            onOpenExercise = onOpenExercise,
        )
        // Podsumowanie + zapis
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("$completedSets/${draft.sets.size}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("zaliczone serie", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(kgText(tonnage), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("tonaż ćwiczenia", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        when (saveState) {
                            ItemSaveState.SAVED -> "Zapisano"
                            ItemSaveState.SAVED_OFFLINE -> "Offline"
                            ItemSaveState.SAVING -> "Zapisuję…"
                            ItemSaveState.ERROR -> "Błąd"
                            ItemSaveState.IDLE -> "Niezapisane"
                        },
                        fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                        color = when (saveState) {
                            ItemSaveState.SAVED -> successColor()
                            ItemSaveState.ERROR -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                    Text("stan zapisu", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
        val saving = saveState == ItemSaveState.SAVING
        val saved = saveState == ItemSaveState.SAVED || saveState == ItemSaveState.SAVED_OFFLINE
        Button(
            onClick = { model.saveItem(index) },
            enabled = !saving && !saved,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = Pill,
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Text(" Zapisywanie…", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            } else {
                Text(
                    when (saveState) {
                        ItemSaveState.SAVED -> "Zapisano"
                        ItemSaveState.SAVED_OFFLINE -> "Zapisano offline"
                        ItemSaveState.ERROR -> "Zapisz ponownie"
                        else -> "Zapisz wykonanie"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        val saveMessage = model.saveMessages[item.itemId]
        AnimatedVisibility(
            visible = saveMessage != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(150)),
        ) {
            Text(
                saveMessage.orEmpty(),
                color = when (saveState) {
                    ItemSaveState.ERROR -> MaterialTheme.colorScheme.error
                    ItemSaveState.SAVED -> successColor()
                    else -> MaterialTheme.colorScheme.primary
                },
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            )
        }
        if (saved) {
            Text(
                "Żeby zmienić dane, edytuj serie powyżej — przycisk zapisu znów się włączy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Button(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(" Zakończ ćwiczenie", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            OutlinedButton(onClick = onBack, shape = Pill, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                Text("Wróć do planu", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
