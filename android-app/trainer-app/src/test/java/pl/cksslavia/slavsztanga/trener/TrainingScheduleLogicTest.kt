package pl.cksslavia.slavsztanga.trener

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingScheduleLogicTest {
    @Test
    fun weekdayLabelsArePolishMondayToSunday() {
        assertEquals("Poniedziałek", TrainingScheduleLogic.weekdayLabel(1))
        assertEquals("Środa", TrainingScheduleLogic.weekdayLabel(3))
        assertEquals("Niedziela", TrainingScheduleLogic.weekdayLabel(7))
        assertEquals("Ndz", TrainingScheduleLogic.weekdayShortLabel(7))
    }

    @Test
    fun normalizeTimePadsHourAndRejectsInvalid() {
        assertEquals("09:05", TrainingScheduleLogic.normalizeTime("9:05"))
        assertEquals("15:00", TrainingScheduleLogic.normalizeTime(" 15:00 "))
        assertNull(TrainingScheduleLogic.normalizeTime("24:00"))
        assertNull(TrainingScheduleLogic.normalizeTime("15:60"))
        assertNull(TrainingScheduleLogic.normalizeTime("15"))
        assertNull(TrainingScheduleLogic.normalizeTime("abc"))
        assertEquals("15:00", TrainingScheduleLogic.displayTime("15:00:00"))
    }

    @Test
    fun validateReturnsPolishErrors() {
        assertEquals(
            "Wybierz klub.",
            TrainingScheduleLogic.validate(null, null, 1, "15:00", "18:00"),
        )
        assertEquals(
            "Wybrana grupa nie należy do wybranego klubu.",
            TrainingScheduleLogic.validate("club-1", "club-2", 1, "15:00", "18:00"),
        )
        assertEquals(
            "Wybierz dzień tygodnia.",
            TrainingScheduleLogic.validate("club-1", null, 8, "15:00", "18:00"),
        )
        assertEquals(
            "Godzina rozpoczęcia musi mieć format GG:MM, np. 15:00.",
            TrainingScheduleLogic.validate("club-1", null, 1, "15", "18:00"),
        )
        assertEquals(
            "Godzina zakończenia musi mieć format GG:MM, np. 18:00.",
            TrainingScheduleLogic.validate("club-1", null, 1, "15:00", "18:99"),
        )
        assertEquals(
            "Godzina zakończenia musi być późniejsza niż godzina rozpoczęcia.",
            TrainingScheduleLogic.validate("club-1", null, 1, "18:00", "18:00"),
        )
        assertNull(TrainingScheduleLogic.validate("club-1", "club-1", 5, "15:00", "18:00"))
        assertNull(TrainingScheduleLogic.validate("club-1", null, 5, "9:00", "11:30"))
    }

    @Test
    fun parseListAcceptsBareArrayAndWrapperAndSorts() {
        val bare = JsonParser.parseString(
            """
            [
              {"id":"b","club_id":"c1","group_id":null,"weekday":3,
               "start_time":"15:00","end_time":"18:00","active":true},
              {"id":"a","club_id":"c1","group_id":"g1","weekday":1,
               "start_time":"16:00","end_time":"19:00","active":false}
            ]
            """.trimIndent(),
        )
        val entries = TrainingScheduleLogic.parseList(bare)
        assertEquals(listOf("a", "b"), entries.map { it.id })
        assertEquals("g1", entries[0].groupId)
        assertEquals(false, entries[0].active)
        assertNull(entries[1].groupId)

        val wrapped = JsonParser.parseString(
            """{"entries":[{"id":"x","club_id":"c1","weekday":5,
               "start_time":"15:00","end_time":"18:00"}]}""",
        )
        val wrappedEntries = TrainingScheduleLogic.parseList(wrapped)
        assertEquals(1, wrappedEntries.size)
        // Brak active w odpowiedzi = termin aktywny, brak group_id = cały klub.
        assertTrue(wrappedEntries[0].active)
        assertNull(wrappedEntries[0].groupId)
    }

    @Test
    fun bodyJsonKeepsExplicitNullGroupForWholeClub() {
        val json = TrainingScheduleBody(
            clubId = "c1",
            groupId = null,
            weekday = 1,
            startTime = "15:00",
            endTime = "18:00",
            active = true,
        ).toJsonObject()
        assertTrue(json.has("group_id"))
        assertTrue(json.get("group_id").isJsonNull)
        assertEquals("c1", json.get("club_id").asString)
        assertEquals(1, json.get("weekday").asInt)
        assertEquals("15:00", json.get("start_time").asString)
        assertEquals("18:00", json.get("end_time").asString)
        assertTrue(json.get("active").asBoolean)
    }
}
