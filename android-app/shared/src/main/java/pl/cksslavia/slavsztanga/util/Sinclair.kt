package pl.cksslavia.slavsztanga.util

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** Płeć do wzoru Sinclaira (te same wartości co backend: male/female). */
enum class SinclairSex { Male, Female }

/** Jeden scenariusz „co jeśli” względem bieżącego wyniku kalkulatora. */
data class SinclairScenario(
    val label: String,
    val totalKg: Double,
    val bodyWeightKg: Double,
    val points: Double,
    /** Różnica punktów względem wyniku bazowego (może być ujemna). */
    val deltaPoints: Double,
)

/**
 * Kalkulator Sinclair — lokalny odpowiednik logiki backendu
 * (`backend/src/rules/core.rs`), żeby wynik w aplikacji zgadzał się
 * z rankingiem liczonym na serwerze.
 *
 * Współczynniki na cykl 1 stycznia 2025 – 31 grudnia 2028
 * (Alberta Weightlifting Association, Rev 1.0, marzec 2025; tabele PZPC):
 * mężczyźni A=0.700767819, B=201.159; kobiety A=0.674107991, B=163.918.
 *
 * Wzór: współczynnik = 10^(A · log10(masa/B)²) dla masy < B, inaczej 1.0;
 * punkty = dwubój · współczynnik, zaokrąglone do 3 miejsc (jak backend).
 */
object Sinclair {
    private const val MEN_A = 0.700767819
    private const val MEN_B = 201.159
    private const val WOMEN_A = 0.674107991
    private const val WOMEN_B = 163.918

    fun coefficient(bodyWeightKg: Double, sex: SinclairSex): Double {
        val (a, b) = when (sex) {
            SinclairSex.Male -> MEN_A to MEN_B
            SinclairSex.Female -> WOMEN_A to WOMEN_B
        }
        if (bodyWeightKg <= 0.0 || bodyWeightKg >= b) return 1.0
        val x = log10(bodyWeightKg / b)
        return 10.0.pow(a * x * x)
    }

    /** Punkty Sinclair albo null, gdy masa/dwubój nie są dodatnie. */
    fun points(totalKg: Double, bodyWeightKg: Double, sex: SinclairSex): Double? {
        if (!totalKg.isFinite() || !bodyWeightKg.isFinite()) return null
        if (totalKg <= 0.0 || bodyWeightKg <= 0.0) return null
        return round3(totalKg * coefficient(bodyWeightKg, sex))
    }

    /**
     * Dwubój z kalkulatora: gdy podano rwanie i podrzut, liczy się ich suma;
     * inaczej ręcznie wpisany dwubój. Null, gdy nie da się ustalić sumy.
     */
    fun effectiveTotal(snatchKg: Double?, cleanAndJerkKg: Double?, totalKg: Double?): Double? =
        if (snatchKg != null && cleanAndJerkKg != null) {
            (snatchKg + cleanAndJerkKg).takeIf { it > 0.0 }
        } else {
            totalKg?.takeIf { it > 0.0 }
        }

    /**
     * Scenariusze „co jeśli”: mocniejszy dwubój (+5/+10 kg) i zmiana masy
     * (−2/+2 kg). Pusta lista, gdy wynik bazowy jest niepoprawny.
     */
    fun scenarios(totalKg: Double, bodyWeightKg: Double, sex: SinclairSex): List<SinclairScenario> {
        val base = points(totalKg, bodyWeightKg, sex) ?: return emptyList()
        val variants = listOf(
            Triple("Dwubój +5 kg", totalKg + 5.0, bodyWeightKg),
            Triple("Dwubój +10 kg", totalKg + 10.0, bodyWeightKg),
            Triple("Masa −2 kg", totalKg, bodyWeightKg - 2.0),
            Triple("Masa +2 kg", totalKg, bodyWeightKg + 2.0),
        )
        return variants.mapNotNull { (label, total, body) ->
            points(total, body, sex)?.let { pts ->
                SinclairScenario(label, total, body, pts, round3(pts - base))
            }
        }
    }

    private fun round3(value: Double): Double = round(value * 1000.0) / 1000.0
}
