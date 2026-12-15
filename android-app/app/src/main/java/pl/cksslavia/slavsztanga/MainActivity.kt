package pl.cksslavia.slavsztanga

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
                when {
                    access == null -> LoginScreen()
                    must -> PasswordScreen()
                    else -> Home()
                }
            }
        }
    }
}
