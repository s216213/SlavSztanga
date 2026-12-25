package pl.cksslavia.slavsztanga.ui

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.cksslavia.slavsztanga.data.FeatureFlagParser
import pl.cksslavia.slavsztanga.widget.WidgetText

class DesignSystem20Test {

    @Test
    fun `tokeny maja wspolne nazwy ss`() {
        assertEquals("--ss-color-primary", SsTokens.names["colorPrimary"])
        assertEquals("--ss-radius-card", SsTokens.names["radiusCard"])
        assertTrue(SsTokens.names.values.all { it.startsWith("--ss-") })
    }

    @Test
    fun `dynamiczna czcionka naglowki rosna wolniej`() {
        assertEquals(24f, SsTypeScale.headline(24f, 1f), 0.01f)
        assertTrue(SsTypeScale.headline(24f, 2f) < SsTypeScale.body(24f, 2f))
        assertTrue(SsTypeScale.isLarge(1.3f))
        assertFalse(SsTypeScale.isLarge(1f))
    }

    @Test
    fun `wyszukiwanie bez ogonkow`() {
        assertTrue(ssMatchesSearch("wegrzyn", "Dawid Węgrzyn"))
        assertTrue(ssMatchesSearch("dawid weg", "Dawid Węgrzyn"))
        assertTrue(ssMatchesSearch("lodz", "Łódź"))
        assertFalse(ssMatchesSearch("kowal", "Dawid Węgrzyn"))
        assertTrue(ssMatchesSearch("", "cokolwiek"))
    }

    @Test
    fun `onboarding ma osobne kroki rol`() {
        assertEquals(3, ssOnboardingSteps(trainerApp = false).size)
        assertEquals(3, ssOnboardingSteps(trainerApp = true).size)
        assertTrue(ssOnboardingSteps(true).any { it.body.contains("T-7") })
    }

    @Test
    fun `widget plan i obecnosc`() {
        assertEquals(
            "Obecność dziś: obecny · seria 5",
            WidgetText.attendanceSummary(presentToday = true, streak = 5),
        )
        assertEquals(
            "Obecność dziś: brak oznaczenia",
            WidgetText.attendanceSummary(presentToday = null, streak = 0),
        )
    }

    @Test
    fun `flagi 2_0 parsowane z backendu`() {
        val flags = FeatureFlagParser.parse(
            JsonParser.parseString(
                """{"design_2_0":false,"quick_actions":false,""" +
                    """"competition_mode":true,"record_submissions":false}""",
            ),
        )
        assertFalse(flags.design20)
        assertFalse(flags.quickActions)
        assertTrue(flags.competitionMode)
        assertFalse(flags.recordSubmissions)
        assertTrue(flags.onboarding)
        assertTrue(flags.widgetAttendance)
    }

    @Test
    fun `dziewiec bojow osiem zglaszalnych`() {
        assertEquals(8, SS_SUBMITTABLE_LIFTS.size)
        assertFalse(SS_SUBMITTABLE_LIFTS.any { it.first == "total" })
    }
}
