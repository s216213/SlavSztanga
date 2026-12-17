package pl.cksslavia.slavsztanga.util

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Etap 2 — czysta logika wspólna aplikacji zawodnika i trenera (te same
 * reguły co backend `stage2.rs` i web): talerze na stronę oraz wynik
 * gotowości z alertami.
 */

data class PlateLoad(
    val targetKg: Double,
    val barKg: Double,
    val collarKg: Double,
    val platesPerSide: List<Double>,
    val loadedKg: Double,
    val remainderKg: Double,
    val exact: Boolean,
)

private val PLATE_SIZES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 2.0, 1.5, 1.0, 0.5)

private fun round2(value: Double): Double = round(value * 100) / 100

fun platesPerSide(targetKg: Double, barKg: Double = 20.0, collarKg: Double = 0.0): PlateLoad {
    val target = round2(max(0.0, targetKg))
    val bar = if (barKg == 15.0) 15.0 else 20.0
    val collar = round2(collarKg.coerceIn(0.0, 5.0))
    var perSide = max(0.0, (target - bar) / 2 - collar)
    val plates = mutableListOf<Double>()
    for (size in PLATE_SIZES) {
        while (perSide + 1e-9 >= size) {
            plates += size
            perSide = round2(perSide - size)
        }
    }
    val loaded = round2(bar + 2 * collar + 2 * plates.sum())
    val remainder = round2(max(0.0, target - loaded))
    return PlateLoad(
        targetKg = target,
        barKg = bar,
        collarKg = collar,
        platesPerSide = plates,
        loadedKg = loaded,
        remainderKg = remainder,
        exact = remainder < 0.01 && target >= bar,
    )
}

data class ReadinessResult(val score: Int, val alert: Boolean, val reasons: List<String>)

fun readinessScore(
    sleepHours: Double,
    sleepQuality: Int,
    pain: Int,
    fatigue: Int,
): ReadinessResult {
    fun clamp15(value: Int) = min(5, max(1, value))
    val score = round(
        (sleepHours.coerceIn(0.0, 8.0) / 8.0) * 35 +
            ((clamp15(sleepQuality) - 1) / 4.0) * 20 +
            ((5 - clamp15(pain)) / 4.0) * 25 +
            ((5 - clamp15(fatigue)) / 4.0) * 20,
    ).toInt().coerceIn(0, 100)
    val reasons = buildList {
        if (pain >= 4) add("ból $pain/5")
        if (sleepHours < 5.0) add("sen ${sleepHours.toString().replace(".", ",")} h")
        if (fatigue >= 4) add("zmęczenie $fatigue/5")
    }
    return ReadinessResult(score, reasons.isNotEmpty(), reasons)
}

fun readinessLabel(score: Int): String = when {
    score >= 85 -> "Świetna forma"
    score >= 70 -> "Dobra gotowość"
    score >= 50 -> "Umiarkowana gotowość"
    else -> "Niska gotowość — uważaj na obciążenie"
}
