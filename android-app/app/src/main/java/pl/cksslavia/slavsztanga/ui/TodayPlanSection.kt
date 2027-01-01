package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime

@Composable
internal fun TodayPlanSection(
    model: TodayViewModel,
    inboxModel: InboxViewModel,
    warsawNow: ZonedDateTime,
    onOpenExercise: (Int) -> Unit,
) {
    // Szybkie logowanie w arkuszu (flaga modals); szczegóły = pełny ekran.
    var quickLog by remember { mutableIntStateOf(-1) }
    val flags = LocalFeatureFlags.current
    if (quickLog >= 0) {
        QuickLogSheet(
            itemIndex = quickLog,
            model = model,
            onDismiss = { quickLog = -1 },
            onOpenDetails = {
                val index = quickLog
                quickLog = -1
                onOpenExercise(index)
            },
        )
    }
    when (val state = model.state) {
        TodayState.Loading -> {
            SkeletonBlock(140.dp)
            SkeletonBlock(88.dp)
            SkeletonBlock(64.dp)
        }
        is TodayState.Empty -> Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            shadowElevation = premiumCardElevation(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Jedna karta stanu dnia: brak planu dziś + co z jutrem,
            // bez powtarzania tego samego w osobnej sekcji „Jutro".
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(
                            Icons.Filled.FitnessCenter, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(14.dp).size(30.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Brak zajęć dziś", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                        Text(
                            when {
                                state.text.isNotBlank() && state.text != "Brak zajęć" -> state.text
                                warsawNow.hour < 18 ->
                                    "Dzień regeneracji. Plan na jutro zobaczysz dziś o 18:00."
                                model.tomorrow != null ->
                                    "Dzień regeneracji. Jutro czeka: ${model.tomorrow?.planName}."
                                else -> "Dzień regeneracji. Jutro też nie ma zaplanowanego treningu."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
                if (warsawNow.hour >= 18 && model.tomorrow != null) {
                    val next = model.tomorrow!!
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("JUTRO", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Text(next.planName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            SessionBadge(next)
                            Text(
                                next.items.take(4).joinToString(" · ") { it.exerciseName } +
                                    if (next.items.size > 4) " +${next.items.size - 4}" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                inboxModel.info?.let {
                    Text(it, color = successColor(), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
                // Pusty stan z jedną akcją; odświeżenie jest w pasku górnym.
                Button(
                    onClick = { inboxModel.requestPlan() },
                    enabled = !inboxModel.busy,
                    shape = Pill,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Poproś o plan", fontWeight = FontWeight.Bold) }
            }
        }
        is TodayState.Ready -> {
            val total = model.drafts.size
            val doneCount = model.drafts.count { it.item.itemId in model.logged }
            // Karta aktywnego planu/programu: postęp i szybki start
            // pierwszego niezrobionego ćwiczenia (plan nadal pierwszy).
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = premiumCardBorder(),
                shadowElevation = premiumCardElevation(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (model.myProgram != null) {
                            "PLAN DŁUGOTERMINOWY · TRENING JEDNODNIOWY NA DZIŚ"
                        } else {
                            "TRENING JEDNODNIOWY NA DZIŚ"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        model.myProgram?.name ?: state.session.planName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        buildString {
                            model.myProgram?.let { program ->
                                append("Tydzień ${program.currentWeek} z ${program.weeks} · ")
                            }
                            append(
                                pl.cksslavia.slavsztanga.util.Sessions.badge(
                                    state.session.locationType,
                                    state.session.locationName,
                                    state.session.startsAtTime,
                                ),
                            )
                            append(" · ")
                            append(pl.cksslavia.slavsztanga.util.Sessions.sessionTypeLabel(state.session.sessionType))
                        },
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                    )
                    val activeProgress by animateFloatAsState(
                        targetValue = if (total == 0) 0f else doneCount.toFloat() / total.toFloat(),
                        animationSpec = tween(600, easing = FastOutSlowInEasing),
                        label = "activePlanProgress",
                    )
                    LinearProgressIndicator(
                        progress = { activeProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    if (model.streak > 0) {
                        StatusDot(
                            warningColor(),
                            "Seria: ${streakTrainingsLabel(model.streak)}",
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "$doneCount/$total",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                "ukończone ćwiczenia",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${(total - doneCount).coerceAtLeast(0)}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                "pozostało",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        model.myProgram?.let { program ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${program.currentWeek}/${program.weeks}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    "tydzień programu",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    Text(
                        when {
                            total > 0 && doneCount == total ->
                                "Trening zalogowany w całości — dobra robota!" +
                                    if (model.streak > 0) " Seria: ${streakTrainingsLabel(model.streak)}." else ""
                            doneCount > 0 ->
                                "Zostało ${total - doneCount} z $total ćwiczeń — dokończ raportowanie, trener widzi postęp na żywo."
                            model.streak > 0 ->
                                "Seria ${streakTrainingsLabel(model.streak)} — zaloguj dzisiejszy, żeby ją podtrzymać."
                            else ->
                                "Zaloguj serie po treningu — to buduje Twoją serię, rekordy i osiągnięcia."
                        },
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Button(
                        onClick = {
                            val firstOpen = model.drafts.indexOfFirst {
                                it.item.itemId !in model.logged
                            }
                            onOpenExercise(if (firstOpen >= 0) firstOpen else 0)
                        },
                        enabled = total > 0,
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(
                            if (doneCount == 0) " Trenuj" else " Kontynuuj trening",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                        )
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (model.todaySessions.size > 1) {
                        Text(
                            "Sesje na dziś (${model.todaySessions.size}) — wybierz wykonywaną",
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        model.todaySessions.forEach { row ->
                            val active = row.assignmentId == state.session.assignmentId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { model.selectSession(row.assignmentId) },
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(row.planName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    SessionBadge(row)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Ćwiczenia", fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
                        StatusBadge(
                            if (total > 0 && doneCount == total) "Ukończony" else "$doneCount/$total zalogowane",
                            if (total > 0 && doneCount == total) successColor() else MaterialTheme.colorScheme.primary,
                        )
                    }
                    SessionBadge(state.session)
                    // Jeden pasek postępu jest w karcie hero powyżej.
                    if (state.session.planNotes.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Notatka do planu", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                Text(state.session.planNotes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    }
                    val hasWarmup = model.drafts.any { it.item.section == "warmup" }
                    model.drafts.forEachIndexed { itemIndex, draft ->
                        if (hasWarmup) {
                            val section = draft.item.section
                            val previousSection = model.drafts.getOrNull(itemIndex - 1)?.item?.section
                            if (itemIndex == 0 || section != previousSection) {
                                Text(
                                    if (section == "warmup") "ROZGRZEWKA" else "TRENING GŁÓWNY",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (itemIndex > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        val item = draft.item
                        val done = item.itemId in model.logged
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (flags.modals && flags.newLook) {
                                    quickLog = itemIndex
                                } else {
                                    onOpenExercise(itemIndex)
                                }
                            }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (done) successColor() else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (done) onSuccessColor() else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (done) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Zalogowano", modifier = Modifier.size(20.dp))
                                    } else {
                                        Text("${itemIndex + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    }
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.exerciseName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    InfoChip("${item.sets} × ${item.reps}")
                                    InfoChip(
                                        when {
                                            item.setLoads.isNotEmpty() ->
                                                item.setLoads.withIndex().joinToString(" / ") { (i, v) ->
                                                    if (item.setLoadTypes.getOrNull(i) == "percent") "${v.toInt()}%" + (item.setResolvedKg.getOrNull(i)?.let { " = ${kgText(it)}" } ?: "")
                                                    else kgText(v)
                                                }
                                            item.loadType == "percent" && item.resolvedKg != null ->
                                                "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"} = ${kgText(item.resolvedKg)}"
                                            item.loadType == "percent" ->
                                                "${item.loadValue.toInt()}% ${item.sourceName ?: "1RM"}"
                                            else -> kgText(item.loadValue)
                                        },
                                        emphasized = true,
                                    )
                                }
                                if (item.loadType == "percent" && item.resolvedKg == null) {
                                    Text(
                                        "Brak rekordu źródłowego — wpisz ciężar ręcznie przy logowaniu.",
                                        color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                    )
                                }
                                if (item.notes.isNotBlank()) {
                                    Text(item.notes, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = { onOpenExercise(itemIndex) },
                                shape = Pill,
                                modifier = Modifier.height(48.dp),
                                border = BorderStroke(1.dp, if (done) successColor() else MaterialTheme.colorScheme.outline),
                            ) {
                                Text(
                                    if (done) "Zalogowano" else "Loguj",
                                    color = if (done) successColor() else MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
            PrCandidates(model)
        }
    }
}
