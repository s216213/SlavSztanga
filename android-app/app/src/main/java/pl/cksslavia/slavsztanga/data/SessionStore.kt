package pl.cksslavia.slavsztanga.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("slavsztanga", Context.MODE_PRIVATE)
    private val accessState = MutableStateFlow(prefs.getString("access", null))
    private val mustState = MutableStateFlow(prefs.getBoolean("must", false))
    val access = accessState.asStateFlow()
    val mustChange = mustState.asStateFlow()

    fun accessToken(): String? = prefs.getString("access", null)
    fun refreshToken(): String? = prefs.getString("refresh", null)

    fun save(accessToken: String, refreshToken: String, must: Boolean) {
        prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putBoolean("must", must)
            .apply()
        accessState.value = accessToken
        mustState.value = must
    }

    fun clear() {
        prefs.edit().clear().apply()
        accessState.value = null
        mustState.value = false
    }
}
