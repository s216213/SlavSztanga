package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.SportEvent
import pl.cksslavia.slavsztanga.util.EventCalendar
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
internal fun EventCard(event: SportEvent, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = glassCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.width(5.dp).height(56.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(eventKindColor(event.kind)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = eventKindColor(event.kind),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        " ${eventKindLabel(event.kind)} · ${eventStatusLabel(event.status)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    countdownLabel(event.startsAt)?.takeIf { event.status == "published" }?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Text(
                    event.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textDecoration = if (event.status == "cancelled") TextDecoration.LineThrough else null,
                )
                Text(
                    eventWhen(event) +
                        (if (event.location.isNotBlank()) " · ${event.location}" else "") +
                        (if (event.organizer.isNotBlank()) " · ${event.organizer}" else ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                event.departureAt?.let {
                    Text(
                        "Wyjazd: ${eventWhen(it)}" +
                            (if (event.departurePlace.isNotBlank()) " · ${event.departurePlace}" else ""),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }
                event.registrationDeadline?.let {
                    Text(
                        "Zgłoszenia do ${eventWhen(it)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    "Zgłoszonych: ${event.entriesCount} · potwierdzonych: ${event.confirmedCount}" +
                        (event.myEntryStatus?.let { " · mój start: ${entryStatusLabel(it)}" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** Siatka kalendarza miesiąca z kropkami typów wydarzeń. */
@Composable
internal fun CalendarGrid(
    month: YearMonth,
    events: List<SportEvent>,
    selectedDay: LocalDate?,
    onMonthChange: (YearMonth) -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now(WARSAW) }
    val byDay = remember(events) { EventCalendar.eventsByDay(events) }
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMonthChange(month.minusMonths(1))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Poprzedni miesiąc")
                }
                Text(
                    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", PL))
                        .replaceFirstChar { it.titlecase(PL) },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                if (month != YearMonth.from(today)) {
                    TextButton(onClick = { onMonthChange(YearMonth.from(today)) }) {
                        Text("Dziś", fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMonthChange(month.plusMonths(1))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Następny miesiąc")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { label ->
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val forward = targetState.isAfter(initialState)
                    val enter = fadeIn() + slideInHorizontally { if (forward) it / 4 else -it / 4 }
                    val exit = fadeOut() + slideOutHorizontally { if (forward) -it / 4 else it / 4 }
                    enter togetherWith exit
                },
                label = "calendarMonth",
            ) { shownMonth ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    EventCalendar.monthGrid(shownMonth).chunked(7).forEach { week ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            week.forEach { day ->
                                val inMonth = YearMonth.from(day) == shownMonth
                                val isToday = day == today
                                val isSelected = day == selectedDay
                                val dayEvents = byDay[day].orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isToday -> MaterialTheme.colorScheme.primaryContainer
                                        dayEvents.isNotEmpty() ->
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        else -> Color.Transparent
                                    },
                                    border = when {
                                        isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                        isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        else -> null
                                    },
                                    modifier = Modifier.weight(1f).aspectRatio(0.92f)
                                        .alpha(if (inMonth) 1f else 0.38f)
                                        .clickable {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                            onDayClick(day)
                                        }
                                        .semantics {
                                            contentDescription = dayTitle(day) +
                                                if (dayEvents.isEmpty()) {
                                                    ", brak wydarzeń"
                                                } else {
                                                    ", wydarzeń: ${dayEvents.size}"
                                                }
                                        },
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().padding(vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            "${day.dayOfMonth}",
                                            fontSize = 14.sp,
                                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isToday) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            EventCalendar.kindsOnDay(dayEvents).forEach { kind ->
                                                Box(
                                                    Modifier.size(6.dp).clip(CircleShape)
                                                        .background(eventKindColor(kind)),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                listOf("competition", "camp", "medical", "other").forEach { kind ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier.size(7.dp).clip(CircleShape)
                                .background(eventKindColor(kind)),
                        )
                        Text(
                            eventKindLabel(kind),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
