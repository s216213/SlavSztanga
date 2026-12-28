package pl.cksslavia.slavsztanga.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionStore @Inject constructor(@ApplicationContext context: Context) {
    // Tokeny sesji w EncryptedSharedPreferences (klucz w Android Keystore),
    // nie plaintext w MODE_PRIVATE. Istniejąca sesja z plain prefs jest
    // migrowana przy pierwszym uruchomieniu, żeby nie wylogowywać użytkownika.
    private val prefs: SharedPreferences = openEncryptedPrefs(context)

    private fun openEncryptedPrefs(context: Context): SharedPreferences {
        val encrypted = try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "slavsztanga_secure",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Keystore niedostępny/uszkodzony: nie kasujemy sesji, wracamy
            // do plain prefs (jak przed migracją) zamiast wylogowania.
            return context.getSharedPreferences("slavsztanga", Context.MODE_PRIVATE)
        }
        val plain = context.getSharedPreferences("slavsztanga", Context.MODE_PRIVATE)
        if (plain.all.isNotEmpty()) {
            val editor = encrypted.edit()
            for ((key, value) in plain.all) {
                if (encrypted.contains(key)) continue
                when (value) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                }
            }
            if (editor.commit()) {
                plain.edit().clear().commit()
            }
        }
        return encrypted
    }
    private val accessState = MutableStateFlow(prefs.getString("access", null))
    private val mustState = MutableStateFlow(prefs.getBoolean("must", false))
    private val userIdState = MutableStateFlow(prefs.getString("user_id", null))
    /** Bieżące konto jako strumień — kolejka offline przełącza się z kontem. */
    val userIdFlow = userIdState.asStateFlow()
    private val roleState = MutableStateFlow(prefs.getString("role", null))
    /** Rola konta z logowania (np. superadmin nie wchodzi do apki trenera). */
    val roleFlow = roleState.asStateFlow()
    fun role(): String? = prefs.getString("role", null)
    val access = accessState.asStateFlow()
    val mustChange = mustState.asStateFlow()

    fun accessToken(): String? = prefs.getString("access", null)
    fun refreshToken(): String? = prefs.getString("refresh", null)
    fun userId(): String? = prefs.getString("user_id", null)

    /** Token FCM tego urządzenia w tej aplikacji — do wyrejestrowania
     *  przy wylogowaniu, żeby stare konto nie dostawało pushy. */
    fun pushToken(): String? = prefs.getString("push_token", null)

    /** Kontekst klubu panelu klubu (gdy konto należy do kilku klubów). */
    fun activeClubId(): String? = prefs.getString("active_club", null)

    fun saveActiveClubId(clubId: String) {
        prefs.edit().putString("active_club", clubId).apply()
    }

    fun savePushToken(token: String) {
        prefs.edit().putString("push_token", token).commit()
    }

    fun save(accessToken: String, refreshToken: String, must: Boolean, userId: String? = null, role: String? = null) {
        val editor = prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putBoolean("must", must)
        // Odświeżenie tokenu nie zna userId i nie może go kasować.
        if (userId != null) { editor.putString("user_id", userId); userIdState.value = userId }
        if (role != null) { editor.putString("role", role); roleState.value = role }
        // commit(), nie apply(): rotacja refresh tokenu musi przetrwać
        // natychmiastowe zabicie procesu (np. aktualizację aplikacji).
        // Zapis asynchroniczny mógł zostawić stary, już unieważniony token,
        // a jego ponowne użycie kasowało całą sesję po stronie backendu.
        editor.commit()
        accessState.value = accessToken
        mustState.value = must
    }

    fun clear() {
        prefs.edit().clear().commit()
        userIdState.value = null
        roleState.value = null
        accessState.value = null
        mustState.value = false
    }
}
