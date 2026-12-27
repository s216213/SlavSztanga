package pl.cksslavia.slavsztanga.trener

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanEditorLogicTest {
    private fun item(
        loadType: String = "percent",
        loadValue: String = "80",
        exerciseId: String = "snatch-ex",
        recordLift: String? = "snatch",
        percentExerciseId: String? = null,
        percentExerciseRecordLift: String? = null,
        sets: String = "3",
        reps: String = "3",
        rest: String = "120",
    ) = DraftItem(
        key = "k1",
        exerciseId = exerciseId,
        exerciseName = "Rwanie",
        recordLift = recordLift,
        sets = sets,
        reps = reps,
        loadType = loadType,
        loadValue = loadValue,
        percentExerciseId = percentExerciseId,
        percentExerciseName = percentExerciseId?.let { "Ciąg rwaniowy" },
        percentExerciseRecordLift = percentExerciseRecordLift,
        restSeconds = rest,
    )

    @Test
    fun percentOfOwnRecordCeilsToWholeKg() {
        // 80% z 84 kg = 67,2 -> 68 kg, pełne kg zawsze w górę.
        assertEquals(68.0, PlanEditorLogic.resolvedKg(item(), mapOf("snatch" to 84.0))!!, 0.001)
    }

    @Test
    fun percentOfOtherExerciseUsesSourceRecord() {
        val pulls = item(
            loadValue = "150",
            exerciseId = "pull-ex",
            recordLift = null,
            percentExerciseId = "snatch-ex",
            percentExerciseRecordLift = "snatch",
        )
        assertEquals(126.0, PlanEditorLogic.resolvedKg(pulls, mapOf("snatch" to 84.0))!!, 0.001)
    }

    @Test
    fun missingRecordGivesNullNotZeroOrNaN() {
        assertNull(PlanEditorLogic.resolvedKg(item(), emptyMap()))
        assertNull(PlanEditorLogic.resolvedKg(item(loadValue = "abc"), mapOf("snatch" to 84.0)))
        assertNull(PlanEditorLogic.resolvedKg(item(loadValue = ""), mapOf("snatch" to 84.0)))
    }

    @Test
    fun kgLoadPassesThrough() {
        assertEquals(
            62.5,
            PlanEditorLogic.resolvedKg(item(loadType = "kg", loadValue = "62,5"), emptyMap())!!,
            0.001,
        )
    }

    @Test
    fun percentLimitsMatchBackend() {
        assertTrue(PlanEditorLogic.validateItem(item(loadValue = "110")).load == null)
        assertTrue(PlanEditorLogic.validateItem(item(loadValue = "111")).load != null)
        assertTrue(PlanEditorLogic.validateItem(item(loadValue = "29")).load != null)
        val other = item(
            loadValue = "200",
            exerciseId = "pull-ex",
            recordLift = null,
            percentExerciseId = "snatch-ex",
            percentExerciseRecordLift = "snatch",
        )
        assertTrue(PlanEditorLogic.validateItem(other).load == null)
        assertTrue(
            PlanEditorLogic.validateItem(other.copy(loadValue = "201")).load != null,
        )
    }

    @Test
    fun validationCatchesBadNumbersInline() {
        val errors = PlanEditorLogic.validateItem(
            item(sets = "-5", reps = "abc", rest = "9999", loadValue = "NaN"),
        )
        assertTrue(errors.sets != null)
        assertTrue(errors.reps != null)
        assertTrue(errors.rest != null)
        assertTrue(errors.load != null)
    }

    @Test
    fun planValidationRequiresNameAndItems() {
        assertTrue(PlanEditorLogic.validatePlan("", listOf(item())) != null)
        assertTrue(PlanEditorLogic.validatePlan("Plan A", emptyList()) != null)
        assertNull(PlanEditorLogic.validatePlan("Plan A", listOf(item())))
    }

    @Test
    fun moveReordersAndClamps() {
        assertEquals(listOf("b", "c", "a"), PlanEditorLogic.move(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), PlanEditorLogic.move(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b", "c"), PlanEditorLogic.move(listOf("a", "b", "c"), 1, 1))
        assertEquals(listOf("b", "c", "a"), PlanEditorLogic.move(listOf("a", "b", "c"), 0, 99))
        assertEquals(emptyList<String>(), PlanEditorLogic.move(emptyList<String>(), 0, 1))
    }

    @Test
    fun weekTemplateValidation() {
        assertNull(PlanEditorLogic.validateWeekTemplate("Tydzień A", mapOf(1 to "p1", 3 to "p2", 5 to "p3")))
        assertTrue(PlanEditorLogic.validateWeekTemplate("Tydzień A", emptyMap()) != null)
        assertTrue(PlanEditorLogic.validateWeekTemplate("T", mapOf(1 to "p1")) != null)
        assertTrue(PlanEditorLogic.validateWeekTemplate("Tydzień A", mapOf(8 to "p1")) != null)
    }
    @Test
    fun perSetLoadsEnableResizeAndValidate() {
        val enabled = PlanEditorLogic.enableSetLoads(item(sets = "3", loadValue = "70"))
        assertEquals(listOf(70.0, 70.0, 70.0), enabled.setLoads)
        val custom = enabled.copy(setLoads = listOf(65.0, 70.0, 75.0))
        assertNull(PlanEditorLogic.validateItem(custom).load)
        // Mieszane serie kg/%: każda seria ma własną jednostkę w etykiecie.
        assertEquals("65% / 70% / 75%", PlanEditorLogic.loadLabel(custom))
        assertEquals(
            "65% / 70 kg / 75%",
            PlanEditorLogic.loadLabel(
                custom.copy(setLoadTypes = listOf("percent", "kg", "percent")),
            ),
        )
        assertEquals(
            listOf(65.0, 70.0, 75.0, 75.0),
            PlanEditorLogic.resizeSetLoads(custom, 4).setLoads,
        )
        assertTrue(
            PlanEditorLogic.validateItem(custom.copy(setLoads = listOf(65.0, 70.0))).load != null,
        )
        assertTrue(
            PlanEditorLogic.validateItem(custom.copy(setLoads = listOf(65.0, 70.0, 111.0))).load != null,
        )
        val kg = item(loadType = "kg", loadValue = "60").copy(setLoads = listOf(50.0, 55.0, 60.0))
        assertNull(PlanEditorLogic.validateItem(kg).load)
        assertEquals("50 kg / 55 kg / 60 kg", PlanEditorLogic.loadLabel(kg))
    }
}
