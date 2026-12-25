package pl.cksslavia.slavsztanga

import android.Manifest
import android.os.Build
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import pl.cksslavia.slavsztanga.data.FlagStore
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.ui.SLAV_MOTION_FAST_MS
import pl.cksslavia.slavsztanga.ui.SLAV_MOTION_MEDIUM_MS
import pl.cksslavia.slavsztanga.ui.SlavEasing
import pl.cksslavia.slavsztanga.ui.LocalFeatureFlags
import pl.cksslavia.slavsztanga.ui.MaintenanceScreen
import pl.cksslavia.slavsztanga.ui.ThemeStore
import pl.cksslavia.slavsztanga.ui.UiStyle
import pl.cksslavia.slavsztanga.ui.defaultThemeMode
import pl.cksslavia.slavsztanga.ui.Home
import pl.cksslavia.slavsztanga.ui.LoginScreen
import pl.cksslavia.slavsztanga.ui.rememberReducedMotion
import pl.cksslavia.slavsztanga.ui.PasswordScreen
import pl.cksslavia.slavsztanga.ui.SlavTheme
import pl.cksslavia.slavsztanga.ui.SsOnboardingSheet
import pl.cksslavia.slavsztanga.ui.SsOnboardingStore
import pl.cksslavia.slavsztanga.push.DeepLinkBus
import pl.cksslavia.slavsztanga.ui.RequiredUpdateGate
import pl.cksslavia.slavsztanga.update.AppUpdater
import pl.cksslavia.slavsztanga.push.NotificationDeepLink
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: SessionStore
    @Inject lateinit var themeStore: ThemeStore
    @Inject lateinit var updater: AppUpdater
    @Inject lateinit var flagStore: FlagStore
    @Inject lateinit var api: SlavApi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeepLinkBus.attach(this)
        DeepLinkBus.publish(NotificationDeepLink.fromIntent(intent), this)
        // Kanał musi istnieć przed pierwszym pushem w tle, inaczej system
        // potrafi schować powiadomienie mimo przyjętej wysyłki FCM.
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel("alerts", "Powiadomienia", NotificationManager.IMPORTANCE_HIGH),
        )
        setContent {
            val storedMode by themeStore.storedMode.collectAsState()
            val accent by themeStore.accent.collectAsState()
            val storedStyle by themeStore.storedStyle.collectAsState()
            val flags by flagStore.flags.collectAsState()
            // Flagi przy starcie aplikacji (cache offline działa od razu).
            LaunchedEffect(Unit) { flagStore.refresh(api) }
            val accessForFlags by session.access.collectAsState()
            LaunchedEffect(accessForFlags) {
                if (accessForFlags != null) flagStore.refresh(api)
            }
            // glass_default = domyślny styl tylko, gdy użytkownik nie wybrał.
            val style = storedStyle
                ?: if (flags.glassDefault) UiStyle.GLASS else UiStyle.STANDARD
            SlavTheme(
                mode = storedMode ?: defaultThemeMode(trainerApp = false),
                onModeChange = themeStore::setMode,
                accent = accent,
                onAccentChange = themeStore::setAccent,
                style = style,
                onStyleChange = themeStore::setStyle,
            ) {
              CompositionLocalProvider(LocalFeatureFlags provides flags) {
                if (flags.maintenanceMode) {
                    val scope = rememberCoroutineScope()
                    MaintenanceScreen(flags.maintenanceMessage) {
                        scope.launch { flagStore.refresh(api) }
                    }
                } else {
                RequiredUpdateGate(trainerApp = false, updater = updater)
                val access by session.access.collectAsState()
                val must by session.mustChange.collectAsState()
                val asked = remember { mutableStateOf(false) }
                val askNotifications = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { }
                LaunchedEffect(access) {
                    if (access == null || asked.value || Build.VERSION.SDK_INT < 33) return@LaunchedEffect
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (granted) return@LaunchedEffect
                    asked.value = true
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                // 0 = logowanie, 1 = wymuszona zmiana hasła, 2 = aplikacja.
                val rootScreen = when {
                    access == null -> 0
                    must -> 1
                    else -> 2
                }
                val reducedMotion = rememberReducedMotion()
                AnimatedContent(
                    targetState = rootScreen,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(SLAV_MOTION_MEDIUM_MS, easing = SlavEasing)) +
                                    slideInHorizontally(tween(SLAV_MOTION_MEDIUM_MS, easing = SlavEasing)) { it / 6 }) togetherWith
                                (fadeOut(tween(SLAV_MOTION_FAST_MS, easing = SlavEasing)) +
                                    slideOutHorizontally(tween(SLAV_MOTION_FAST_MS, easing = SlavEasing)) { -it / 10 })
                        }
                    },
                    label = "rootScreen",
                ) { screen ->
                    when (screen) {
                        0 -> LoginScreen()
                        1 -> PasswordScreen(mustChange = true)
                        else -> {
                            Home()
                            // Onboarding 2.0: raz po pierwszym zalogowaniu,
                            // za flagą; pominięcie też oznacza ukończenie.
                            var onboardingDone by remember {
                                mutableStateOf(
                                    SsOnboardingStore.isDone(this@MainActivity, trainerApp = false),
                                )
                            }
                            if (flags.onboarding && flags.design20 && !onboardingDone) {
                                SsOnboardingSheet(trainerApp = false) {
                                    SsOnboardingStore.markDone(
                                        this@MainActivity,
                                        trainerApp = false,
                                    )
                                    onboardingDone = true
                                }
                            }
                        }
                    }
                }
                }
              }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinkBus.attach(this)
        DeepLinkBus.publish(NotificationDeepLink.fromIntent(intent), this)
    }
}
