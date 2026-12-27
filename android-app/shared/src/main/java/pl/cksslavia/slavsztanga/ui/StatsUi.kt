package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.data.AthleteStats
import pl.cksslavia.slavsztanga.data.StatPoint

/**
 * Statystyki premium, ale minimalne: jedna liczba główna (Sinclair),
 * jeden wykres naraz (wybór chipsami), rekordy i porównania jako
 * krótkie wiersze, szczegóły serii w arkuszu modalnym.
 */
@Composable
fun StatsSection(
    athleteId: String?,
    athleteName: String = "",
    model: InsightsViewModel = hiltViewModel(),
) {
    if (!LocalFeatureFlags.current.stats) return
    LaunchedEffect(athleteId) { model.load(athleteId, athleteName) }
    val stats = model.stats
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CollapsibleHeader("stats", "Statystyki") {
        when {
            model.statsLoading && stats == null ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
            model.statsError != null && stats == null -> MinimalEmptyState(
                Icons.Filled.BarChart,
                "Nie udało się wczytać statystyk",
                model.statsError.orEmpty(),
                "Spróbuj ponownie",
            ) { model.refresh() }
            stats == null || stats.isEmpty -> MinimalEmptyState(
                Icons.Filled.BarChart,
                "Brak statystyk",
                "Wykresy pojawią się po pierwszych treningach i startach.",
                "Odśwież",
            ) { model.refresh() }
            else -> StatsContent(stats)
        }
        }
    }
}

private data class SeriesDef(
    val key: String,
    val label: String,
    val points: List<StatPoint>,
    val unit: String,
    val fromZero: Boolean = false,
)

@Composable
private fun StatsContent(stats: AthleteStats) {
    val series = listOf(
        SeriesDef("sinclair", "Sinclair", stats.sinclair, "pkt"),
        SeriesDef("total", "Dwubój", stats.total, "kg"),
        SeriesDef("snatch", "Rwanie", stats.snatch, "kg"),
        SeriesDef("jerk", "Podrzut", stats.cleanAndJerk, "kg"),
        SeriesDef("attendance", "Obecność", stats.attendance, "%", fromZero = true),
        SeriesDef("volume", "Objętość", stats.volume, "kg", fromZero = true),
    ).filter { it.points.isNotEmpty() }
    var selectedKey by remember(series.map { it.key }) {
        mutableStateOf(series.firstOrNull()?.key ?: "")
    }
    var detail by remember { mutableStateOf<SeriesDef?>(null) }
    val selected = series.firstOrNull { it.key == selectedKey } ?: series.firstOrNull()

    // Liczba główna + pasek statusu (streak / obecność).
    PremiumAccentCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "SINCLAIR",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    insightNumber(
                        stats.currentSinclair ?: stats.sinclair.lastOrNull()?.value,
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 36.sp,
                )
                Text(
                    "Dwubój ${insightKg(stats.currentTotal ?: stats.total.lastOrNull()?.value)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                stats.streak?.takeIf { it > 0 }?.let { streak ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Filled.Whatshot,
                            contentDescription = null,
                            tint = warningColor(),
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Seria: $streak", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                stats.attendancePercent?.let { percent ->
                    StatusDot(
                        when {
                            percent >= 80 -> successColor()
                            percent >= 50 -> warningColor()
                            else -> MaterialTheme.colorScheme.error
                        },
                        "Obecność ${insightNumber(percent, 0)}%",
                    )
                }
            }
        }
    }

    if (selected != null) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            series.forEach { def ->
                FilterChip(
                    selected = def.key == selected.key,
                    onClick = { selectedKey = def.key },
                    label = { Text(def.label, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                    shape = Pill,
                    modifier = Modifier.height(48.dp),
                )
            }
        }
        PremiumAccentCard {
            ChartHeader(
                selected.label,
                "${insightNumber(selected.points.last().value)} ${selected.unit}",
            )
            if (selected.points.size >= 2) {
                GradientLineChart(
                    values = selected.points.map { it.value },
                    chartDescription = "Wykres ${selected.label}: od " +
                        "${insightNumber(selected.points.first().value)} do " +
                        "${insightNumber(selected.points.last().value)} ${selected.unit}",
                    scaleFromZero = selected.fromZero,
                    heightDp = 150,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        insightDate(selected.points.first().date),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    deltaLabel(selected)?.let { delta ->
                        Text(
                            delta,
                            color = if (delta.startsWith("+")) {
                                successColor()
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                    }
                    Text(
                        insightDate(selected.points.last().date),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            } else {
                Text(
                    "Jeden punkt danych — wykres pojawi się przy kolejnym pomiarze.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            OutlinedButton(
                onClick = { detail = selected },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Szczegóły serii", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
    }

    if (stats.records.isNotEmpty()) {
        CollapsibleHeader("stats-records", "Rekordy", count = stats.records.size) {
        PremiumAccentCard {
            stats.records.forEach { record ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        liftLabelPl(record.lift),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    Text(
                        insightKg(record.kg) +
                            (record.date?.let { " · ${insightDate(it)}" } ?: ""),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
        }
        }
    }

    if (stats.comparisons.isNotEmpty()) {
        CollapsibleHeader("stats-comparisons", "Porównania", count = stats.comparisons.size) {
        PremiumAccentCard {
            stats.comparisons.forEach { comparison ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        comparisonLabelPl(comparison.label),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    comparison.value?.let {
                        Text(
                            "${insightNumber(it)} ${comparison.unit}".trim(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    comparison.delta?.let { delta ->
                        StatusDot(
                            when {
                                delta > 0 -> successColor()
                                delta < 0 -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            signed(delta, comparison.unit),
                        )
                    }
                }
            }
        }
        }
    }

    detail?.let { def ->
        MinimalSheet(title = def.label, onDismiss = { detail = null }) {
            val points = def.points.asReversed()
            points.forEachIndexed { index, point ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        insightDate(point.date),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    Text(
                        "${insightNumber(point.value)} ${def.unit}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
            Button(
                onClick = { detail = null },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("Zamknij", fontWeight = FontWeight.Bold) }
        }
    }
}

private fun deltaLabel(def: SeriesDef): String? {
    if (def.points.size < 2) return null
    val delta = def.points.last().value - def.points.first().value
    if (delta == 0.0) return "bez zmiany"
    return signed(delta, def.unit)
}

private fun signed(value: Double, unit: String): String {
    val sign = if (value > 0) "+" else ""
    return "$sign${insightNumber(value)} $unit".trim()
}

internal fun liftLabelPl(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk", "jerk" -> "Podrzut"
    "total" -> "Dwubój"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    "sinclair" -> "Sinclair"
    else -> lift.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private fun comparisonLabelPl(label: String): String = when (label) {
    "club_average", "club_avg" -> "Średnia klubu"
    "previous_month" -> "Poprzedni miesiąc"
    "previous_year" -> "Rok temu"
    "personal_best", "pb" -> "Rekord życiowy"
    "team_average" -> "Średnia drużyny"
    else -> label.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
