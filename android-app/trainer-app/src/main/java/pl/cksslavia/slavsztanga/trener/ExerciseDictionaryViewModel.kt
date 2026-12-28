package pl.cksslavia.slavsztanga.trener

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ApiErrors
import retrofit2.HttpException
import javax.inject.Inject

/** Kategorie ćwiczeń zgodne z walidacją backendu (validate::CATEGORIES). */
internal val exerciseCategories = listOf(
    "rwanie" to "Rwanie",
    "podrzut" to "Podrzut",
    "przysiad" to "Przysiad",
    "ciag" to "Ciąg",
    "wyciskanie" to "Wyciskanie",
    "akcesoria" to "Akcesoria",
)

/** Bazy procentu rekordu zgodne z backendem (validate::RECORD_LIFTS). */
internal val recordLifts = listOf(
    "snatch" to "Rwanie",
    "clean_and_jerk" to "Podrzut",
    "back_squat" to "Przysiad tylny",
    "front_squat" to "Przysiad przedni",
    "deadlift" to "Martwy ciąg",
)

internal fun categoryLabel(category: String): String =
    exerciseCategories.firstOrNull { it.first == category }?.second ?: category

internal fun recordLiftLabel(lift: String?): String? =
    recordLifts.firstOrNull { it.first == lift }?.second

/**
 * Słownik ćwiczeń trenera: pełne CRUD przez /exercises i /tags.
 * Usunięcie ćwiczenia używanego w planach/dzienniku backend odrzuca
 * 409 z komunikatem — pokazujemy go i proponujemy archiwizację.
 */
@HiltViewModel
class ExerciseDictionaryViewModel @Inject constructor(
    private val api: TrainerApi,
) : ViewModel() {
    var exercises by mutableStateOf<List<ExerciseRow>>(emptyList())
    var tags by mutableStateOf<List<TagRow>>(emptyList())
    var loading by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var messageIsError by mutableStateOf(false)
    /** Ćwiczenie, którego trwałe usunięcie odrzucono (409) — oferta archiwizacji. */
    var deleteConflict by mutableStateOf<ExerciseRow?>(null)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (exercises.isEmpty()) loading = true
            try {
                exercises = api.exercises(includeArchived = true)
                runCatching { api.tags(includeArchived = true) }
                    .onSuccess { tags = it }
                    .onFailure {
                        show("Nie udało się wczytać tagów — pokazuję poprzednie dane.", error = true)
                    }
            } catch (e: Exception) {
                show(ApiErrors.message(e, "Nie udało się wczytać słownika."), error = true)
            } finally {
                loading = false
            }
        }
    }

    private fun show(text: String, error: Boolean = false) {
        message = text
        messageIsError = error
    }

    fun dismissMessage() {
        message = null
        deleteConflict = null
    }

    /** Zapis ćwiczenia; true = zamknięcie arkusza formularza. */
    suspend fun saveExercise(
        id: String?,
        name: String,
        description: String,
        category: String,
        videoUrl: String,
        recordLift: String?,
        tagIds: List<String>,
    ): Boolean {
        if (busy) return false
        busy = true
        return try {
            val body = JsonObject().apply {
                addProperty("name", name.trim())
                addProperty("description", description.trim())
                addProperty("category", category)
                if (videoUrl.isBlank()) add("video_url", JsonNull.INSTANCE)
                else addProperty("video_url", videoUrl.trim())
                if (recordLift == null) add("record_lift", JsonNull.INSTANCE)
                else addProperty("record_lift", recordLift)
                add("tag_ids", JsonArray().apply { tagIds.forEach { add(it) } })
            }
            if (id == null) api.createExercise(body) else api.patchExercise(id, body)
            show(if (id == null) "Ćwiczenie dodane do słownika." else "Ćwiczenie zapisane.")
            refresh()
            true
        } catch (e: Exception) {
            show(ApiErrors.message(e, "Nie udało się zapisać ćwiczenia."), error = true)
            false
        } finally {
            busy = false
        }
    }

    fun archiveExercise(row: ExerciseRow) = act("Ćwiczenie „${row.name}” zarchiwizowane.") {
        api.archiveExercise(row.id)
    }

    fun restoreExercise(row: ExerciseRow) = act("Ćwiczenie „${row.name}” przywrócone.") {
        api.restoreExercise(row.id)
    }

    /** Trwałe usunięcie; 409 = używane — komunikat serwera + oferta archiwizacji. */
    fun deleteExercise(row: ExerciseRow) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                api.deleteExercise(row.id)
                show("Ćwiczenie „${row.name}” usunięte na stałe.")
                deleteConflict = null
                refresh()
            } catch (e: HttpException) {
                if (e.code() == 409) {
                    deleteConflict = row
                    show(ApiErrors.message(e), error = true)
                } else {
                    show(ApiErrors.message(e, "Nie udało się usunąć ćwiczenia."), error = true)
                }
            } catch (e: Exception) {
                show(ApiErrors.message(e, "Nie udało się usunąć ćwiczenia."), error = true)
            } finally {
                busy = false
            }
        }
    }

    /** Nowy tag z formularza ćwiczenia; zwraca utworzony tag albo null. */
    suspend fun createTag(name: String): TagRow? {
        if (busy) return null
        busy = true
        return try {
            val tag = api.createTag(TagBody(name.trim()))
            tags = (tags + tag).sortedBy { it.name.lowercase() }
            show("Tag „${tag.name}” dodany.")
            tag
        } catch (e: Exception) {
            show(ApiErrors.message(e, "Nie udało się dodać tagu."), error = true)
            null
        } finally {
            busy = false
        }
    }

    suspend fun renameTag(id: String, name: String): Boolean {
        if (busy) return false
        busy = true
        return try {
            api.patchTag(id, TagBody(name.trim()))
            show("Tag zapisany.")
            refresh()
            true
        } catch (e: Exception) {
            show(ApiErrors.message(e, "Nie udało się zapisać tagu."), error = true)
            false
        } finally {
            busy = false
        }
    }

    fun archiveTag(row: TagRow) = act("Tag „${row.name}” zarchiwizowany.") {
        api.archiveTag(row.id)
    }

    fun restoreTag(row: TagRow) = act("Tag „${row.name}” przywrócony.") {
        api.restoreTag(row.id)
    }

    private fun act(ok: String, block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
                show(ok)
                deleteConflict = null
                refresh()
            } catch (e: Exception) {
                show(ApiErrors.message(e), error = true)
            } finally {
                busy = false
            }
        }
    }
}
