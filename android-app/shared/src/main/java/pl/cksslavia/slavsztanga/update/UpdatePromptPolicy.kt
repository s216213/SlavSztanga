package pl.cksslavia.slavsztanga.update

import android.content.Context

/**
 * Kiedy pokazać opcjonalne okienko aktualizacji.
 * Wymagana aktualizacja (poniżej min_client) nie korzysta z drzemki.
 */
object UpdatePromptPolicy {
    const val SNOOZE_MS = 24L * 60 * 60 * 1000

    /** Klucz drzemki: nowsza wersja albo wyższy kod budzi okienko od razu. */
    fun promptKey(remoteVersion: String?, latestCode: Long): String {
        val version = remoteVersion?.trim().orEmpty()
        return if (version.isNotEmpty()) "$version@$latestCode" else "code:$latestCode"
    }

    fun shouldShow(
        promptKey: String,
        snoozedKey: String?,
        snoozeUntilMs: Long,
        nowMs: Long,
    ): Boolean {
        if (promptKey.isBlank()) return false
        if (snoozedKey != promptKey) return true
        return nowMs >= snoozeUntilMs
    }
}

/** Drzemka okienka „Później” — osobno od sesji, żeby wylogowanie jej nie kasowało. */
class UpdatePromptStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun shouldShow(promptKey: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        UpdatePromptPolicy.shouldShow(
            promptKey,
            prefs.getString(KEY_VERSION, null),
            prefs.getLong(KEY_UNTIL, 0L),
            nowMs,
        )

    fun snooze(promptKey: String, nowMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_VERSION, promptKey)
            .putLong(KEY_UNTIL, nowMs + UpdatePromptPolicy.SNOOZE_MS)
            .commit()
    }

    private companion object {
        const val PREFS = "slavsztanga_aktualizacja"
        const val KEY_VERSION = "snoozed_version"
        const val KEY_UNTIL = "snooze_until"
    }
}
