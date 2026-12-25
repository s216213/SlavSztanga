package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.ScheduleItem

@Composable
internal fun ExerciseRestTimer(
    index: Int,
    model: TodayViewModel,
    item: ScheduleItem,
    draft: ItemDraft,
    currentSet: Int,
    restLeft: Int,
    restRunning: Boolean,
    restFinished: Boolean,
    onCurrentSetChange: (Int) -> Unit,
    onRestLeftChange: (Int) -> Unit,
    onRestRunningChange: (Boolean) -> Unit,
    onRestFinishedChange: (Boolean) -> Unit,
    onOpenExercise: (Int) -> Unit,
) {
    // Timer przerwy: duży okrąg odliczania, zielony stan końca
    // i przejście do następnej serii / ćwiczenia.
    if (item.restSeconds > 0) {
        val nextExerciseName = model.drafts.getOrNull(index + 1)?.item?.exerciseName
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (restFinished) successColor() else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val restProgress by animateFloatAsState(
                        targetValue = when {
                            restFinished -> 1f
                            item.restSeconds == 0 -> 0f
                            restLeft == 0 -> 0f
                            else -> 1f - restLeft.toFloat() / item.restSeconds.toFloat()
                        },
                        animationSpec = tween(950, easing = LinearEasing),
                        label = "restCircle",
                    )
                    CircularProgressIndicator(
                        progress = { restProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(190.dp),
                        color = if (restFinished) successColor() else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeWidth = 12.dp,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (restFinished) "KONIEC PRZERWY" else "PRZERWA",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (restFinished) successColor()
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val shown = if (restFinished) 0 else if (restLeft > 0) restLeft else item.restSeconds
                        Text(
                            "%02d:%02d".format(shown / 60, shown % 60),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 44.sp,
                            color = if (restFinished) successColor()
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "planowana ${item.restSeconds}s · wibracja i dźwięk na końcu",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (restFinished) {
                    Button(
                        onClick = {
                            onRestFinishedChange(false)
                            onRestLeftChange(0)
                            if (currentSet < draft.sets.size - 1) {
                                onCurrentSetChange(currentSet + 1)
                            } else if (index < model.drafts.size - 1) {
                                onOpenExercise(index + 1)
                            }
                        },
                        shape = Pill,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = successColor(),
                            contentColor = onSuccessColor(),
                        ),
                    ) {
                        Text(
                            if (currentSet < draft.sets.size - 1) {
                                "Rozpocznij następną serię"
                            } else {
                                "Rozpocznij następne ćwiczenie"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (restLeft == 0) onRestLeftChange(item.restSeconds)
                                onRestRunningChange(!restRunning)
                            },
                            shape = Pill,
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(
                                if (restRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null, modifier = Modifier.size(20.dp),
                            )
                            Text(
                                when {
                                    restRunning -> " Pauza"
                                    restLeft > 0 && restLeft < item.restSeconds -> " Wznów"
                                    else -> " Start przerwy"
                                },
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onRestRunningChange(false)
                                onRestLeftChange(0)
                                onRestFinishedChange(false)
                            },
                            shape = Pill,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(" Reset", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (nextExerciseName != null) {
                    Text(
                        "Następne: $nextExerciseName",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
