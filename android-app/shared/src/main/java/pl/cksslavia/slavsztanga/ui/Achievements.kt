package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.Medal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun achievementKgText(value: Double?): String =
    value?.let {
        if (it % 1.0 == 0.0) "${it.toInt()} kg"
        else String.format(Locale.forLanguageTag("pl"), "%.1f kg", it)
    } ?: "—"

private fun achievementPolishDate(raw: String?): String =
    raw?.let {
        runCatching {
            LocalDate.parse(it.take(10))
                .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("pl")))
        }.getOrDefault(it.take(10))
    } ?: ""

private fun medalRatio(medal: Medal): Float {
    val target = if (medal.target <= 0.0) 1.0 else medal.target
    return if (medal.earned) 1f else (medal.progress / target).toFloat().coerceIn(0f, 1f)
}

/**
 * Osiągnięcia jako siatka odznak (minimalizm): na ekranie tylko
 * podsumowanie i odznaki, szczegóły i postęp po dotknięciu w arkuszu.
 * Zdobyte pierwsze, potem niezdobyte od największego postępu.
 */
@Composable
fun AchievementsList(medals: List<Medal>, loading: Boolean, modifier: Modifier = Modifier) {
    val earned = medals.filter { it.earned }
    val locked = medals.filter { !it.earned }.sortedByDescending { medalRatio(it) }
    var selected by remember { mutableStateOf<Medal?>(null) }
    val (achievementsOpen, toggleAchievements) = rememberSectionOpen("achievements")

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp),
    ) {
        if (loading && medals.isEmpty()) {
            items(6) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.aspectRatio(0.82f),
                ) {}
            }
        } else if (medals.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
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
            item(span = { GridItemSpan(maxLineSpan) }) {
                CollapsibleHeaderRow(achievementsOpen, toggleAchievements, "Osiągnięcia", count = medals.size)
            }
            if (achievementsOpen) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = premiumCardBorder(),
                    shadowElevation = premiumCardElevation(),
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
                                        earned.isEmpty() -> "Pierwsza odznaka jest w zasięgu ręki."
                                        locked.isEmpty() -> "Komplet — wszystkie odznaki zdobyte!"
                                        else -> "Dotknij odznaki, żeby zobaczyć postęp."
                                    },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                )
                            }
                            Text(
                                "${earned.size * 100 / medals.size.coerceAtLeast(1)}%",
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
            items(earned + locked, key = { it.id }) { medal ->
                AchievementBadgeTile(medal) { selected = medal }
            }
            }
        }
    }

    selected?.let { medal ->
        MinimalSheet(title = medal.name, onDismiss = { selected = null }) {
            AchievementDetails(medal)
        }
    }
}

/** Jedna odznaka w siatce: ikona, nazwa i status, nic więcej. */
@Composable
private fun AchievementBadgeTile(medal: Medal, onClick: () -> Unit) {
    val ratio = medalRatio(medal)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = premiumCardBorder(),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.aspectRatio(0.82f),
    ) {
        Column(
            Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Surface(
                shape = CircleShape,
                color = if (medal.earned) {
                    Color(0xFFFFC107).copy(alpha = 0.32f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (medal.earned) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (medal.earned) Color(0xFFFFC107) else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Text(
                medal.name,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (medal.earned) "Zdobyte" else "${(ratio * 100).toInt()}%",
                color = if (medal.earned) successColor() else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
            )
        }
    }
}

/** Szczegóły odznaki w arkuszu: opis, kategoria, postęp i data zdobycia. */
@Composable
private fun AchievementDetails(medal: Medal) {
    val target = if (medal.target <= 0.0) 1.0 else medal.target
    val ratio = medalRatio(medal)
    val animated by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(700),
        label = "medalProgress",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = CircleShape,
            color = if (medal.earned) {
                Color(0xFFFFC107).copy(alpha = 0.32f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (medal.earned) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = if (medal.earned) Color(0xFFFFC107) else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (medal.category.isNotBlank()) {
                Text(
                    medal.category,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
            }
            Text(
                if (medal.earned) "Zdobyte" else "${(ratio * 100).toInt()}% do zdobycia",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
            )
        }
    }
    if (medal.description.isNotBlank()) {
        Text(medal.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
    LinearProgressIndicator(
        progress = { animated },
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(Pill),
        color = if (medal.earned) successColor() else MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
    Text(
        when {
            medal.earned && medal.earnedAt != null ->
                "Zdobyte ${achievementPolishDate(medal.earnedAt)}"
            medal.earned -> "Odznaka na Twoim koncie."
            else -> "Postęp: ${achievementKgText(medal.progress)} / ${achievementKgText(target)}"
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
    )
}
