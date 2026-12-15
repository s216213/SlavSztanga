package pl.cksslavia.slavsztanga

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.ui.Home
import pl.cksslavia.slavsztanga.ui.LoginScreen
import pl.cksslavia.slavsztanga.ui.PasswordScreen
import pl.cksslavia.slavsztanga.ui.SlavTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var session: SessionStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SlavTheme {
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
                when {
                    access == null -> LoginScreen()
                    must -> PasswordScreen()
                    else -> Home()
                }
            }
        }
    }
}
