package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Po serii od razu następna seria albo ćwiczenie — bez timera przerwy
 * (w dwuboju się nie stosuje, usunięty w 1.9.49).
 */
@Composable
internal fun ExerciseNextStep(
    index: Int,
    model: TodayViewModel,
    draft: ItemDraft,
    currentSet: Int,
    onCurrentSetChange: (Int) -> Unit,
    onOpenExercise: (Int) -> Unit,
) {
    val nextExerciseName = model.drafts.getOrNull(index + 1)?.item?.exerciseName
    val hasNextSet = currentSet < draft.sets.size - 1
    if (!hasNextSet && nextExerciseName == null) return
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    if (hasNextSet) onCurrentSetChange(currentSet + 1)
                    else onOpenExercise(index + 1)
                },
                shape = Pill,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(
                    if (hasNextSet) "Następna seria" else "Następne ćwiczenie",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
            if (nextExerciseName != null) {
                Text(
                    "Następne ćwiczenie: $nextExerciseName",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
