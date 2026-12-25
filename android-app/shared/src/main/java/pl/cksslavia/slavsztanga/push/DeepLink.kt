package pl.cksslavia.slavsztanga.push

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cel kliknięcia powiadomienia push w obu aplikacjach. */
enum class DeepLinkTarget { INBOX, TODAY, RECORDS, ACHIEVEMENTS, ATTENDANCE, PLANS, MORE, EVENTS, STATS, STARTS, WEIGH_IN }

object NotificationDeepLink {
    const val EXTRA_KIND = "kind"
    const val EXTRA_ENTITY_TYPE = "entity_type"
    const val EXTRA_ENTITY_ID = "entity_id"
    const val EXTRA_DEEP_LINK = "deep_link"

    fun target(
        kind: String?,
        entityType: String?,
        deepLink: String?,
    ): DeepLinkTarget {
        val link = deepLink.orEmpty()
        return when {
            // Ważenie: zawodnik ląduje na profilu z arkuszem ważenia,
            // trener na liście zawodników (status vs kategoria).
            kind?.startsWith("weigh_in") == true || entityType == "weigh_in" ||
                link.startsWith("/weigh") -> DeepLinkTarget.WEIGH_IN
            kind in setOf("stats", "statistics") || link.startsWith("/stats") ->
                DeepLinkTarget.STATS
            kind in setOf("start_history", "competition_result") ||
                link.startsWith("/starts") -> DeepLinkTarget.STARTS
            kind?.startsWith("event_") == true || entityType == "event" || link.startsWith("/events") ->
                DeepLinkTarget.EVENTS
            kind in setOf("plan_request", "presence", "question", "announcement", "reminder", "test") ->
                DeepLinkTarget.INBOX
            // Automatyczna nieobecność: trener ląduje na obecności dnia,
            // gdzie może ją zmienić na obecność/usprawiedliwienie.
            kind == "auto_absence" -> DeepLinkTarget.ATTENDANCE
            kind == "achievement" || entityType == "achievement" || link.startsWith("/achievements") ->
                DeepLinkTarget.ACHIEVEMENTS
            kind in setOf("plan", "plan_tomorrow") || entityType == "plan_assignment" ||
                link.startsWith("/today") -> DeepLinkTarget.TODAY
            entityType == "workout_log" || link.startsWith("/history") -> DeepLinkTarget.INBOX
            entityType == "athlete" || link.startsWith("/athletes") -> DeepLinkTarget.INBOX
            link.startsWith("/records") -> DeepLinkTarget.RECORDS
            link.startsWith("/attendance") -> DeepLinkTarget.ATTENDANCE
            link.startsWith("/plans") -> DeepLinkTarget.PLANS
            else -> DeepLinkTarget.INBOX
        }
    }

    fun fromIntent(intent: Intent?): DeepLinkTarget? {
        if (intent == null) return null
        val kind = intent.getStringExtra(EXTRA_KIND)
        val entityType = intent.getStringExtra(EXTRA_ENTITY_TYPE)
        val deepLink = intent.getStringExtra(EXTRA_DEEP_LINK)
        if (kind.isNullOrBlank() && entityType.isNullOrBlank() && deepLink.isNullOrBlank()) return null
        return target(kind, entityType, deepLink)
    }

    fun putExtras(intent: Intent, data: Map<String, String>): Intent = intent.apply {
        putExtra(EXTRA_KIND, data[EXTRA_KIND].orEmpty())
        putExtra(EXTRA_ENTITY_TYPE, data[EXTRA_ENTITY_TYPE].orEmpty())
        putExtra(EXTRA_ENTITY_ID, data[EXTRA_ENTITY_ID].orEmpty())
        putExtra(EXTRA_DEEP_LINK, data[EXTRA_DEEP_LINK].orEmpty())
    }
}

/**
 * Trasa aplikacji zawodnika dla celu deep linka. Zakładki dolnej nawigacji:
 * today / records / events / inbox / profile; osiągnięcia i obecność to
 * ekrany podrzędne (dolny pasek podświetla wtedy Profil / Dziś).
 */
fun athleteRouteFor(target: DeepLinkTarget): String = when (target) {
    DeepLinkTarget.TODAY -> "today"
    DeepLinkTarget.RECORDS -> "records"
    DeepLinkTarget.EVENTS -> "events"
    DeepLinkTarget.ACHIEVEMENTS -> "achievements"
    DeepLinkTarget.ATTENDANCE -> "attendance"
    DeepLinkTarget.STATS -> "stats"
    DeepLinkTarget.STARTS -> "starts"
    DeepLinkTarget.WEIGH_IN -> "weigh-in"
    DeepLinkTarget.INBOX, DeepLinkTarget.PLANS, DeepLinkTarget.MORE -> "inbox"
}

/** Zakładka dolnej nawigacji zawodnika podświetlana dla bieżącej trasy. */
fun athleteTabFor(route: String?): String = when (route) {
    "today", "attendance" -> "today"
    "records" -> "records"
    "events" -> "events"
    "inbox" -> "inbox"
    else -> "profile"
}

/** Most między MainActivity (intent) a nawigacją Compose. */
object DeepLinkBus {
    private val _pending = MutableStateFlow<DeepLinkTarget?>(null)
    val pending: StateFlow<DeepLinkTarget?> = _pending
    private const val PREFS = "slav-deeplink"
    private const val KEY = "target"

    fun attach(context: Context) {
        if (_pending.value != null) return
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        val target = stored?.let { runCatching { DeepLinkTarget.valueOf(it) }.getOrNull() }
        if (target != null) _pending.value = target
    }

    fun publish(target: DeepLinkTarget?, context: Context? = null) {
        if (target != null) {
            _pending.value = target
            context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ?.edit()?.putString(KEY, target.name)?.apply()
        }
    }

    fun consume(context: Context? = null): DeepLinkTarget? {
        val target = _pending.value
        _pending.value = null
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.remove(KEY)?.apply()
        return target
    }
}
