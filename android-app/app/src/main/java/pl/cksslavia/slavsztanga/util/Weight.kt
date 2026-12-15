package pl.cksslavia.slavsztanga.util

fun adjustKg(current: Double, steps: Int, stepKg: Double = 2.5): Double {
    val next = current + steps * stepKg
    if (next < 0.0) return 0.0
    return kotlin.math.round(next * 100.0) / 100.0
}
