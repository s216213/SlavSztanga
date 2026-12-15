package pl.cksslavia.slavsztanga.data

import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import org.json.JSONObject
import pl.cksslavia.slavsztanga.BuildConfig

class TokenAuthenticator(private val session: SessionStore) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val refresh = session.refreshToken() ?: return null
        val payload = JSONObject().put("refresh_token", refresh).toString()
        val call = OkHttpClient().newCall(
            Request.Builder()
                .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/v1/auth/refresh")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build(),
        )
        call.execute().use { refreshed ->
            if (!refreshed.isSuccessful) {
                session.clear()
                return null
            }
            val body = JSONObject(refreshed.body?.string().orEmpty())
            val access = body.optString("access_token")
            val next = body.optString("refresh_token")
            if (access.isBlank() || next.isBlank()) {
                session.clear()
                return null
            }
            session.save(access, next, body.optBoolean("must_change_password"))
            return response.request.newBuilder().header("Authorization", "Bearer $access").build()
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
}
