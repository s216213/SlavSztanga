package pl.cksslavia.slavsztanga.trener

import pl.cksslavia.slavsztanga.util.parseKg
import kotlin.math.ceil

/**
 * Czysta logika kreatora planów (bez Compose i sieci), żeby dało się ją
 * testować jednostkowo: walidacja pozycji, limity procentów jak w webie
 * i backendzie, przeliczanie % rekordu na kg oraz kolejność ćwiczeń.
 */

data class DraftItem(
    val key: String,
    val exerciseId: String,
    val exerciseName: String,
    val category: String = "",
    val recordLift: String? = null,
    val sets: String = "3",
    val reps: String = "3",
    val loadType: String = "percent",
    val loadValue: String = "70",
    val percentBasis: String? = null,
    val percentExerciseId: String? = null,
    val percentExerciseName: String? = null,
    val percentExerciseRecordLift: String? = null,
    val restSeconds: String = "120",
    val notes: String = "",
    val tempo: String = "",
    val complexKey: String = "",
    val setLoads: List<Double> = emptyList(),
    val setLoadTypes: List<String> = emptyList(),
    val setReps: List<Int> = emptyList(),
    /** Sekcja planu dnia: "warmup" albo "main". */
    val section: String = "main",
) {
    /** Czy procent odnosi się do tego samego ćwiczenia (limit 110%). */
    val sameExercisePercent: Boolean
        get() = percentExerciseId == null || percentExerciseId == exerciseId

    /** Baza rekordu do przeliczenia kg: źródło procentu albo rekord ćwiczenia. */
    val effectiveBasis: String?
        get() = percentExerciseRecordLift ?: percentBasis ?: recordLift
}

data class ItemErrors(
    val sets: String? = null,
    val reps: String? = null,
    val load: String? = null,
    val rest: String? = null,
) {
    val hasErrors: Boolean get() = sets != null || reps != null || load != null || rest != null
}

object PlanEditorLogic {
    const val MAX_ITEMS = 40
    const val PERCENT_MIN = 30.0
    const val PERCENT_MAX_SAME = 110.0
    const val PERCENT_MAX_OTHER = 200.0
    const val KG_MAX = 500.0

    fun percentMax(sameExercise: Boolean): Double =
        if (sameExercise) PERCENT_MAX_SAME else PERCENT_MAX_OTHER

    /** Pełne kg, zawsze w górę — tak samo jak backend (ceil_kg). */
    fun ceilKg(value: Double): Double = ceil(value)

    /**
     * Przelicza obciążenie pozycji na kg dla zawodnika o podanych rekordach
     * (klucze: snatch, clean_and_jerk, back_squat, front_squat, deadlift).
     * Zwraca null, gdy brakuje rekordu źródłowego albo wartość jest niepoprawna
     * — nigdy NaN ani ciche 0.
     */
    fun resolvedKg(item: DraftItem, records: Map<String, Double>): Double? {
        val value = parseKg(item.loadValue) ?: return null
        return when (item.loadType) {
            "kg" -> value.takeIf { it > 0.0 }
            "percent" -> {
                val basis = item.effectiveBasis ?: return null
                val record = records[basis] ?: return null
                ceilKg(record * value / 100.0)
            }
            else -> null
        }
    }

    fun validateItem(item: DraftItem): ItemErrors {
        val sets = item.sets.trim().toIntOrNull()
        val reps = item.reps.trim().toIntOrNull()
        val rest = item.restSeconds.trim().toIntOrNull()
        val load = parseKg(item.loadValue)
        val loadError = when {
            load == null -> "Wpisz liczbę, np. 70 albo 62,5"
            item.loadType == "percent" && load < PERCENT_MIN ->
                "Procent ma być od ${PERCENT_MIN.toInt()} w górę"
            item.loadType == "percent" && load > percentMax(item.sameExercisePercent) ->
                if (item.sameExercisePercent) {
                    "Maks. ${PERCENT_MAX_SAME.toInt()}% tego ćwiczenia — powyżej ustaw inne ćwiczenie źródłowe"
                } else {
                    "Maks. ${PERCENT_MAX_OTHER.toInt()}% innego ćwiczenia"
                }
            item.loadType == "kg" && (load <= 0.0 || load > KG_MAX) ->
                "Obciążenie ma być od 0 do ${KG_MAX.toInt()} kg"
            item.loadType == "percent" && item.effectiveBasis == null ->
                "Wybierz ćwiczenie źródłowe z rekordem albo bazę procentu"
            else -> null
        }
        val setLoadError = when {
            item.setLoads.isEmpty() -> null
            sets == null || item.setLoads.size != sets ->
                "Osobny ciężar: ustaw wartość dla każdej serii"
            item.setLoads.withIndex().any { (index, value) ->
                if ((item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent") {
                    value < PERCENT_MIN || value > percentMax(item.sameExercisePercent)
                } else {
                    value <= 0.0 || value > KG_MAX
                }
            } -> "Ciężar serii: procent ${PERCENT_MIN.toInt()}–${percentMax(item.sameExercisePercent).toInt()}% albo kg do ${KG_MAX.toInt()}"
            else -> null
        }
        return ItemErrors(
            sets = if (sets == null || sets !in 1..50) "Serie: 1–50" else null,
            reps = if (reps == null || reps !in 1..100) "Powtórzenia: 1–100" else null,
            load = loadError ?: setLoadError,
            rest = if (rest == null || rest !in 0..3600) "Przerwa: 0–3600 s" else null,
        )
    }

    fun validatePlan(name: String, items: List<DraftItem>): String? = when {
        name.trim().length < 2 -> "Nazwa planu ma mieć co najmniej 2 znaki"
        name.trim().length > 120 -> "Nazwa planu może mieć do 120 znaków"
        items.isEmpty() -> "Dodaj co najmniej jedno ćwiczenie"
        items.size > MAX_ITEMS -> "Plan może mieć do $MAX_ITEMS ćwiczeń"
        items.any { validateItem(it).hasErrors } -> "Popraw zaznaczone pola ćwiczeń"
        else -> null
    }

    /** Przenosi element listy; indeksy poza zakresem są przycinane. */
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (list.isEmpty() || from !in list.indices) return list
        val target = to.coerceIn(0, list.lastIndex)
        if (from == target) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(target, item)
        return mutable
    }

    /** Szablon tygodnia: 1–7 dni, bez duplikatów, dni 1 (pon) – 7 (niedz). */
    fun validateWeekTemplate(name: String, days: Map<Int, String>): String? = when {
        name.trim().length < 2 -> "Nazwa szablonu ma mieć co najmniej 2 znaki"
        name.trim().length > 80 -> "Nazwa szablonu może mieć do 80 znaków"
        days.isEmpty() -> "Wybierz plan co najmniej na jeden dzień tygodnia"
        days.size > 7 -> "Szablon tygodnia ma od 1 do 7 dni"
        days.keys.any { it !in 1..7 } -> "Dzień tygodnia to liczba 1–7"
        else -> null
    }

    /** Włącza osobny ciężar każdej serii, startując od wspólnego obciążenia. */
    fun enableSetLoads(item: DraftItem): DraftItem {
        val sets = item.sets.trim().toIntOrNull()?.coerceIn(1, 50) ?: 1
        val base = parseKg(item.loadValue) ?: if (item.loadType == "percent") 70.0 else 20.0
        val current = item.setLoads
        return item.copy(
            setLoads = List(sets) { index -> current.getOrNull(index) ?: base },
            setLoadTypes = List(sets) { index -> item.setLoadTypes.getOrNull(index) ?: item.loadType },
            setReps = List(sets) { index -> item.setReps.getOrNull(index) ?: item.reps.trim().toIntOrNull() ?: 1 },
        )
    }

    /** Dopasowuje listę ciężarów serii do nowej liczby serii. */
    fun resizeSetLoads(item: DraftItem, sets: Int): DraftItem {
        if (item.setLoads.isEmpty()) return item
        val base = item.setLoads.lastOrNull() ?: parseKg(item.loadValue) ?: 70.0
        return item.copy(setLoads = List(sets.coerceIn(1, 50)) { item.setLoads.getOrNull(it) ?: base }, setLoadTypes = List(sets.coerceIn(1, 50)) { item.setLoadTypes.getOrNull(it) ?: item.loadType }, setReps = List(sets.coerceIn(1, 50)) { item.setReps.getOrNull(it) ?: item.reps.trim().toIntOrNull() ?: 1 })
    }

    fun loadLabel(item: DraftItem): String {
        if (item.setLoads.isNotEmpty()) {
            val values = item.setLoads.withIndex().joinToString(" / ") { (index, value) ->
                if ((item.setLoadTypes.getOrNull(index) ?: item.loadType) == "percent") "${formatNumber(value)}%" else "${formatNumber(value)} kg"
            }
            val unit = ""
            val source = item.percentExerciseName
            return if (item.loadType == "percent" && source != null && !item.sameExercisePercent) {
                "$values$unit · $source"
            } else {
                "$values$unit"
            }
        }
        val value = parseKg(item.loadValue)
        return when (item.loadType) {
            "percent" -> {
                val pct = value?.let { formatNumber(it) } ?: item.loadValue
                val source = item.percentExerciseName
                if (source != null && !item.sameExercisePercent) "$pct% · $source" else "$pct%"
            }
            else -> value?.let { "${formatNumber(it)} kg" } ?: "${item.loadValue} kg"
        }
    }

    fun formatNumber(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.').replace('.', ',')

    fun liftLabel(lift: String?): String = when (lift) {
        "snatch" -> "Rwanie"
        "clean_and_jerk" -> "Podrzut"
        "back_squat" -> "Przysiad tylny"
        "front_squat" -> "Przysiad przedni"
        "deadlift" -> "Martwy ciąg"
        else -> "Rekord"
    }

    fun categoryLabel(category: String): String = when (category) {
        "rwanie" -> "Rwanie"
        "podrzut" -> "Podrzut"
        "przysiad" -> "Przysiad"
        "ciag" -> "Ciągi"
        "wyciskanie" -> "Wyciskanie"
        "akcesoria" -> "Akcesoria"
        else -> category.replaceFirstChar { it.uppercase() }
    }

    val categories = listOf("rwanie", "podrzut", "przysiad", "ciag", "wyciskanie", "akcesoria")
    val recordLifts = listOf("snatch", "clean_and_jerk", "back_squat", "front_squat", "deadlift")
    val weekDayNames = listOf(
        "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota", "Niedziela",
    )
}
