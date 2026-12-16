package pl.cksslavia.slavsztanga.util

import java.util.Locale

fun adjustKg(current: Double, steps: Int, stepKg: Double = 2.5): Double {
    val next = current + steps * stepKg
    if (next < 0.0) return 0.0
    return kotlin.math.round(next * 100.0) / 100.0
}

/** Parsuje liczbę z przecinkiem lub kropką dziesiętną; puste/niepoprawne -> null. */
fun parseKg(text: String): Double? {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/**
 * Zostawia cyfry i jeden separator dziesiętny, pozwala wyczyścić pole i pisać "62,".
 * Drugi separator kończy wpisywanie ("62,5,5" -> "62,5"), żeby wklejona
 * wartość z dwoma separatorami nie zmieniała cicho liczby ("62,55").
 */
fun sanitizeDecimalInput(raw: String): String {
    val out = StringBuilder()
    var separatorSeen = false
    for (ch in raw) {
        when {
            ch.isDigit() -> out.append(ch)
            ch == ',' || ch == '.' -> {
                if (separatorSeen) break
                separatorSeen = true
                out.append(',')
            }
        }
        if (out.length >= 7) break
    }
    return out.toString()
}

/** Tekst do pola ciężaru: 60.0 -> "60", 62.5 -> "62,5". */
fun formatKgInput(value: Double): String {
    if (value % 1.0 == 0.0) return value.toInt().toString()
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.').replace('.', ',')
}
