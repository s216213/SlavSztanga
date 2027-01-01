package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.data.RankRow
import java.util.Locale

@Composable
private fun RankingBadge(text: String, color: Color) {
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

/** Podium ma sens dopiero przy pełnej trójce sklasyfikowanych zawodników. */
fun showRankingPodium(classifiedCount: Int): Boolean = classifiedCount >= 3

/** Podium top 3: środek najwyższy (1), po bokach 2 i 3. */
@Composable
fun RankingPodium(top: List<RankRow>) {
    if (!showRankingPodium(top.size)) return
    val order = listOf(top[1] to 2, top[0] to 1, top[2] to 3)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        order.forEach { (row, place) ->
            val medalColor = when (place) {
                1 -> Color(0xFFFFC107)
                2 -> Color(0xFFB0BEC5)
                else -> Color(0xFFFFAB91)
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(shape = CircleShape, color = medalColor.copy(alpha = 0.3f)) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = "Miejsce $place",
                        tint = medalColor,
                        modifier = Modifier.padding(10.dp).size(if (place == 1) 30.dp else 24.dp),
                    )
                }
                Text(
                    row.displayName,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (place == 1) 16.sp else 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Text(
                    "Sinclair ${row.sinclair?.let { String.format(Locale.forLanguageTag("pl"), "%.1f", it) } ?: "—"}",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
                if (row.hidden) RankingBadge("Ukryte", warningColor())
                Surface(
                    shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                    color = medalColor.copy(alpha = if (place == 1) 0.45f else 0.28f),
                    modifier = Modifier.fillMaxWidth()
                        .height(if (place == 1) 92.dp else if (place == 2) 68.dp else 52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "$place",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (place == 1) 34.sp else 26.sp,
                        )
                    }
                }
            }
        }
    }
}

