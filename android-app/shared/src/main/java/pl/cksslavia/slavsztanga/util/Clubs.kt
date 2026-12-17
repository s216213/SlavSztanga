package pl.cksslavia.slavsztanga.util

/** Panel klubu (1.3.0): etykiety i zakres ról klubowych po polsku. */
object Clubs {
    fun roleLabel(clubRole: String?): String = when (clubRole) {
        "club_admin" -> "Admin klubu"
        "coach" -> "Trener"
        "athlete" -> "Zawodnik"
        else -> "Bez roli klubowej"
    }

    fun scopeHint(clubRole: String?, canManage: Boolean): String = when {
        canManage -> "Widzisz cały klub i zarządzasz trenerami, grupami oraz zawodnikami."
        clubRole == "coach" -> "Widzisz tylko swoich zawodników i swoje grupy."
        else -> "Panel klubu jest dostępny dla trenerów i admina klubu."
    }

    /** Aktywny klub: zapisany kontekst, o ile konto nadal do niego należy. */
    fun activeClubId(clubIds: List<String>, stored: String?): String? =
        stored?.takeIf { it in clubIds } ?: clubIds.firstOrNull()
}
