package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Wykresy formy 2.0 (propozycja 2, wspólne dla aplikacji zawodnika i
 * trenera): animowany wykres liniowy z gradientem pod linią oraz
 * heatmapa obecności. Kolory biorą się z motywu, więc podążają za
 * wybranym akcentem i jasnym/ciemnym motywem.
 */

/**
 * Animowany wykres liniowy: gradientowe wypełnienie pod linią, gradient
 * samej linii (akcent → kolor pomocniczy), punkty i siatka. Odsłanianie
 * z lewej do prawej; przy ograniczonym ruchu od razu pełny wykres.
 * [scaleFromZero] dla objętości; trend skaluje się do zakresu danych.
 */
@Composable
fun GradientLineChart(
    values: List<Double>,
    chartDescription: String,
    scaleFromZero: Boolean = false,
    modifier: Modifier = Modifier,
    heightDp: Int = 180,
    /** Opcjonalna linia celu (np. cel masy ciała), rysowana przerywaną linią. */
    targetValue: Double? = null,
) {
    val reducedMotion = rememberReducedMotion()
    val reveal = remember(values) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(values, reducedMotion) {
        if (reducedMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
        }
    }
    val lineStart = MaterialTheme.colorScheme.primary
    val lineEnd = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.surface
    Canvas(
        modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .semantics { contentDescription = chartDescription },
    ) {
        if (values.isEmpty()) return@Canvas
        val rawMax = maxOf(values.max(), targetValue ?: values.max())
        val rawMin = minOf(values.min(), targetValue ?: values.min())
        val maxValue: Double
        val minValue: Double
        if (scaleFromZero) {
            minValue = 0.0
            maxValue = (rawMax * 1.05).coerceAtLeast(1.0)
        } else {
            val range = (rawMax - rawMin).coerceAtLeast(2.0)
            minValue = rawMin - range * 0.2
            maxValue = rawMax + range * 0.2
        }
        val span = (maxValue - minValue).coerceAtLeast(1.0)
        fun pointAt(index: Int): Offset {
            val x = if (values.size == 1) {
                size.width / 2f
            } else {
                12f + (size.width - 24f) * index.toFloat() / (values.size - 1).toFloat()
            }
            val fraction = ((values[index] - minValue) / span).toFloat().coerceIn(0f, 1f)
            val y = size.height - 14f - fraction * (size.height - 28f)
            return Offset(x, y)
        }
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val y = 14f + fraction * (size.height - 28f)
            drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
        targetValue?.let { target ->
            val fraction = ((target - minValue) / span).toFloat().coerceIn(0f, 1f)
            val y = size.height - 14f - fraction * (size.height - 28f)
            drawLine(
                lineEnd,
                Offset(0f, y),
                Offset(size.width, y),
                strokeWidth = 3f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(14f, 10f),
                ),
            )
        }
        val progress = reveal.value
        val revealedSegments = progress * (values.size - 1).coerceAtLeast(0).toFloat()
        val visiblePoints = mutableListOf<Offset>()
        if (values.size == 1) {
            visiblePoints += pointAt(0)
        } else {
            for (index in 1 until values.size) {
                val segment = (revealedSegments - (index - 1).toFloat()).coerceIn(0f, 1f)
                if (segment <= 0f) break
                val from = pointAt(index - 1)
                val to = pointAt(index)
                val end = Offset(
                    from.x + (to.x - from.x) * segment,
                    from.y + (to.y - from.y) * segment,
                )
                if (visiblePoints.isEmpty()) visiblePoints += from
                visiblePoints += end
                if (segment < 1f) break
            }
            if (visiblePoints.isEmpty()) visiblePoints += pointAt(0)
        }
        if (visiblePoints.size > 1) {
            val fill = Path().apply {
                moveTo(visiblePoints.first().x, size.height)
                visiblePoints.forEach { lineTo(it.x, it.y) }
                lineTo(visiblePoints.last().x, size.height)
                close()
            }
            drawPath(
                fill,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        lineStart.copy(alpha = 0.32f),
                        lineEnd.copy(alpha = 0.04f),
                    ),
                ),
            )
            val line = Path().apply {
                moveTo(visiblePoints.first().x, visiblePoints.first().y)
                visiblePoints.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                line,
                brush = Brush.horizontalGradient(colors = listOf(lineStart, lineEnd)),
                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        // Punkty tylko dla w pełni odsłoniętych pozycji (+ ostatni punkt).
        val fullPoints = if (progress >= 1f) {
            values.indices.map { pointAt(it) }
        } else {
            visiblePoints.dropLast(1)
        }
        fullPoints.forEach { point ->
            drawCircle(surface, radius = 9f, center = point)
            drawCircle(lineStart, radius = 9f, center = point, style = Stroke(width = 5f))
        }
        visiblePoints.lastOrNull()?.let { point ->
            drawCircle(lineEnd, radius = 11f, center = point)
            drawCircle(surface, radius = 5f, center = point)
        }
    }
}

/** Status dnia na heatmapie obecności. */
enum class HeatmapDay { PRESENT, LATE, EXCUSED, ABSENT, NONE, FUTURE }

/**
 * Komórki heatmapy: [weeks] kolumn (tygodnie od poniedziałku) × 7 dni,
 * kończąc na bieżącym tygodniu. Czysta funkcja — testowalna.
 */
fun heatmapCells(
    marks: Map<LocalDate, HeatmapDay>,
    today: LocalDate,
    weeks: Int = 26,
): List<List<Pair<LocalDate, HeatmapDay>>> {
    val currentMonday = today.minusDays((today.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())
    val firstMonday = currentMonday.minusWeeks((weeks - 1).toLong())
    return (0 until weeks).map { week ->
        (0 until 7).map { day ->
            val date = firstMonday.plusWeeks(week.toLong()).plusDays(day.toLong())
            val status = when {
                date.isAfter(today) -> HeatmapDay.FUTURE
                else -> marks[date] ?: HeatmapDay.NONE
            }
            date to status
        }
    }
}

/**
 * Heatmapa obecności (ostatnie ~26 tygodni): kolumna = tydzień,
 * wiersze pon–nd. Obecny = akcent/sukces, spóźniony = bursztyn,
 * usprawiedliwiony = błękit, nieobecny = czerwień błędu, brak
 * oznaczenia = przygaszony. Przewijalna w poziomie na wąskich ekranach.
 */
@Composable
fun AttendanceHeatmap(
    marks: Map<LocalDate, HeatmapDay>,
    modifier: Modifier = Modifier,
    weeks: Int = 26,
    today: LocalDate = LocalDate.now(),
) {
    val cells = remember(marks, today, weeks) { heatmapCells(marks, today, weeks) }
    val presentCount = marks.values.count { it == HeatmapDay.PRESENT || it == HeatmapDay.LATE }
    val colors = MaterialTheme.colorScheme
    val present = successColor()
    val late = warningColor()
    val excused = infoColor()
    fun colorFor(status: HeatmapDay): Color = when (status) {
        HeatmapDay.PRESENT -> present
        HeatmapDay.LATE -> late
        HeatmapDay.EXCUSED -> excused
        HeatmapDay.ABSENT -> colors.error
        HeatmapDay.NONE -> colors.surfaceVariant
        HeatmapDay.FUTURE -> Color.Transparent
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            cells.forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    week.forEach { (_, status) ->
                        Box(
                            Modifier
                                .size(13.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (status == HeatmapDay.NONE) {
                                        colorFor(status).copy(alpha = 0.55f)
                                    } else {
                                        colorFor(status)
                                    },
                                ),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Ostatnie $weeks tygodni · obecności: $presentCount",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeatmapLegend("Obecny", present)
                HeatmapLegend("Spóźn.", late)
                HeatmapLegend("Usprawiedliwiony", excused)
                HeatmapLegend("Nieob.", colors.error)
            }
        }
    }
}

@Composable
private fun HeatmapLegend(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Nagłówek karty wykresu: tytuł + ostatnia wartość. */
@Composable
fun ChartHeader(title: String, value: String?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (value != null) {
            Text(
                value,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
            )
        }
    }
}
