package pl.cksslavia.slavsztanga.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.push.athleteRouteFor
import pl.cksslavia.slavsztanga.push.athleteTabFor

@Composable
fun Home(inboxModel: InboxViewModel = hiltViewModel()) {
    val nav = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    val deepLink by DeepLinkBus.pending.collectAsState()
    LaunchedEffect(deepLink) {
        val target = DeepLinkBus.consume(context) ?: return@LaunchedEffect
        // Cel z pusha przed logowaniem zostaje w DeepLinkBus aż Home go odbierze.
        val route = athleteRouteFor(target)
        nav.navigate(route) {
            launchSingleTop = true
            popUpTo("today") { inclusive = route == "today" }
        }
    }
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Licznik nieprzeczytanych na zakładce Powiadomień — odświeżany przy
    // każdej zmianie ekranu (np. po przeczytaniu w skrzynce).
    LaunchedEffect(currentRoute) { inboxModel.load(refresh = true, audience = "athlete") }
    val tabs = listOf(
        BottomTab("today", "Dziś", Icons.Filled.FitnessCenter),
        BottomTab("records", "Rekordy", Icons.Filled.EmojiEvents),
        BottomTab("events", "Zawody", Icons.Filled.CalendarMonth),
        BottomTab("inbox", "Powiadomienia", Icons.Filled.Notifications, inboxModel.unreadCount),
        BottomTab("profile", "Profil", Icons.Filled.Person),
    )
    fun openTab(route: String) {
        if (route == currentRoute) return
        nav.navigate(route) {
            launchSingleTop = true
            popUpTo("today") { saveState = true }
            restoreState = true
        }
    }
    val reducedMotion = rememberReducedMotion()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            SlavBottomBar(
                tabs = tabs,
                selectedId = athleteTabFor(currentRoute),
                onSelect = { openTab(it) },
            )
        },
    ) { padding ->
        NavHost(
            nav,
            startDestination = "today",
            modifier = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()),
            enterTransition = {
                if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 5 }
                }
            },
            exitTransition = {
                if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 8 }
                }
            },
            popEnterTransition = {
                if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(280)) + slideInHorizontally(tween(280)) { -it / 5 }
                }
            },
            popExitTransition = {
                if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 8 }
                }
            },
        ) {
            composable("today") {
                TodayScreen(
                    onRecords = { openTab("records") },
                    onAttendance = { nav.navigate("attendance") { launchSingleTop = true } },
                    onProfile = { openTab("profile") },
                    onProgress = { nav.navigate("progress") { launchSingleTop = true } },
                    onAchievements = { nav.navigate("achievements") { launchSingleTop = true } },
                    onInbox = { openTab("inbox") },
                    onEvents = { openTab("events") },
                    onHistory = { nav.navigate("history") { launchSingleTop = true } },
                    onPlates = { nav.navigate("plate-calculator") { launchSingleTop = true } },
                )
            }
            composable("inbox") { InboxScreen(onBack = { openTab("today") }, showBack = false, audience = "athlete") }
            composable("events") { EventsScreen(trainer = false) }
            composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
            composable("records") { RecordsScreen(onBack = { openTab("today") }) }
            composable("ranking") { RankingScreen(onBack = { nav.popBackStack() }) }
            composable("profile") {
                ProfileScreen(
                    onBack = { openTab("today") },
                    onChangePassword = { nav.navigate("password") },
                    onHistory = { nav.navigate("history") },
                    onRanking = { nav.navigate("ranking") },
                    onAchievements = { nav.navigate("achievements") },
                    onProgress = { nav.navigate("progress") },
                    onMonthlyReport = { nav.navigate("monthly-report") { launchSingleTop = true } },
                    onStats = { nav.navigate("stats") { launchSingleTop = true } },
                    onStarts = { nav.navigate("starts") { launchSingleTop = true } },
                    onWeighIn = { nav.navigate("weigh-in") { launchSingleTop = true } },
                    onPlateCalculator = { nav.navigate("plate-calculator") { launchSingleTop = true } },
                    onEvents = { openTab("events") },
                )
            }
            composable("password") {
                PasswordScreen(
                    mustChange = false,
                    onDone = { nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
            composable("achievements") { AchievementsScreen(onBack = { nav.popBackStack() }) }
            composable("progress") { ProgressScreen(onBack = { nav.popBackStack() }) }
            composable("attendance") { AttendanceScreen(onBack = { nav.popBackStack() }) }
            composable("monthly-report") { MonthlyReportScreen(onBack = { nav.popBackStack() }) }
            composable("plate-calculator") { PlateCalculatorScreen(onBack = { nav.popBackStack() }) }
            composable("stats") { AthleteStatsScreen(onBack = { nav.popBackStack() }) }
            composable("starts") { AthleteStartsScreen(onBack = { nav.popBackStack() }) }
            composable("weigh-in") {
                // Deep link ważenia: arkusz nad pustym ekranem profilu.
                WeighInSheet(onDismiss = { nav.popBackStack() })
            }
        }
    }
}
