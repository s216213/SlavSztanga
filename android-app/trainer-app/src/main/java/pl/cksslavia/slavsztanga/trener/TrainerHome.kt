package pl.cksslavia.slavsztanga.trener

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.cksslavia.slavsztanga.ui.OfflineBanner
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.DeepLinkTarget
import pl.cksslavia.slavsztanga.ui.BottomTab
import pl.cksslavia.slavsztanga.ui.EventsScreen
import pl.cksslavia.slavsztanga.ui.NotificationBell
import pl.cksslavia.slavsztanga.ui.SlavBottomBar
import pl.cksslavia.slavsztanga.ui.premiumBarContainerColor
import pl.cksslavia.slavsztanga.ui.premiumBarEdge
import pl.cksslavia.slavsztanga.ui.premiumCardBorder
import pl.cksslavia.slavsztanga.ui.premiumCardElevation
import pl.cksslavia.slavsztanga.ui.InboxScreen
import pl.cksslavia.slavsztanga.ui.Pill
import pl.cksslavia.slavsztanga.ui.successColor
import pl.cksslavia.slavsztanga.ui.warningColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainerHome(model: TrainerViewModel = hiltViewModel()) {
    // rememberSaveable: obrót ekranu nie resetuje zakładki ani podstrony.
    var tab by rememberSaveable { mutableStateOf("day") }
    var morePage by rememberSaveable { mutableStateOf<String?>(null) }
    var inbox by rememberSaveable { mutableStateOf(false) }
    // Podstrona kreatora (edytor/przypisywanie/szablon) ma własny pasek —
    // wtedy pasek aplikacji chowamy, żeby nagłówek był jeden.
    var plansSubpage by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val deepLink by DeepLinkBus.pending.collectAsState()
    LaunchedEffect(deepLink) {
        when (DeepLinkBus.consume(context)) {
            DeepLinkTarget.INBOX -> inbox = true
            DeepLinkTarget.TODAY -> { inbox = false; tab = "day" }
            DeepLinkTarget.PLANS -> { inbox = false; tab = "plans" }
            DeepLinkTarget.EVENTS -> { inbox = false; tab = "events" }
            DeepLinkTarget.ATTENDANCE -> { inbox = false; tab = "more"; morePage = "attendance" }
            DeepLinkTarget.RECORDS -> {
                inbox = false; tab = "more"; morePage = "ranking"
            }
            DeepLinkTarget.ACHIEVEMENTS -> {
                inbox = false; tab = "more"; morePage = "achievements"
            }
            DeepLinkTarget.MORE -> { inbox = false; tab = "more"; morePage = null }
            // Statystyki/starty/ważenie trenera żyją w karcie zawodnika.
            DeepLinkTarget.STATS, DeepLinkTarget.STARTS, DeepLinkTarget.WEIGH_IN -> {
                inbox = false; tab = "athletes"
            }
            null -> Unit
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val sessionRole by model.session.roleFlow.collectAsState()
    LaunchedEffect(model) {
        model.toasts.collect { message ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    // Wstecz: skrzynka -> podstrona Więcej -> zakładka Dzień -> dopiero wyjście.
    // Edytor planu ma własny BackHandler (potwierdzenie wyjścia) i wygrywa jako głębszy.
    BackHandler(enabled = inbox || morePage != null || tab != "day") {
        when {
            inbox -> { inbox = false; model.refresh() }
            tab == "more" && morePage != null -> morePage = null
            tab != "day" -> tab = "day"
            else -> morePage = null
        }
    }
    if (sessionRole == "superadmin" || model.me?.user?.role == "superadmin") {
        // Istniejąca sesja superadmina: apka trenera nie jest dla niego (tylko web).
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Superadmin tylko w wersji webowej", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Konto superadmina działa tylko w przeglądarce. Wyloguj się tutaj i zaloguj kontem trenera, " +
                    "albo otwórz SlavSztangę w wersji webowej.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = { model.logout() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Wyloguj", fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    if (inbox) {
        InboxScreen(onBack = { inbox = false; model.refresh() }, audience = "coach")
    } else {
        val tabs = listOf(
            BottomTab("day", "Dzień", Icons.Filled.CalendarMonth),
            BottomTab("athletes", "Zawodnicy", Icons.Filled.People),
            BottomTab("plans", "Plany", Icons.Filled.FitnessCenter),
            BottomTab("events", "Zawody", Icons.Filled.EmojiEvents),
            BottomTab("more", "Więcej", Icons.Filled.MoreHoriz),
        )
        if (tab == "events") {
            Column(Modifier.fillMaxSize()) {
                OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt, failed = model.failedQueue, onDeleteFailed = model::deleteFailedQueue)
                Box(Modifier.weight(1f)) {
                    EventsScreen(
                trainer = true,
                        bottomBar = {
                            SlavBottomBar(tabs = tabs, selectedId = tab, onSelect = { tab = it })
                        },
                    )
                }
            }
        } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
              if (!(tab == "plans" && plansSubpage)) {
                TopAppBar(
                    modifier = Modifier.premiumBarEdge(top = false),
                    // Jeden nagłówek: pasek pokazuje bieżącą zakładkę/podstronę,
                    // zakładki nie dokładają własnego wielkiego tytułu.
                    title = {
                        Column {
                            Text(
                                when {
                                    tab == "more" && morePage != null -> morePageTitle(morePage)
                                    tab == "day" -> "Dzień"
                                    tab == "athletes" -> "Zawodnicy"
                                    tab == "plans" -> "Plany"
                                    else -> "Więcej"
                                },
                                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                            )
                            model.me?.user?.displayName?.let {
                                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    },
                    navigationIcon = {
                        if (tab == "more" && morePage != null) {
                            IconButton(onClick = { morePage = null }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć do kategorii")
                            }
                        }
                    },
                    actions = {
                        NotificationBell(onClick = { inbox = true }, audience = "coach")
                        IconButton(onClick = { model.logout() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Logout, contentDescription = "Wyloguj")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = premiumBarContainerColor(),
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
              }
            },
            bottomBar = {
                SlavBottomBar(tabs = tabs, selectedId = tab, onSelect = { tab = it })
            },
        ) { padding ->
            if (tab == "plans") {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    PlanCreatorRoot(onSubpageChange = { plansSubpage = it })
                }
                return@Scaffold
            }
            PullToRefreshBox(
                isRefreshing = model.refreshing,
                onRefresh = { model.refresh() },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        OfflineBanner(model.pending, model.conflicts, model.lastUpdatedAt, failed = model.failedQueue, onDeleteFailed = model::deleteFailedQueue)
                    }
                    model.loadError?.let { error ->
                        item {
                            EmptyState(
                                Icons.Filled.CalendarMonth,
                                "Część danych się nie wczytała",
                                error,
                                "Odśwież",
                            ) { model.refresh() }
                        }
                    }
                    item { Spacer(Modifier.height(4.dp)) }
                    if (model.loading && model.dashboard == null) {
                        items(4) { SkeletonCard() }
                    } else {
                        when (tab) {
                            "day" -> dayTab(model, openInbox = { inbox = true }, openPlans = { tab = "plans" })
                            "athletes" -> athletesTab(model)
                                                    else -> moreTab(model, openInbox = { inbox = true }, page = morePage, onPage = { morePage = it })
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
        }
    }
}

// ---------------------------------------------------------------------------
// Wspólne komponenty
// ---------------------------------------------------------------------------

@Composable
internal fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = premiumCardBorder(),
        shadowElevation = premiumCardElevation(),
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun SkeletonCard() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth().height(92.dp),
    ) {}
}

@Composable
internal fun EmptyState(icon: ImageVector, title: String, body: String, cta: String? = null, onCta: (() -> Unit)? = null) {
    Card {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            if (cta != null && onCta != null) {
                Button(onClick = onCta, shape = Pill, modifier = Modifier.height(48.dp)) {
                    Text(cta, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun Avatar(name: String, size: Int = 48) {
    val initials = name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials.ifBlank { "?" },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size / 2.6).sp,
        )
    }
}

@Composable
internal fun Badge(text: String, color: Color) {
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
internal fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(top = 4.dp))
}

internal fun statusLabel(status: String): String = when (status) {
    "finished" -> "Skończył"
    "in_progress" -> "W trakcie"
    "absent" -> "Nieobecny"
    "not_started" -> "Nie zaczął"
    "no_plan" -> "Brak planu"
    else -> "Brak danych"
}

@Composable
internal fun statusColor(status: String): Color = when (status) {
    "finished" -> successColor()
    "in_progress" -> MaterialTheme.colorScheme.primary
    "absent" -> MaterialTheme.colorScheme.error
    "no_plan" -> warningColor()
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun polishDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale("pl", "PL")))
        .replaceFirstChar { it.uppercase() }

internal fun kg(value: Double?): String =
    value?.let { if (it % 1.0 == 0.0) "${it.toInt()} kg" else "%.1f kg".format(it) } ?: "—"

// ---------------------------------------------------------------------------
// Dzień trenera
// ---------------------------------------------------------------------------

/** Tytuł podstrony „Więcej” w jedynym pasku aplikacji trenera. */
internal fun morePageTitle(page: String?): String = when (page) {
    "ranking" -> "Ranking Sinclair"
    "achievements" -> "Osiągnięcia zawodników"
    "dictionary" -> "Słownik ćwiczeń"
    "attendance" -> "Obecność"
    "extra" -> "Treningi dodatkowe"
    "schedule" -> "Harmonogram treningów"
    "club" -> "Panel klubu"
    "groups" -> "Grupy"
    "progression" -> "Progresja"
    "report" -> "Raport miesięczny"
    "weekly" -> "Podsumowanie tygodnia"
    "announcement" -> "Ogłoszenie do zawodników"
    "appearance" -> "Wygląd"
    "profile" -> "Profil i aplikacja"
    else -> "Więcej"
}
