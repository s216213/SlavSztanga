package pl.cksslavia.slavsztanga.data

import com.google.gson.Gson
import com.google.gson.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.push.NotificationDeepLink
import pl.cksslavia.slavsztanga.push.athleteRouteFor

class InsightsFlagsTest {
    private fun json(raw: String): JsonElement =
        Gson().fromJson(raw, JsonElement::class.java)

    @Test
    fun flagsFlatMapAndDefaults() {
        val flags = FeatureFlagParser.parse(
            json(
                """{"glass_default":true,"offline":false,"widget":false,
                   "maintenance_mode":true,"maintenance_message":"Wracamy o 18:00",
                   "stats":false,"start_history":false,"weigh_in_reminders":false,
                   "auto_absence":false,"new_look":false,"modals":false,
                   "rest_timer_background":false}""",
            ),
        )
        assertTrue(flags.glassDefault)
        assertFalse(flags.offline)
        assertFalse(flags.widget)
        assertTrue(flags.maintenanceMode)
        assertEquals("Wracamy o 18:00", flags.maintenanceMessage)
        assertFalse(flags.stats)
        assertFalse(flags.startHistory)
        assertFalse(flags.weighInReminders)
        assertFalse(flags.autoAbsence)
        assertFalse(flags.newLook)
        assertFalse(flags.modals)
        assertFalse(flags.restTimerBackground)
        assertFalse(flags.isEnabled("rest_timer_background"))
        // Brak klucza = dotychczasowe zachowanie.
        assertTrue(flags.clubRecordNotification)
        assertTrue(flags.weeklySummary)
        assertTrue(FeatureFlagParser.parse(json("{}")).restTimerBackground)
    }

    @Test
    fun flagsWrapperAndStringValues() {
        val flags = FeatureFlagParser.parse(
            json("""{"flags":{"offline":"false","glass_default":{"enabled":true},"custom_x":"off"}}"""),
        )
        assertFalse(flags.offline)
        assertTrue(flags.glassDefault)
        assertFalse(flags.isEnabled("custom_x"))
        assertTrue(flags.isEnabled("nieznana_flaga"))
        assertEquals(FeatureFlags(), FeatureFlagParser.parse(null))
    }

    @Test
    fun startsParseAttemptsAndTotal() {
        val starts = InsightsParser.parseStarts(
            json(
                """{"starts":[{"id":"1","date":"2026-07-05","competition":"Mistrzostwa",
                   "category":"65","snatch_attempts":[80,84,null],
                   "clean_and_jerk_attempts":[95,98],"body_weight_kg":64.5,"place":2}]}""",
            ),
        )
        assertEquals(1, starts.size)
        assertEquals(182.0, starts[0].total!!, 0.001)
        assertEquals(2, starts[0].place)
        assertEquals(64.5, starts[0].bodyWeightKg!!, 0.001)
    }

    @Test
    fun statsParseSeriesRecordsComparisons() {
        val stats = InsightsParser.parseStats(
            json(
                """{"summary":{"sinclair":277.5,"total_kg":182,"attendance_percent":90,"streak":5},
                   "series":{"sinclair":[{"date":"2026-06-01","value":260.0},
                                          {"date":"2026-07-01","value":277.5}],
                             "volume":[{"date":"2026-07-01","volume_kg":4200}]},
                   "records":{"snatch":84,"clean_and_jerk":98,"total":182},
                   "comparisons":[{"label":"club_average","value":240.0,"delta":37.5,"unit":"pkt"}]}""",
            ),
        )
        assertEquals(277.5, stats.currentSinclair!!, 0.001)
        assertEquals(2, stats.sinclair.size)
        assertEquals(4200.0, stats.volume[0].value, 0.001)
        assertEquals(3, stats.records.size)
        assertEquals(37.5, stats.comparisons[0].delta!!, 0.001)
        assertFalse(stats.isEmpty)
    }

    @Test
    fun weightCategoriesPzpc2026() {
        assertEquals(
            listOf("49", "53", "57", "61", "69", "77", "86", "+86"),
            WeightCategories.forAthlete("female", "2006-06-01", 2026),
        )
        assertEquals(
            listOf("60", "65", "70", "75", "85", "95", "110", "+110"),
            WeightCategories.forAthlete("male", "2000-06-01", 2026),
        )
        assertEquals(
            listOf("45", "49", "53", "57", "61", "69", "77", "+77"),
            WeightCategories.forAthlete("female", "2010-06-01", 2026),
        )
        assertEquals(
            listOf("55", "60", "65", "70", "75", "85", "95", "+95"),
            WeightCategories.forAthlete("male", "2009-06-01", 2026),
        )
        assertEquals(
            listOf("41", "45", "49", "53", "57", "61", "69", "+69"),
            WeightCategories.forAthlete("female", "2011-06-01", 2026),
        )
        assertEquals(
            listOf("51", "55", "60", "65", "70", "75", "85", "+85"),
            WeightCategories.forAthlete("male", "2012-06-01", 2026),
        )
        assertTrue(WeightCategories.forAthlete("female", null, 2026).contains("41"))
        assertFalse(WeightCategories.forAthlete("female", null, 2026).contains("51"))
    }

    @Test
    fun weighStatusVsCategory() {
        assertEquals(65.0, WeighLogic.categoryLimit("U20 M 65 kg")!!, 0.001)
        assertNull(WeighLogic.categoryLimit("+110"))
        assertEquals(
            WeighStatus.IN_CATEGORY,
            WeighLogic.assess(63.0, "65").status,
        )
        assertEquals(WeighStatus.CLOSE, WeighLogic.assess(64.6, "65").status)
        assertEquals(WeighStatus.OVER, WeighLogic.assess(65.4, "65").status)
        assertEquals(
            WeighStatus.IN_CATEGORY,
            WeighLogic.assess(120.0, "+110").status,
        )
        assertEquals(WeighStatus.NO_WEIGHT, WeighLogic.assess(null, "65").status)
    }

    @Test
    fun weighAndStatsDeepLinks() {
        assertEquals(
            DeepLinkTarget.WEIGH_IN,
            NotificationDeepLink.target("weigh_in_reminder", null, null),
        )
        assertEquals("weigh-in", athleteRouteFor(DeepLinkTarget.WEIGH_IN))
        assertEquals(
            DeepLinkTarget.STATS,
            NotificationDeepLink.target(null, null, "/stats"),
        )
        assertEquals(
            DeepLinkTarget.STARTS,
            NotificationDeepLink.target("competition_result", null, null),
        )
    }
}
