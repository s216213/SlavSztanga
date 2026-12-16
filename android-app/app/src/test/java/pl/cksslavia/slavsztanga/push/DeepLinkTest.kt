package pl.cksslavia.slavsztanga.push

import org.junit.Assert.assertEquals
import org.junit.Test

class DeepLinkTest {
    @Test
    fun planRequestGoesToInbox() {
        assertEquals(
            DeepLinkTarget.INBOX,
            NotificationDeepLink.target("plan_request", "athlete", "/athletes/123"),
        )
    }

    @Test
    fun newPlanGoesToToday() {
        assertEquals(
            DeepLinkTarget.TODAY,
            NotificationDeepLink.target("plan", "plan_assignment", "/today?date=2026-12-16"),
        )
        assertEquals(
            DeepLinkTarget.TODAY,
            NotificationDeepLink.target("plan_tomorrow", "plan_assignment", "/today?date=2026-12-17"),
        )
    }

    @Test
    fun achievementAndCommentTargets() {
        assertEquals(
            DeepLinkTarget.ACHIEVEMENTS,
            NotificationDeepLink.target("achievement", "achievement", "/achievements"),
        )
        assertEquals(
            DeepLinkTarget.INBOX,
            NotificationDeepLink.target("comment", "workout_log", "/history/abc"),
        )
        assertEquals(
            DeepLinkTarget.INBOX,
            NotificationDeepLink.target("announcement", "schedule", "/today?date=2026-12-16"),
        )
    }

    @Test
    fun eventNotificationsGoToEvents() {
        assertEquals(
            DeepLinkTarget.EVENTS,
            NotificationDeepLink.target("event_new", "event", "/events/abc"),
        )
        assertEquals(
            DeepLinkTarget.EVENTS,
            NotificationDeepLink.target("event_result", "event", "/events/abc"),
        )
        assertEquals(
            DeepLinkTarget.EVENTS,
            NotificationDeepLink.target("event_confirmation", "event", "/events/abc"),
        )
    }

    @Test
    fun unknownFallsBackToInbox() {
        assertEquals(DeepLinkTarget.INBOX, NotificationDeepLink.target(null, null, null))
        assertEquals(DeepLinkTarget.INBOX, NotificationDeepLink.target("test", null, ""))
    }

    @Test
    fun athleteRoutesAndTabs() {
        assertEquals("today", athleteRouteFor(DeepLinkTarget.TODAY))
        assertEquals("records", athleteRouteFor(DeepLinkTarget.RECORDS))
        assertEquals("events", athleteRouteFor(DeepLinkTarget.EVENTS))
        assertEquals("inbox", athleteRouteFor(DeepLinkTarget.INBOX))
        assertEquals("achievements", athleteRouteFor(DeepLinkTarget.ACHIEVEMENTS))
        assertEquals("attendance", athleteRouteFor(DeepLinkTarget.ATTENDANCE))
        // Zakładka podświetlana dla tras podrzędnych i nieznanych.
        assertEquals("today", athleteTabFor("attendance"))
        assertEquals("profile", athleteTabFor("achievements"))
        assertEquals("profile", athleteTabFor("history"))
        assertEquals("events", athleteTabFor("events"))
        assertEquals("inbox", athleteTabFor("inbox"))
        assertEquals("profile", athleteTabFor(null))
    }
}
