package pl.cksslavia.slavsztanga.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException

class ApiErrorsTest {
    private fun http(code: Int, body: String): HttpException =
        HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    @Test
    fun serverMessageWinsOverGenericText() {
        val e = http(422, """{"error":"Twój trener ma nieaktywne konto"}""")
        assertEquals("Twój trener ma nieaktywne konto", ApiErrors.message(e))
    }

    @Test
    fun limitIsDistinctFromValidation() {
        val e = http(429, """{"error":"Dziś wysłałeś już prośbę o plan.","code":"rate_limited"}""")
        assertTrue(ApiErrors.message(e).contains("prośbę o plan"))
        assertTrue(ApiErrors.message(http(429, "")).contains("Za dużo zgłoszeń"))
    }

    @Test
    fun networkErrorIsConnectionMessage() {
        assertEquals("Brak połączenia z serwerem.", ApiErrors.message(IOException("offline")))
    }

    @Test
    fun pushNoteExplainsMissingPush() {
        assertEquals("", ApiErrors.pushNote(MessageResult(pushAccepted = 1, pushDevices = 1)))
        assertTrue(
            ApiErrors.pushNote(MessageResult(pushError = "FCM_NOT_CONFIGURED"))
                .contains("push nie jest włączony"),
        )
        assertTrue(
            ApiErrors.pushNote(MessageResult(pushDevices = 0))
                .contains("nie ma zarejestrowanej aplikacji"),
        )
    }
}
