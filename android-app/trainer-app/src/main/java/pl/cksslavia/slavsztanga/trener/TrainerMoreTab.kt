package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.cksslavia.slavsztanga.ui.RankingPodium
import pl.cksslavia.slavsztanga.ui.CoachStage2Section
import pl.cksslavia.slavsztanga.ui.MonthlyReportCard
import pl.cksslavia.slavsztanga.ui.PlateCalculatorCard
import pl.cksslavia.slavsztanga.ui.warningColor
import pl.cksslavia.slavsztanga.ui.LocalFeatureFlags
import pl.cksslavia.slavsztanga.ui.RecordSubmissionsSheet

internal fun androidx.compose.foundation.lazy.LazyListScope.moreTab(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    page: String?,
    onPage: (String?) -> Unit,
) {
    item { MoreContent(model, openInbox, page, onPage) }
}

/**
 * „Więcej” to hub kategorii, nie jedna długa lista: każda podstrona ma
 * tylko jedną kategorię (ranking / obecność / grupy / progresja /
 * ogłoszenie / skrzynka / wygląd / profil).
 */
@Composable
private fun MoreContent(
    model: TrainerViewModel,
    openInbox: () -> Unit,
    page: String?,
    onPage: (String?) -> Unit,
) {
    when (page) {
        "ranking" -> MorePage("Ranking Sinclair", onPage) { RankingPage(model) }
        "achievements" -> MorePage("Osiągnięcia zawodników", onPage) { AchievementsPage(model) }
        "dictionary" -> MorePage("Słownik ćwiczeń", onPage) { ExerciseDictionaryPage() }
        "attendance" -> MorePage("Obecność", onPage) { AttendancePage(model) }
        // Flaga auto_absence=false ukrywa harmonogram automatycznych nieobecności.
        "schedule" -> if (LocalFeatureFlags.current.autoAbsence) {
            MorePage("Harmonogram treningów", onPage) { TrainingSchedulePage(model) }
        } else {
            MorePage("Harmonogram treningów", onPage) {
                Text(
                    "Harmonogram jest wyłączony (flaga auto_absence).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        "club" -> MorePage("Panel klubu", onPage) { ClubPage(model) }
        "groups" -> MorePage("Grupy", onPage) { GroupsContent(model) }
        "progression" -> MorePage("Progresja", onPage) { CoachStage2Section() }
        "record-submissions" -> MorePage("Zgłoszenia rekordów", onPage) {
            var open by remember { mutableStateOf(true) }
            if (open) {
                RecordSubmissionsSheet(trainerMode = true) { open = false; onPage(null) }
            }
        }
        "report" -> MorePage("Raport miesięczny", onPage) { MonthlyReportCard(coach = true) }
        "plates" -> MorePage("Kalkulator talerzy", onPage) { PlateCalculatorCard() }
        "weekly" -> MorePage("Podsumowanie tygodnia", onPage) { WeeklySummaryPage(model) }
        "announcement" -> MorePage("Ogłoszenie do zawodników", onPage) { AnnouncementPage(model) }
        "appearance" -> MorePage("Wygląd", onPage) { AppearancePage() }
        "profile" -> MorePage("Profil i aplikacja", onPage) { ProfilePage(model) }
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Więcej", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text(
                "Wybierz kategorię — każda ma własną stronę.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
            MoreCategoryRow(Icons.Filled.Leaderboard, "Ranking Sinclair", "Podium, suma drużyny, dwubój i punkty Sinclair") { onPage("ranking") }
            MoreCategoryRow(Icons.Filled.EmojiEvents, "Osiągnięcia zawodników", "Medale i postępy wybranego zawodnika") { onPage("achievements") }
            MoreCategoryRow(Icons.Filled.FitnessCenter, "Słownik ćwiczeń", "Dodawaj, edytuj i archiwizuj ćwiczenia oraz tagi") { onPage("dictionary") }
            MoreCategoryRow(Icons.Filled.EventAvailable, "Obecność", "Oznacz obecnych, nieobecnych i usprawiedliwionych") { onPage("attendance") }
            if (LocalFeatureFlags.current.autoAbsence) {
                MoreCategoryRow(Icons.Filled.CalendarMonth, "Harmonogram treningów", "Terminy treningów i automatyczne nieobecności po ich zakończeniu") { onPage("schedule") }
            }
            MoreCategoryRow(Icons.Filled.Groups, "Panel klubu", "Trenerzy, grupy i zawodnicy klubu oraz role klubowe") { onPage("club") }
            MoreCategoryRow(Icons.Filled.Person, "Grupy", "Składy grup i przypisywanie zawodników") { onPage("groups") }
            if (LocalFeatureFlags.current.weeklySummary) {
                MoreCategoryRow(Icons.Filled.Summarize, "Podsumowanie tygodnia", "Treningi, opuszczenia i rekordy z poprzedniego tygodnia") { onPage("weekly") }
            }
            MoreCategoryRow(Icons.Filled.TrendingUp, "Progresja", "Propozycje ciężarów do akceptacji") { onPage("progression") }
            if (LocalFeatureFlags.current.recordSubmissions) {
                MoreCategoryRow(Icons.Filled.EmojiEvents, "Zgłoszenia rekordów", "Akceptuj albo odrzucaj rekordy zawodników") { onPage("record-submissions") }
            }
            MoreCategoryRow(Icons.Filled.Summarize, "Raport miesięczny", "Frekwencja, rekordy i Sinclair") { onPage("report") }
            MoreCategoryRow(Icons.Filled.FitnessCenter, "Kalkulator talerzy", "Talerze na jedną stronę sztangi") { onPage("plates") }
            MoreCategoryRow(Icons.Filled.Campaign, "Ogłoszenie do zawodników", "Wiadomość push i do skrzynki wszystkich zawodników") { onPage("announcement") }
            MoreCategoryRow(Icons.Filled.Notifications, "Skrzynka powiadomień", "Zgłoszenia zawodników i powiadomienia") { openInbox() }
            MoreCategoryRow(Icons.Filled.Palette, "Wygląd", "Motyw i akcent aplikacji") { onPage("appearance") }
            MoreCategoryRow(Icons.Filled.Person, "Profil i aplikacja", "Konto, wersja, aktualizacja i wylogowanie") { onPage("profile") }
        }
    }
}

@Composable
private fun MorePage(title: String, onPage: (String?) -> Unit, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { onPage(null) }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć do kategorii")
            }
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
        }
        content()
    }
}

@Composable
private fun MoreCategoryRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeeklySummaryPage(model: TrainerViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.weeklySummaries.isEmpty()) {
            EmptyState(
                Icons.Filled.Summarize,
                "Brak podsumowania",
                "Pierwsze podsumowanie tygodnia pojawi się w poniedziałek rano.",
            )
        }
        model.weeklySummaries.forEach { item ->
            Card {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Tydzień od ${item.weekStart}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(item.summary, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun RankingPage(model: TrainerViewModel) {
    val ranked = model.ranking.filter { it.sinclair != null }
    val unranked = model.ranking.filter { it.sinclair == null }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TeamSinclairSection(model)
        if (ranked.isNotEmpty()) {
            RankingPodium(ranked.take(3))
            SectionTitle("Klasyfikacja")
        }
if (ranked.isEmpty()) {
    EmptyState(
        Icons.Filled.EmojiEvents,
        "Brak wyników w rankingu",
        "Miejsca i medale pojawią się, gdy zawodnicy będą mieli rekordy dwuboju i masę ciała.",
    )
}
ranked.forEachIndexed { index, row ->
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(
                        when (index) {
                            0 -> Color(0xFFFFD54F).copy(alpha = 0.35f)
                            1 -> Color(0xFFB0BEC5).copy(alpha = 0.35f)
                            2 -> Color(0xFFFFAB91).copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text("${index + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }
            Column(Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (row.hidden) Badge("Ukryte", warningColor())
                }
                Text(
                    "Rwanie ${kg(row.snatch)} · Podrzut ${kg(row.cleanAndJerk)} · Dwubój ${kg(row.total)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "%.1f".format(row.sinclair),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
                Text("Sinclair", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}
if (unranked.isNotEmpty()) {
    Text("Bez wyniku", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    unranked.forEach { row ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(row.displayName, size = 40)
                Column(Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(row.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (row.hidden) Badge("Ukryte", warningColor())
                    }
                    Text(
                        "Brak rekordów dwuboju albo masy ciała",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                Badge("Bez miejsca", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
    }
}
