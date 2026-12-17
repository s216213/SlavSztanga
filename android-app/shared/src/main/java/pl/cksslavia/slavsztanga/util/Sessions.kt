package pl.cksslavia.slavsztanga.util

/**
 * Etap A: miejsce treningu i typ sesji — etykiety PL i badge sesji
 * (czysta logika, testowana w SessionsTest).
 */
object Sessions {
    val locationTypes = listOf("club", "public_gym", "home", "other")
    val sessionTypes = listOf("club", "additional", "own", "recovery")

    fun locationLabel(locationType: String?): String = when (locationType) {
        "public_gym" -> "Siłownia publiczna"
        "home" -> "Dom"
        "other" -> "Inne miejsce"
        else -> "Klub"
    }

    fun sessionTypeLabel(sessionType: String?): String = when (sessionType) {
        "additional" -> "Sesja dodatkowa"
        "own" -> "Trening własny"
        "recovery" -> "Regeneracja"
        else -> "Sesja klubowa"
    }

    /** Badge sesji: „Siłownia publiczna · FitPark · 19:30". */
    fun badge(
        locationType: String?,
        locationName: String?,
        startsAtTime: String?,
    ): String {
        val parts = mutableListOf(locationLabel(locationType))
        if (!locationName.isNullOrBlank()) parts += locationName
        if (!startsAtTime.isNullOrBlank()) parts += startsAtTime
        return parts.joinToString(" · ")
    }

    fun confirmationLabel(status: String?): String? = when (status) {
        "pending" -> "Czeka na potwierdzenie trenera"
        "rejected" -> "Odrzucona przez trenera"
        else -> null
    }

    /** Domyślny typ sesji dla miejsca (pozaklubowe = dodatkowa). */
    fun defaultSessionType(locationType: String): String =
        if (locationType == "club") "club" else "additional"

    /** Walidacja godziny HH:MM po stronie klienta (backend waliduje też). */
    fun validTime(value: String): Boolean {
        if (value.isBlank()) return true
        val parts = value.trim().split(":")
        if (parts.size != 2) return false
        val hour = parts[0].toIntOrNull() ?: return false
        val minute = parts[1].toIntOrNull() ?: return false
        return hour in 0..23 && minute in 0..59
    }
}
