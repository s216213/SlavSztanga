package pl.cksslavia.slavsztanga.data

import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import org.json.JSONObject
import pl.cksslavia.slavsztanga.shared.BuildConfig
import java.io.IOException

/** Kiedy błąd odświeżenia sesji oznacza definitywne wylogowanie. */
object SessionRefreshPolicy {
    /**
     * Tylko 401/403 z endpointu refresh oznacza, że refresh token został
     * odrzucony (wygasł, unieważniony, konto zablokowane). Błędy przejściowe
     * (429, 5xx podczas deployu, brak sieci) nie mogą kasować sesji —
     * inaczej każda aktualizacja aplikacji połączona z restartem backendu
     * wylogowywała użytkownika.
     */
    fun shouldClearSession(statusCode: Int): Boolean = statusCode == 401 || statusCode == 403
}

class TokenAuthenticator(private val session: SessionStore) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        // 401 z logowania (np. błędne hasło tymczasowe) albo z samego
        // odświeżania to nie wygaśnięcie sesji — nie odświeżamy i nie
        // kasujemy sesji w odpowiedzi na nieudane logowanie.
        if (path.endsWith("/auth/login") || path.endsWith("/auth/refresh")) return null
        if (responseCount(response) >= 2) return null
        // Single-flight: po restarcie aplikacji (np. po aktualizacji) wiele
        // równoległych zapytań dostaje 401 naraz. Bez blokady każde z nich
        // odświeżało sesję tym samym refresh tokenem, a backend traktował
        // drugie użycie jako kradzież tokenu i unieważniał całą rodzinę
        // sesji — stąd wylogowanie po aktualizacji.
        synchronized(refreshLock) {
            val current = session.accessToken()
            val used = response.request.header("Authorization")
                ?.removePrefix("Bearer ")
                ?.trim()
            // Inny wątek zdążył już odświeżyć sesję: ponów zapytanie
            // z aktualnym tokenem, bez kolejnej rotacji refresh tokenu.
            if (!current.isNullOrBlank() && current != used) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $current")
                    .build()
            }
            val refresh = session.refreshToken() ?: return null
            val payload = JSONObject().put("refresh_token", refresh).toString()
            val call = OkHttpClient().newCall(
                Request.Builder()
                    .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/v1/auth/refresh")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build(),
            )
            val refreshed = try {
                call.execute()
            } catch (_: IOException) {
                // Brak sieci to nie wylogowanie: sesja zostaje,
                // zapytanie po prostu się nie powiedzie.
                return null
            }
            refreshed.use {
                if (!refreshed.isSuccessful) {
                    if (SessionRefreshPolicy.shouldClearSession(refreshed.code)) {
                        session.clear()
                    }
                    return null
                }
                val body = runCatching {
                    JSONObject(refreshed.body?.string().orEmpty())
                }.getOrNull() ?: return null
                val access = body.optString("access_token")
                val next = body.optString("refresh_token")
                if (access.isBlank() || next.isBlank()) return null
                session.save(access, next, body.optBoolean("must_change_password"))
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $access")
                    .build()
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count += 1
            prior = prior.priorResponse
        }
        return count
    }

    private companion object {
        val refreshLock = Any()
    }
}
