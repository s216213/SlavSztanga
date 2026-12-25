package pl.cksslavia.slavsztanga.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.ScheduleItem
import java.util.Locale

internal fun loadLine(item: ScheduleItem): String {
    val load = if (item.loadType == "percent") {
        val base = item.sourceName?.let { "${item.loadValue.toInt()}% $it" } ?: "${item.loadValue.toInt()}% 1RM"
        val kg = item.resolvedKg?.let { value ->
            val text = if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)
            " = $text kg"
        } ?: " · brak rekordu źródłowego"
        base + kg
    } else {
        "${item.loadValue} kg"
    }
    val rest = if (item.restSeconds > 0) " · przerwa ${item.restSeconds}s" else ""
    return "${item.sets} × ${item.reps} · $load$rest"
}

internal fun signalRest(context: Context) {
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    if (vibrator != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(400)
        }
    }
    val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
    tone.release()
}

@Composable
internal fun SkeletonBlock(height: Dp = 88.dp) {
    val reducedMotion = rememberReducedMotion()
    val alpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val pulse by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
            label = "skeletonAlpha",
        )
        pulse
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
        modifier = Modifier.fillMaxWidth().height(height),
    ) {}
}

@Composable
internal fun SkeletonList() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SkeletonBlock(72.dp)
        SkeletonBlock(88.dp)
        SkeletonBlock(64.dp)
    }
}

private data class Plate(val kg: Double, val color: Color, val heightFraction: Float)

private fun platesPerSide(targetKg: Double, barKg: Double = 20.0): List<Plate> {
    var remaining = ((targetKg - barKg) / 2.0).coerceAtLeast(0.0)
    val catalog = listOf(
        Plate(25.0, Color(0xFFD32F2F), 1.0f),
        Plate(20.0, Color(0xFF1565C0), 0.95f),
        Plate(15.0, Color(0xFFF9A825), 0.88f),
        Plate(10.0, Color(0xFF2E7D32), 0.78f),
        Plate(5.0, Color(0xFFECEFF1), 0.62f),
        Plate(2.5, Color(0xFFD32F2F), 0.5f),
        Plate(1.25, Color(0xFF90A4AE), 0.42f),
        Plate(0.5, Color(0xFFB0BEC5), 0.36f),
    )
    val result = mutableListOf<Plate>()
    for (plate in catalog) {
        while (remaining + 0.001 >= plate.kg && result.size < 8) {
            result += plate
            remaining -= plate.kg
        }
    }
    return result
}

@Composable
internal fun BarbellPlates(targetKg: Double?) {
    if (targetKg == null || targetKg <= 0.0) return
    val plates = remember(targetKg) { platesPerSide(targetKg) }
    val barColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {}) {
            val centerY = size.height / 2f
            val barHeight = 7f
            drawRect(barColor, topLeft = Offset(0f, centerY - barHeight / 2f), size = Size(size.width, barHeight))
            val plateWidth = 13f
            val gap = 3f
            val totalPlatesWidth = plates.size * (plateWidth + gap)
            var leftX = size.width / 2f - 34f - totalPlatesWidth
            var rightX = size.width / 2f + 34f
            plates.forEach { plate ->
                val h = size.height * plate.heightFraction
                drawRect(plate.color, topLeft = Offset(leftX, centerY - h / 2f), size = Size(plateWidth, h))
                drawRect(plate.color, topLeft = Offset(rightX, centerY - h / 2f), size = Size(plateWidth, h))
                leftX += plateWidth + gap
                rightX += plateWidth + gap
            }
            // Gryf w środku
            drawRect(barColor.copy(alpha = 0.55f), topLeft = Offset(size.width / 2f - 34f, centerY - 11f), size = Size(68f, 22f))
        }
        Text(
            if (plates.isEmpty()) {
                "Sam gryf 20 kg · cel ${kgText(targetKg)}"
            } else {
                "Gryf 20 kg + na stronę: " + plates.joinToString(" + ") {
                    if (it.kg % 1.0 == 0.0) it.kg.toInt().toString() else String.format(Locale("pl"), "%.2f", it.kg).trimEnd('0').trimEnd(',')
                } + " kg · razem ${kgText(targetKg)}"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun OutcomeSelector(outcome: SetOutcome, onSelect: (SetOutcome) -> Unit) {
    val options = listOf(
        Triple(SetOutcome.SUCCESS, "Udana", successColor()),
        Triple(SetOutcome.FAILED, "Nieudana", MaterialTheme.colorScheme.primary),
        Triple(SetOutcome.SKIPPED, "Pominięta", MaterialTheme.colorScheme.onSurfaceVariant),
    )
    Surface(shape = Pill, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, label, color) ->
                val selected = outcome == value
                Surface(
                    shape = Pill,
                    color = if (selected) color else Color.Transparent,
                    contentColor = when {
                        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                        value == SetOutcome.SUCCESS -> onSuccessColor()
                        value == SetOutcome.FAILED -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.weight(1f).height(44.dp).clickable { onSelect(value) },
                ) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) {
                            Icon(
                                when (value) {
                                    SetOutcome.SUCCESS -> Icons.Filled.Check
                                    SetOutcome.FAILED -> Icons.Filled.Close
                                    SetOutcome.SKIPPED -> Icons.Filled.Remove
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
