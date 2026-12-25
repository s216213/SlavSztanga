package pl.cksslavia.slavsztanga.data

import java.time.LocalDate

/**
 * Kategorie wagowe PZPC 2026. Seniorzy, U23 i U20 mają te same kategorie;
 * U17 i U15 osobne. Grupa wiekowa liczona rocznikowo.
 */
object WeightCategories {
    enum class AgeGroup(val label: String) {
        SENIOR("Senior / U23 / U20"),
        U17("U17"),
        U15("U15"),
    }

    private val seniorFemale = listOf("49", "53", "57", "61", "69", "77", "86", "+86")
    private val seniorMale = listOf("60", "65", "70", "75", "85", "95", "110", "+110")
    private val u17Female = listOf("45", "49", "53", "57", "61", "69", "77", "+77")
    private val u17Male = listOf("55", "60", "65", "70", "75", "85", "95", "+95")
    private val u15Female = listOf("41", "45", "49", "53", "57", "61", "69", "+69")
    private val u15Male = listOf("51", "55", "60", "65", "70", "75", "85", "+85")

    fun ageGroup(birthDate: String?, year: Int = LocalDate.now().year): AgeGroup? {
        val birthYear = birthDate?.take(4)?.toIntOrNull() ?: return null
        if (birthYear < 1900) return null
        return when (year - birthYear) {
            in Int.MIN_VALUE..15 -> AgeGroup.U15
            in 16..17 -> AgeGroup.U17
            else -> AgeGroup.SENIOR
        }
    }

    /**
     * Kategorie dla płci i daty urodzenia w danym roku (profil: rok bieżący,
     * zawody: rok startu). Bez daty urodzenia suma kategorii płci ze
     * wszystkich grup wiekowych.
     */
    fun forAthlete(
        sex: String?,
        birthDate: String?,
        year: Int = LocalDate.now().year,
    ): List<String> {
        val female = sex == "female"
        return when (ageGroup(birthDate, year)) {
            AgeGroup.SENIOR -> if (female) seniorFemale else seniorMale
            AgeGroup.U17 -> if (female) u17Female else u17Male
            AgeGroup.U15 -> if (female) u15Female else u15Male
            null -> listOf(
                if (female) seniorFemale else seniorMale,
                if (female) u17Female else u17Male,
                if (female) u15Female else u15Male,
            ).flatten().distinct().sortedWith(
                compareBy({ it.removePrefix("+").toInt() }, { it }),
            )
        }
    }
}
