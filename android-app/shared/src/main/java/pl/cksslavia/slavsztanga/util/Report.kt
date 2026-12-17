package pl.cksslavia.slavsztanga.util

import java.time.LocalDate
import java.time.YearMonth

/** Raport miesięczny (pozycja 8): lista miesięcy i polskie etykiety. */

private val MONTH_NAMES = listOf(
    "styczeń", "luty", "marzec", "kwiecień", "maj", "czerwiec",
    "lipiec", "sierpień", "wrzesień", "październik", "listopad", "grudzień",
)

fun monthLabel(yearMonth: YearMonth): String =
    "${MONTH_NAMES[yearMonth.monthValue - 1]} ${yearMonth.year}"

/** Ostatnie [count] miesięcy, bieżący pierwszy. */
fun monthOptions(count: Int = 12, today: LocalDate = LocalDate.now()): List<YearMonth> {
    val current = YearMonth.from(today)
    return (0 until count).map { current.minusMonths(it.toLong()) }
}

fun deltaLabel(value: Double?, suffix: String): String {
    if (value == null) return "—"
    if (kotlin.math.abs(value) < 0.005) return "bez zmian$suffix"
    val formatted = if (kotlin.math.abs(value) % 1.0 == 0.0) {
        kotlin.math.abs(value).toInt().toString()
    } else {
        kotlin.math.abs(value).toString().replace(".", ",")
    }
    return "${if (value > 0) "+" else "−"}$formatted$suffix w miesiącu"
}

fun percentLabel(value: Double?): String =
    value?.let { "${kotlin.math.round(it * 100).toInt()}%" } ?: "—"
