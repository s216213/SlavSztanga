package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.AttendanceMark
import pl.cksslavia.slavsztanga.data.ScheduleSession
import pl.cksslavia.slavsztanga.util.Sessions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun liftLabel(lift: String): String = when (lift) {
    "snatch" -> "Rwanie"
    "clean_and_jerk" -> "Podrzut"
    "total" -> "Dwubój"
    "back_squat" -> "Przysiad tylny"
    "front_squat" -> "Przysiad przedni"
    "deadlift" -> "Martwy ciąg"
    else -> "Inne ćwiczenie"
}

internal fun kgText(value: Double?): String {
    if (value == null) return "—"
    return if (value % 1.0 == 0.0) "${value.toInt()} kg"
    else String.format(Locale.forLanguageTag("pl"), "%.1f kg", value)
}

internal fun decimalText(value: Double?, digits: Int = 2): String =
    value?.let { String.format(Locale.forLanguageTag("pl"), "%.${digits}f", it) } ?: "—"

internal fun polishDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(raw).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("pl")))
    }.getOrDefault(raw)
}

internal fun shortPolishDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(raw).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("pl")))
    }.getOrDefault(raw)
}

@Composable
internal fun InfoChip(text: String, emphasized: Boolean = false) {
    Surface(
        shape = Pill,
        color = if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}


@Composable
internal fun AnimatedIntText(value: Int, fontSize: TextUnit = 34.sp, color: Color = Color.Unspecified) {
    val reducedMotion = rememberReducedMotion()
    val animated = remember(value) { Animatable(0f) }
    LaunchedEffect(value, reducedMotion) {
        if (reducedMotion) animated.snapTo(value.toFloat())
        else animated.animateTo(value.toFloat(), tween(800, easing = FastOutSlowInEasing))
    }
    Text("${animated.value.toInt()}", fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = color)
}

@Composable
internal fun StatusBadge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.14f), contentColor = color) {
        Text(text, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Badge miejsca/godziny sesji (Etap A) + status potwierdzenia. */
@Composable
internal fun SessionBadge(session: ScheduleSession) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        InfoChip(
            Sessions.badge(session.locationType, session.locationName, session.startsAtTime),
            emphasized = true,
        )
        InfoChip(Sessions.sessionTypeLabel(session.sessionType))
        Sessions.confirmationLabel(session.confirmationStatus)?.let { label ->
            StatusBadge(label, warningColor())
        }
    }
}

internal fun streakTrainingsLabel(count: Int): String = when {
    count == 1 -> "1 trening z rzędu"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count treningi z rzędu"
    else -> "$count treningów z rzędu"
}

internal fun attendanceLabel(mark: AttendanceMark): String = when {
    mark.present && mark.late -> "Spóźnienie"
    mark.present -> "Obecny"
    mark.excused -> "Usprawiedliwiony"
    else -> "Nieobecny"
}

@Composable
internal fun attendanceColor(mark: AttendanceMark): Color = when {
    mark.present && !mark.late -> successColor()
    mark.present && mark.late -> warningColor()
    mark.excused -> infoColor()
    else -> MaterialTheme.colorScheme.primary
}

@Composable
internal fun ShortcutCard(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = premiumCardBorder(),
        shadowElevation = premiumCardElevation(),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp).size(22.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

/**
 * Licznik kg odliczający od 0 do wartości rekordu (raz, przy pojawieniu
 * się wartości). Przy wyłączonych animacjach systemowych pokazuje od razu
 * wartość końcową. Brak rekordu = „—" bez animacji.
 */
@Composable
internal fun AnimatedKgText(
    value: Double?,
    fontSize: TextUnit = 22.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = Color.Unspecified,
) {
    if (value == null) {
        Text("—", fontSize = fontSize, fontWeight = fontWeight, color = color)
        return
    }
    val reducedMotion = rememberReducedMotion()
    val animated = remember(value) { Animatable(0f) }
    LaunchedEffect(value, reducedMotion) {
        if (reducedMotion) {
            animated.snapTo(value.toFloat())
        } else {
            animated.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing))
        }
    }
    Text(kgText(animated.value.toDouble()), fontSize = fontSize, fontWeight = fontWeight, color = color)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubBar(title: String, onBack: () -> Unit, showBack: Boolean = true) {
    TopAppBar(
        modifier = Modifier.premiumBarEdge(top = false),
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        navigationIcon = {
            if (showBack) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = premiumBarContainerColor(),
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}
