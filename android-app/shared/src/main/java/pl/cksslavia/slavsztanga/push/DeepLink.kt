package pl.cksslavia.slavsztanga.push

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cel kliknięcia powiadomienia push w obu aplikacjach. */
enum class DeepLinkTarget { INBOX, TODAY, RECORDS, ACHIEVEMENTS, ATTENDANCE, PLANS, MORE, EVENTS }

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
            kind?.startsWith("event_") == true || entityType == "event" || link.startsWith("/events") ->
                DeepLinkTarget.EVENTS
            kind in setOf("plan_request", "presence", "wellbeing", "question", "announcement", "reminder", "test") ->
                DeepLinkTarget.INBOX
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

    fun publish(target: DeepLinkTarget?) {
        if (target != null) _pending.value = target
    }

    fun consume(): DeepLinkTarget? {
        val target = _pending.value
        _pending.value = null
        return target
    }
}
