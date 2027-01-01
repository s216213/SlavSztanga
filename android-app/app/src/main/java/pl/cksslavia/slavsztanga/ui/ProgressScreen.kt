package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.util.totalTrend
import pl.cksslavia.slavsztanga.util.weeklyLoad
import java.time.LocalDate

@Composable
fun ProgressScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadProgress() }
    val weeks = remember(model.volumes) {
        weeklyLoad(model.volumes.map { it.date to it.volumeKg })
    }
    val trend = remember(model.progressRecords) {
        totalTrend(model.progressRecords.map { Triple(it.lift, it.date, it.kg) })
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = nestedAboveBottomBarInsets(), topBar = { SubBar("Postępy", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (model.loading && model.volumes.isEmpty() && model.progressRecords.isEmpty()) {
                SkeletonBlock(200.dp)
                SkeletonBlock(200.dp)
                SkeletonBlock(120.dp)
            } else {
                model.loadError?.let { error ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.Button(
                            onClick = { model.loadProgress() },
                            shape = Pill,
                            modifier = Modifier.height(48.dp),
                        ) { Text("Spróbuj ponownie") }
                    }
                }
                CollapsibleHeader("progress-week-load", "Obciążenie tygodnia") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (weeks.isEmpty()) {
                            Text(
                                "Brak danych. Zapisz trening, żeby zobaczyć obciążenie tygodnia.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            WeeklyBars(weeks)
                            Text(
                                "Suma objętości (powtórzenia × kg) z ostatnich tygodni z treningami; data = poniedziałek tygodnia.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                }
                CollapsibleHeader("progress-total-trend", "Trend dwuboju") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (trend.size < 2) {
                            Text(
                                "Trend pojawi się, gdy historia rekordów będzie miała co najmniej dwa punkty dwuboju (rwanie + podrzut).",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            trend.lastOrNull()?.let { point ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Aktualnie", fontWeight = FontWeight.Medium)
                                    AnimatedKgText(point.totalKg, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Aktualnie", fontWeight = FontWeight.Medium)
                                AnimatedKgText(
                                    trend.last().totalKg,
                                    fontSize = 20.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            GradientLineChart(
                                values = trend.map { it.totalKg },
                                chartDescription = "Trend dwuboju od ${kgText(trend.first().totalKg)} " +
                                    "(${shortDate(trend.first().date)}) do ${kgText(trend.last().totalKg)} " +
                                    "(${shortDate(trend.last().date)})",
                                scaleFromZero = false,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${shortDate(trend.first().date)} · ${kgText(trend.first().totalKg)}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "${shortDate(trend.last().date)} · ${kgText(trend.last().totalKg)}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                }
                CollapsibleHeader("progress-sinclair", "Forma i Sinclair") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sinclairPoints = model.sinclairHistory.filter { it.sinclair != null }
                        if (sinclairPoints.size < 2) {
                            Text(
                                "Wykres Sinclair pojawi się, gdy historia rekordów dwuboju będzie miała co najmniej dwa punkty i zapisaną masę ciała.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            sinclairPoints.lastOrNull()?.sinclair?.let { value ->
                                ChartHeader("Sinclair", decimalText(value, 1))
                            }
                        } else {
                            ChartHeader("Sinclair", decimalText(sinclairPoints.last().sinclair, 1))
                            GradientLineChart(
                                values = sinclairPoints.map { it.sinclair ?: 0.0 },
                                chartDescription = "Historia wyniku Sinclair od ${decimalText(sinclairPoints.first().sinclair, 1)} " +
                                    "do ${decimalText(sinclairPoints.last().sinclair, 1)}",
                                scaleFromZero = false,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${sinclairPoints.first().date} · ${decimalText(sinclairPoints.first().sinclair, 1)} pkt",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "${sinclairPoints.last().date} · ${decimalText(sinclairPoints.last().sinclair, 1)} pkt",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                }
                CollapsibleHeader("progress-attendance-heatmap", "Mapa obecności") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.progressAttendance.isEmpty()) {
                            Text(
                                "Brak oznaczeń obecności — heatmapa pojawi się, gdy trener oznaczy pierwsze treningi.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            AttendanceHeatmap(
                                marks = model.progressAttendance.mapNotNull { mark ->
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
                    }
                }
                }
                CollapsibleHeader("progress-volume", "Objętość treningów") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.volumes.isEmpty()) {
                            Text(
                                "Brak danych. Zapisz trening, żeby zobaczyć wykres.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            GradientLineChart(
                                values = model.volumes.map { it.volumeKg },
                                chartDescription = "Objętość ostatnich treningów, " +
                                    "ostatnia ${volumeLabel(model.volumes.last().volumeKg)}",
                                scaleFromZero = true,
                            )
                            model.volumes.takeLast(6).forEach { row ->
                                Text("${row.date} · ${volumeLabel(row.volumeKg)}", fontSize = 14.sp)
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
