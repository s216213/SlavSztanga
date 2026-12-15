package pl.cksslavia.slavsztanga.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Obciążenie jednego tygodnia (od poniedziałku): suma objętości sesji. */
data class WeekLoad(val weekStart: LocalDate, val volumeKg: Double)

/**
 * Agreguje objętość sesji (data ISO, kg) do tygodni poniedziałek–niedziela.
 * Zwraca ostatnie [maxWeeks] tygodni, w których był trening, rosnąco.
 * Wpisy z nieparsowalną datą są pomijane.
 */
fun weeklyLoad(sessions: List<Pair<String, Double>>, maxWeeks: Int = 8): List<WeekLoad> {
    val byWeek = sortedMapOf<LocalDate, Double>()
    sessions.forEach { (dateText, volumeKg) ->
        val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return@forEach
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        byWeek[monday] = (byWeek[monday] ?: 0.0) + volumeKg
    }
    return byWeek.entries
        .map { (weekStart, volumeKg) -> WeekLoad(weekStart, volumeKg) }
        .takeLast(maxWeeks.coerceAtLeast(1))
}

/** Punkt trendu dwuboju: suma najlepszych rwanie + podrzut na dany dzień. */
data class TotalPoint(val date: LocalDate, val totalKg: Double)

/**
 * Buduje trend dwuboju z historii rekordów (lift, data ISO, kg).
 * Punkt powstaje dopiero, gdy znane są oba boje; liczy się najlepszy
 * wynik do danego dnia, więc trend nigdy nie spada. Kilka rekordów
 * tego samego dnia zwija się do jednego punktu (stan na koniec dnia).
 */
fun totalTrend(records: List<Triple<String, String, Double>>): List<TotalPoint> {
    val parsed = records.mapNotNull { (lift, dateText, kg) ->
        val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return@mapNotNull null
        Triple(lift, date, kg)
    }.sortedBy { it.second }

    var bestSnatch: Double? = null
    var bestCleanAndJerk: Double? = null
    val points = mutableListOf<TotalPoint>()
    parsed.forEach { (lift, date, kg) ->
        when (lift) {
            "snatch" -> bestSnatch = maxOf(bestSnatch ?: kg, kg)
            "clean_and_jerk" -> bestCleanAndJerk = maxOf(bestCleanAndJerk ?: kg, kg)
            else -> return@forEach
        }
        val snatch = bestSnatch ?: return@forEach
        val cleanAndJerk = bestCleanAndJerk ?: return@forEach
        val total = snatch + cleanAndJerk
        val last = points.lastOrNull()
        when {
            last == null -> points += TotalPoint(date, total)
            last.date == date -> points[points.lastIndex] = TotalPoint(date, total)
            total != last.totalKg -> points += TotalPoint(date, total)
        }
    }
    return points
}
