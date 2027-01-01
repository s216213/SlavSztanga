package pl.cksslavia.slavsztanga.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.data.RankRow
import java.util.Locale

@Composable
fun RankingScreen(onBack: () -> Unit, model: ListViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(Unit) { model.loadRanking() }
    val ranked = model.ranking.filter { it.sinclair != null }
    val unranked = model.ranking.filter { it.sinclair == null }
    // API rankingu nie zwraca sumy ekipy (osobny endpoint jest tylko dla
    // trenera), więc sumujemy punkty sklasyfikowanych z wierszy rankingu;
    // ukryte konta filtruje backend.
    val teamSinclair = ranked.sumOf { it.sinclair ?: 0.0 }
    val (classificationOpen, toggleClassification) = rememberSectionOpen("ranking-classification")
    val (unrankedOpen, toggleUnranked) = rememberSectionOpen("ranking-unranked")
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = nestedAboveBottomBarInsets(), topBar = { SubBar("Ranking", onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 32.dp),
        ) {
            // Kalkulator działa lokalnie, niezależnie od danych rankingu.
            item { SinclairCalculatorCard() }
            if (model.loading && model.ranking.isEmpty()) {
                item { SkeletonList() }
            } else if (model.ranking.isEmpty() && model.loadError != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Nie udało się wczytać rankingu", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text(model.loadError ?: "", color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.Button(
                            onClick = { model.loadRanking() },
                            shape = Pill,
                            modifier = Modifier.height(48.dp),
                        ) { Text("Spróbuj ponownie") }
                    }
                }
            } else if (model.ranking.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Brak rankingu", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text(
                            "Pojawi się, gdy zawodnicy będą mieli rekordy i masę ciała.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (ranked.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = premiumCardBorder(),
                        shadowElevation = premiumCardElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Suma Sinclair ekipy",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    "Sklasyfikowani: ${ranked.size} z ${model.ranking.size} zawodników",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    String.format(Locale.forLanguageTag("pl"), "%.1f", teamSinclair),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 24.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "pkt Sinclair",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
                item {
                    CollapsibleHeaderRow(
                        classificationOpen, toggleClassification, "Klasyfikacja",
                        count = ranked.size,
                        subtitle = "Sinclair porównuje dwubój z uwzględnieniem masy ciała i płci",
                    )
                }
                if (classificationOpen) {
                    item { RankingPodium(ranked.take(3)) }
                }
            }
            if (classificationOpen) {
                itemsIndexed(ranked, key = { _, row -> row.athleteId ?: row.displayName }) { index, row ->
                    StaggeredItem(index) {
                        RankingRowCard(index + 1, row)
                    }
                }
            }
            if (unranked.isNotEmpty()) {
                item {
                    CollapsibleHeaderRow(
                        unrankedOpen, toggleUnranked, "Bez wyniku",
                        count = unranked.size,
                        subtitle = "Brak rekordów dwuboju albo masy ciała",
                    )
                }
                if (unrankedOpen) {
                itemsIndexed(unranked, key = { _, row -> row.athleteId ?: row.displayName }) { _, row ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = premiumCardBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(row.displayName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (row.hidden) StatusBadge("Ukryte", warningColor())
                            StatusBadge("Bez miejsca", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun RankingRowCard(place: Int, row: RankRow) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = premiumCardBorder(),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = when (place) {
                    1 -> Color(0xFFFFC107).copy(alpha = 0.35f)
                    2 -> Color(0xFFB0BEC5).copy(alpha = 0.35f)
                    3 -> Color(0xFFFFAB91).copy(alpha = 0.35f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("$place", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (row.hidden) StatusBadge("Ukryte", warningColor())
                }
                Text(
                    "Rwanie ${kgText(row.snatch)} · Podrzut ${kgText(row.cleanAndJerk)} · Dwubój ${kgText(row.total)}" +
                        (pl.cksslavia.slavsztanga.util.AthleteGroups.label(row.groupNames, row.groupName)?.let { " · $it" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    row.sinclair?.let { String.format(Locale.forLanguageTag("pl"), "%.1f", it) } ?: "—",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
                Text("Sinclair", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}
