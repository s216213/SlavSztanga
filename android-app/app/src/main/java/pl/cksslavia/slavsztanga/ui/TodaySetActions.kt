package pl.cksslavia.slavsztanga.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.ConfirmBody
import pl.cksslavia.slavsztanga.data.PrCandidate
import pl.cksslavia.slavsztanga.util.adjustKg
import pl.cksslavia.slavsztanga.util.formatKgInput
import pl.cksslavia.slavsztanga.util.parseKg

/**
 * Edycja serii i potwierdzanie rekordów wydzielone z TodayViewModel
 * (limit ~500 linii na plik). Stan zostaje w TodayViewModel.
 */
internal fun TodayViewModel.step(item: Int, set: Int, steps: Int) {
    patchSet(item, set) { row ->
        row.copy(weightText = formatKgInput(adjustKg(parseKg(row.weightText) ?: 0.0, steps)))
    }
}

internal fun TodayViewModel.addSet(item: Int) {
    drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
    drafts = drafts.mapIndexed { index, draft ->
        if (index != item) draft
        else {
            val last = draft.sets.lastOrNull()
            draft.copy(
                sets = draft.sets + SetDraft(
                    last?.repsText ?: draft.item.reps.toString(),
                    last?.weightText ?: "",
                ),
            )
        }
    }
}

internal fun TodayViewModel.skipExercise(item: Int) {
    drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
    drafts = drafts.mapIndexed { index, draft ->
        if (index != item) draft
        else draft.copy(sets = draft.sets.map { it.copy(outcome = SetOutcome.SKIPPED) })
    }
}

internal fun TodayViewModel.patchSet(item: Int, set: Int, block: (SetDraft) -> SetDraft) {
    drafts.getOrNull(item)?.let { markEdited(it.item.itemId) }
    drafts = drafts.mapIndexed { index, draft ->
        if (index != item) draft
        else draft.copy(sets = draft.sets.mapIndexed { inner, row -> if (inner == set) block(row) else row })
    }
}


internal fun TodayViewModel.confirm(candidate: PrCandidate) {
    viewModelScope.launch {
        // Błąd sieci: kandydat zostaje na liście, nie znika cicho.
        runCatching { api.confirm(ConfirmBody(candidate.logSetId)) }
            .onSuccess { candidates = candidates.filter { it.logSetId != candidate.logSetId } }
            .onFailure { info = "Nie udało się potwierdzić rekordu. Sprawdź połączenie i spróbuj ponownie." }
    }
}
