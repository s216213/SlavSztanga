package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.Medal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun AchievementSectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun AchievementBadge(text: String, color: Color) {
    Surface(shape = Pill, color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun AchievementSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().height(92.dp),
            ) {}
        }
    }
}

private fun achievementKgText(value: Double?): String =
    value?.let {
        if (it % 1.0 == 0.0) "${it.toInt()} kg"
        else String.format(Locale("pl"), "%.1f kg", it)
    } ?: "—"

private fun achievementPolishDate(raw: String?): String =
    raw?.let {
        runCatching {
            LocalDate.parse(it.take(10))
                .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("pl")))
        }.getOrDefault(it.take(10))
    } ?: ""

/**
 * Premium lista osiągnięć (zawodnik i trener): podsumowanie zdobyte/wszystkie,
 * najbliższy cel na górze, zdobyte przed niezdobytymi, postęp w %.
 */
@Composable
fun AchievementsList(medals: List<Medal>, loading: Boolean, modifier: Modifier = Modifier) {
    val earned = medals.filter { it.earned }
    val locked = medals.filter { !it.earned }
        .sortedByDescending { medal ->
            val target = if (medal.target <= 0.0) 1.0 else medal.target
            (medal.progress / target).coerceIn(0.0, 1.0)
        }
    val next = locked.firstOrNull()
    LazyColumn(
        modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        if (loading && medals.isEmpty()) {
            item { AchievementSkeleton() }
        } else if (medals.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Brak medali", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Text(
                        "Pojawią się, gdy zapiszesz trening albo rekord.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (medals.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = glassCardBorder(),
                    shadowElevation = glassCardElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${earned.size} z ${medals.size} osiągnięć",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    when {
                                        earned.isEmpty() -> "Pierwszy medal jest w zasięgu ręki."
                                        locked.isEmpty() -> "Komplet — wszystkie osiągnięcia zdobyte!"
                                        else -> "Zostało ${locked.size} do zdobycia. Tak trzymaj!"
                                    },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                            }
                            Text(
                                "${(earned.size * 100 / medals.size.coerceAtLeast(1))}%",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = {
                                (earned.size.toFloat() / medals.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
            next?.let { medal ->
                item {
                    AchievementSectionTitle("Najbliższe do zdobycia", "Największy postęp spośród niezdobytych")
                }
                item { AchievementMedalCard(medal, highlighted = true) }
            }
            if (earned.isNotEmpty()) {
                item { AchievementSectionTitle("Zdobyte (${earned.size})") }
                itemsIndexed(earned, key = { _, medal -> medal.id }) { index, medal ->
                    StaggeredItem(index) { AchievementMedalCard(medal) }
                }
            }
            val rest = locked.drop(1)
            if (rest.isNotEmpty()) {
                item { AchievementSectionTitle("Do zdobycia (${rest.size})") }
                itemsIndexed(rest, key = { _, medal -> medal.id }) { index, medal ->
                    StaggeredItem(index) { AchievementMedalCard(medal) }
                }
            }
        }
    }
}

@Composable
private fun AchievementMedalCard(medal: Medal, highlighted: Boolean = false) {
    val target = if (medal.target <= 0.0) 1.0 else medal.target
    val ratio = (medal.progress / target).toFloat().coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (highlighted) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        } else {
            glassCardBorder()
        },
        shadowElevation = glassCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (medal.earned) {
                        Color(0xFFFFC107).copy(alpha = 0.3f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(46.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = if (medal.earned) Color(0xFFFFC107) else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(medal.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (medal.category.isNotBlank()) {
                        Text(
                            medal.category,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                }
                AchievementBadge(
                    if (medal.earned) "Zdobyte" else "${(ratio * 100).toInt()}%",
                    if (medal.earned) successColor() else MaterialTheme.colorScheme.primary,
                )
            }
            Text(medal.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            val medalProgress by animateFloatAsState(
                targetValue = if (medal.earned) 1f else ratio,
                animationSpec = tween(700),
                label = "medalProgress",
            )
            LinearProgressIndicator(
                progress = { medalProgress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(Pill),
                color = if (medal.earned) successColor() else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(
                when {
                    medal.earned && medal.earnedAt != null ->
                        "Zdobyte ${achievementPolishDate(medal.earnedAt)}"
                    medal.earned -> "Zdobyte"
                    else -> "Postęp: ${achievementKgText(medal.progress)} / ${achievementKgText(target)}"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
}

