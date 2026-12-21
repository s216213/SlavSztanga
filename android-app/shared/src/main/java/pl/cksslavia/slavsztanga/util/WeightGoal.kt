package pl.cksslavia.slavsztanga.util

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Cel masy ciała: ile zostało i liniowa prognoza daty osiągnięcia.
 * Regresja liniowa na wpisach z wybranego zakresu; prognoza tylko gdy
 * trend idzie w stronę celu i jest oparty o co najmniej 2 wpisy
 * z różnych dni. Czyste funkcje — testowalne bez Androida.
 */
object WeightGoal {
    data class Forecast(
        /** Ile kg zostało do celu (ze znakiem: dodatnie = trzeba przybrać). */
        val remainingKg: Double,
        /** Prognozowana data osiągnięcia celu, null gdy trend nie prowadzi do celu. */
        val etaDate: LocalDate?,
        /** Tempo zmiany kg/tydzień z regresji. */
        val kgPerWeek: Double,
    )

    fun forecast(
        entries: List<Pair<LocalDate, Double>>,
        targetKg: Double,
        today: LocalDate = LocalDate.now(),
    ): Forecast? {
        val sorted = entries.sortedBy { it.first }
        val latest = sorted.lastOrNull() ?: return null
        val remaining = targetKg - latest.second
        if (sorted.size < 2) return Forecast(remaining, null, 0.0)
        val firstDay = sorted.first().first
        val xs = sorted.map { ChronoUnit.DAYS.between(firstDay, it.first).toDouble() }
        val ys = sorted.map { it.second }
        val n = xs.size.toDouble()
        val meanX = xs.average()
        val meanY = ys.average()
        val denominator = xs.sumOf { (it - meanX) * (it - meanX) }
        if (denominator <= 0.0) return Forecast(remaining, null, 0.0)
        val slopePerDay = xs.indices.sumOf { (xs[it] - meanX) * (ys[it] - meanY) } / denominator
        val intercept = meanY - slopePerDay * meanX
        val kgPerWeek = slopePerDay * 7.0
        if (abs(remaining) < 0.05) return Forecast(0.0, today, kgPerWeek)
        // Trend musi iść w stronę celu.
        if (slopePerDay == 0.0 || (remaining > 0) != (slopePerDay > 0)) {
            return Forecast(remaining, null, kgPerWeek)
        }
        val etaDayOffset = (targetKg - intercept) / slopePerDay
        val eta = firstDay.plusDays(etaDayOffset.toLong().coerceAtLeast(0))
        // Prognoza wsteczna (cel minięty wg trendu) nie ma sensu.
        if (eta.isBefore(today)) return Forecast(remaining, null, kgPerWeek)
        return Forecast(remaining, eta, kgPerWeek)
    }

    /** Zakresy wykresu masy: od początku / rok / 6 mies. / 3 mies. / miesiąc. */
    fun filterRange(
        entries: List<Pair<LocalDate, Double>>,
        range: String,
        today: LocalDate = LocalDate.now(),
    ): List<Pair<LocalDate, Double>> {
        val from = when (range) {
            "year" -> today.minusYears(1)
            "6m" -> today.minusMonths(6)
            "3m" -> today.minusMonths(3)
            "1m" -> today.minusMonths(1)
            else -> null
        } ?: return entries.sortedBy { it.first }
        return entries.filter { !it.first.isBefore(from) }.sortedBy { it.first }
    }
}
