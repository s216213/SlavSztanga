package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.AttendanceHeatmap
import pl.cksslavia.slavsztanga.ui.ChartHeader
import pl.cksslavia.slavsztanga.ui.GradientLineChart
import pl.cksslavia.slavsztanga.ui.HeatmapDay
import pl.cksslavia.slavsztanga.ui.infoColor
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.ui.LocalFeatureFlags
import pl.cksslavia.slavsztanga.ui.MinimalEmptyState
import pl.cksslavia.slavsztanga.ui.SsQuickAction
import pl.cksslavia.slavsztanga.ui.SsQuickActionsBox
import pl.cksslavia.slavsztanga.ui.SsSearchField
import pl.cksslavia.slavsztanga.ui.ssMatchesSearch
import pl.cksslavia.slavsztanga.ui.MinimalSheet
import pl.cksslavia.slavsztanga.ui.StartsSection
import pl.cksslavia.slavsztanga.ui.StatsSection
import pl.cksslavia.slavsztanga.ui.StatusDot
import pl.cksslavia.slavsztanga.ui.WeighStatusChip
import java.time.LocalDate
import java.util.Locale

internal fun androidx.compose.foundation.lazy.LazyListScope.athletesTab(model: TrainerViewModel) {
    item { AthletesContent(model) }
}

@Composable
private fun AthletesContent(model: TrainerViewModel) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AthleteRow?>(null) }
    var reminder by remember { mutableStateOf("") }
    var form by remember { mutableStateOf<AthleteForm?>(null) }
    LaunchedEffect(selected?.userId) {
        form = selected?.let { model.athleteForm(it.userId) }
    }
    val filtered = model.athletes.filter {
        ssMatchesSearch(query, "${it.displayName} ${it.login}")
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Zawodnicy", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
        SsSearchField(query, { query = it }, "Szukaj zawodnika")
        if (filtered.isEmpty()) {
            MinimalEmptyState(
                Icons.Filled.People,
                if (model.athletes.isEmpty()) "Brak zawodników" else "Nic tu nie ma",
                if (model.athletes.isEmpty()) {
                    "Dodaj zawodnika z zakładki Dzień — przycisk Nowy zawodnik."
                } else {
                    "Żaden zawodnik nie pasuje do wyszukiwania."
                },
                if (model.athletes.isEmpty()) null else "Wyczyść wyszukiwanie",
                if (model.athletes.isEmpty()) null else ({ query = "" }),
            )
        }
        filtered.forEach { athlete ->
            val dash = model.dashboard?.athletes?.firstOrNull { it.athleteId == athlete.userId }
            val mark = model.attendance.firstOrNull { it.athleteId == athlete.userId }
            SsQuickActionsBox(
                actions = listOf(
                    SsQuickAction("Otwórz profil") { selected = athlete },
                    SsQuickAction("Oznacz: obecny") { model.mark(athlete.userId, present = true) },
                    SsQuickAction("Oznacz: usprawiedliwiony") {
                        model.mark(athlete.userId, present = false, excused = true)
                    },
                ),
            ) {
            Card(onClick = { selected = if (selected?.userId == athlete.userId) null else athlete }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(athlete.displayName)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(athlete.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            listOfNotNull(
                                athlete.login.takeIf { it.isNotBlank() },
                                athlete.weightCategory?.let { "kat. $it kg" },
                                pl.cksslavia.slavsztanga.util.AthleteGroups.label(athlete.groupNames, athlete.groupName),
                            ).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        // Minimalna karta: tylko kolor statusu i obecność.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (dash != null) {
                                StatusDot(statusColor(dash.status), statusLabel(dash.status))
                            }
                            StatusDot(
                                when {
                                    mark?.present == true -> successColor()
                                    mark?.excused == true -> infoColor()
                                    mark?.present == false -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                when {
                                    mark?.present == true -> "Obecny"
                                    mark?.excused == true -> "Usprawiedliwiony"
                                    mark?.present == false -> "Nieobecny"
                                    else -> "Brak oznaczenia"
                                },
                            )
                            if (athlete.hidden) {
                                StatusDot(warningColor(), "Ukryte")
                            }
                        }
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
            if (selected?.userId == athlete.userId) {
                MinimalSheet(
                    title = athlete.displayName,
                    onDismiss = { selected = null },
                ) {
                    val current = form?.current
                    if (current != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniStat("Rwanie", kg(current.snatch))
                            MiniStat("Podrzut", kg(current.cleanAndJerk))
                            MiniStat("Dwubój", kg(current.total))
                            MiniStat("Sinclair", current.sinclair?.let { "%.1f".format(it) } ?: "—")
                        }
                        Text(
                            "Masa ciała: ${kg(current.bodyWeightKg)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        form?.recentPrs?.takeIf { it.isNotEmpty() }?.let { prs ->
                            Text("Ostatnie rekordy", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            prs.forEach { pr ->
                                Text(
                                    "${liftLabel(pr.lift)} ${kg(pr.weightKg)} · ${pr.achievedOn}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else {
                        Text(
                            "Brak rekordów — forma pojawi się po zalogowaniu treningów.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    val trendPoints = form?.trend.orEmpty().filter { it.sinclair != null }
                    if (trendPoints.size >= 2) {
                        ChartHeader(
                            "Forma i Sinclair (6 mies.)",
                            trendPoints.last().sinclair?.let { "%.1f pkt".format(Locale("pl"), it) },
                        )
                        GradientLineChart(
                            values = trendPoints.map { it.sinclair ?: 0.0 },
                            chartDescription = "Trend Sinclair zawodnika ${athlete.displayName} " +
                                "od ${trendPoints.first().month} do ${trendPoints.last().month}",
                            scaleFromZero = false,
                            heightDp = 140,
                        )
                    }
                    val heatmap = form?.attendance?.heatmap.orEmpty()
                    if (heatmap.isNotEmpty()) {
                        Text("Heatmapa obecności", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        AttendanceHeatmap(
                            marks = heatmap.mapNotNull { mark ->
                                runCatching { LocalDate.parse(mark.date) }.getOrNull()?.let { date ->
                                    date to when {
                                        mark.present && mark.late -> HeatmapDay.LATE
                                        mark.present -> HeatmapDay.PRESENT
                                        mark.excused -> HeatmapDay.EXCUSED
                                        else -> HeatmapDay.ABSENT
                                    }
                                }
                            }.toMap(),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Obecność dziś", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (mark?.auto == true && mark.present == false && mark.excused != true) {
                            Badge("auto", warningColor())
                        }
                    }
                    if (mark?.auto == true && mark.present == false && mark.excused != true) {
                        Text(
                            "Nieobecność oznaczona automatycznie po treningu z harmonogramu — " +
                                "możesz ją zmienić poniżej.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    AttendanceActions(model, athlete.userId)
                    val muted = athlete.userId in model.mutedAthleteIds
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Wycisz powiadomienia", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                when {
                                    !model.mutedLoaded -> "Wczytuję ustawienia powiadomień…"
                                    muted -> "Powiadomienia od tego zawodnika są wyciszone."
                                    else -> "Nie dostaniesz powiadomień od tego zawodnika."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Switch(
                            checked = muted,
                            onCheckedChange = { model.setAthleteMuted(athlete.userId, it) },
                            enabled = model.mutedLoaded && model.mutingAthleteId == null,
                        )
                    }
                    // Ważenie: status masy vs kategoria (flaga weigh_in).
                    if (LocalFeatureFlags.current.weighInReminders) {
                        Text("Ważenie", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        WeighStatusChip(form?.current?.bodyWeightKg, athlete.weightCategory)
                    }
                    StatsSection(athlete.userId, athlete.displayName)
                    StartsSection(athlete.userId, athlete.displayName, canAdd = true)
                    OutlinedTextField(
                        reminder,
                        { reminder = it },
                        label = { Text("Przypomnienie do zawodnika") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        minLines = 2,
                    )
                    Button(
                        onClick = {
                            if (reminder.isNotBlank()) {
                                model.reminder(athlete.userId, reminder.trim())
                                reminder = ""
                            }
                        },
                        enabled = !model.busy && reminder.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = Pill,
                    ) { Text("Wyślij przypomnienie", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

private fun liftLabel(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk" -> "Podrzut"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    "total" -> "Dwubój"
    else -> lift
}

@Composable
internal fun AttendanceActions(model: TrainerViewModel, athleteId: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { model.mark(athleteId, true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Obecny", color = successColor(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(onClick = { model.mark(athleteId, false) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Nieobecny", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        OutlinedButton(onClick = { model.mark(athleteId, false, excused = true) }, enabled = !model.busy, shape = Pill, modifier = Modifier.weight(1f).height(42.dp)) {
            Text("Uspraw.", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Więcej: hub kategorii i osobne strony (ranking/obecność/grupy/…)
// ---------------------------------------------------------------------------
