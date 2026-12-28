package pl.cksslavia.slavsztanga.util

/**
 * Czysta logika kolejki offline i konfliktów (testowana jednostkowo).
 *
 * Zasady:
 * - wpis zawodnika zawsze dochodzi: gdy przypisanie planu zniknęło,
 *   dosyła się jako trening wolny (assignment_gone), nic nie ginie;
 * - edycja planu trenera na starej wersji przegrywa z serwerem (409):
 *   wpis zostaje oznaczony jako konflikt, szkic na telefonie, trener
 *   rozstrzyga ręcznie — kolejka nie nadpisuje cudzej/nowszej pracy;
 * - błędy sieci i 5xx/408/429 ponawiamy z backoffem, inne 4xx są trwałe
 *   (wpis zostaje w kolejce z błędem, bez pętli ponowień).
 */
enum class SyncDecision {
    /** Wysłane — usuń z kolejki. */
    DONE,

    /** Ponów później (brak sieci, 5xx, 408, 429). */
    RETRY,

    /** Dosyłaj jako trening wolny bez przypisania planu. */
    RESEND_FREE,

    /** Konflikt wersji: serwer wygrywa, wpis czeka na trenera. */
    CONFLICT,

    /** Błąd trwały: wpis zostaje z komunikatem, bez ponowień. */
    PERMANENT,
}

object SyncLogic {
    fun athleteQueueLabel(pending: Int, conflicts: Int): String? = when {
        conflicts > 0 -> "Serwer ma nowszą wersję — sprawdź konflikt"
        pending > 0 -> "Wpis czeka na wysłanie ($pending)"
        else -> null
    }

    fun classifyHttp(code: Int): SyncDecision = when {
        code in 200..299 -> SyncDecision.DONE
        code == 409 -> SyncDecision.CONFLICT
        code == 408 || code == 429 || code >= 500 -> SyncDecision.RETRY
        else -> SyncDecision.PERMANENT
    }

    /** Kod błędu pojedynczego wpisu z odpowiedzi POST /sync. */
    fun classifySyncCode(code: String?): SyncDecision = when (code) {
        null -> SyncDecision.DONE
        "assignment_gone" -> SyncDecision.RESEND_FREE
        "conflict" -> SyncDecision.CONFLICT
        else -> SyncDecision.PERMANENT
    }

    fun isConflictError(lastError: String?): Boolean =
        lastError?.startsWith("conflict:") == true

    fun isInvalidError(lastError: String?): Boolean =
        lastError?.startsWith("invalid:") == true

    /** Wpis z błędem trwałym nie wysyła się sam ponownie — czeka na usunięcie. */
    fun isBlockedError(lastError: String?): Boolean = !lastError.isNullOrBlank()

    /** Czytelna etykieta rodzaju wpisu kolejki (lista błędów offline). */
    fun kindLabel(kind: String): String = when (kind) {
        "log" -> "Wpis treningu"
        "plan_save" -> "Zapis planu"
        "plan_assign" -> "Przypisanie planu"
        "attendance" -> "Obecność"
        else -> "Wpis kolejki"
    }

    /** Komunikat błędu bez technicznego prefiksu conflict:/invalid:. */
    fun errorLabel(lastError: String?): String = when {
        lastError.isNullOrBlank() -> "Nie udało się wysłać wpisu."
        isInvalidError(lastError) -> lastError.removePrefix("invalid:")
        isConflictError(lastError) -> lastError.removePrefix("conflict:")
        else -> lastError
    }

    /**
     * Etykieta paska stanu: null = nie pokazuj (online i pusta kolejka).
     * [updatedLabel] to np. "14:32" ostatniej synchronizacji danych.
     */
    fun statusLabel(
        online: Boolean,
        pending: Int,
        conflicts: Int,
        updatedLabel: String?,
    ): String? {
        if (conflicts > 0) {
            return "Konflikt zapisu ($conflicts) — serwer ma nowszą wersję, " +
                "szkic został na telefonie"
        }
        if (!online) {
            val data = updatedLabel?.let { " · dane z $it" } ?: ""
            val queue = if (pending > 0) " · czeka na wysłanie: $pending" else ""
            return "Tryb offline$data$queue"
        }
        if (pending > 0) return "Synchronizacja: czeka na wysłanie: $pending"
        return null
    }

    /** Czy cache wolno pokazać: tylko właścicielowi i tylko gdy istnieje. */
    fun cacheVisible(ownerId: String?, currentUserId: String?): Boolean =
        ownerId != null && currentUserId != null && ownerId == currentUserId
}
