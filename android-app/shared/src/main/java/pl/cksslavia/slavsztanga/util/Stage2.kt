package pl.cksslavia.slavsztanga.util

import kotlin.math.max
import kotlin.math.round

/**
 * Etap 2 — czysta logika wspólna aplikacji zawodnika i trenera (te same
 * reguły co backend `stage2.rs` i web): talerze na stronę.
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

