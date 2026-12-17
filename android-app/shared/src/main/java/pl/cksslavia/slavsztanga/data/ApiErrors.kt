package pl.cksslavia.slavsztanga.data

import com.google.gson.JsonParser
import retrofit2.HttpException

/**
 * Prawdziwy powód błędu z backendu po polsku. Backend zwraca
 * {"error": "...", "code": "..."} — wcześniej aplikacja pokazywała jeden
 * generyczny komunikat dla każdego 422 (limit, brak trenera i błędne dane
 * wyglądały tak samo).
 */
object ApiErrors {
    fun message(error: Throwable, fallback: String = "Nie udało się wysłać. Spróbuj ponownie."): String {
        if (error !is HttpException) return "Brak połączenia z serwerem."
        val serverMessage = runCatching {
            val raw = error.response()?.errorBody()?.string().orEmpty()
            JsonParser.parseString(raw).asJsonObject.get("error")?.asString
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return when {
            serverMessage != null -> serverMessage
            error.code() == 429 -> "Za dużo zgłoszeń na dziś. Poczekaj do jutra."
            error.code() == 401 -> "Sesja wygasła — zaloguj się ponownie."
            error.code() == 403 -> "Brak uprawnień do tej operacji."
            error.code() >= 500 -> "Błąd serwera (${error.code()}). Spróbuj za chwilę."
            else -> fallback
        }
    }

    /** Czytelny dopisek o pushu po wysłaniu zgłoszenia do skrzynki. */
    fun pushNote(result: MessageResult): String = when {
        result.pushAccepted > 0 -> ""
        result.pushError == "FCM_NOT_CONFIGURED" ->
            " Zapisano w skrzynce — push nie jest włączony na serwerze."
        result.pushDevices == 0 ->
            " Zapisano w skrzynce — odbiorca nie ma zarejestrowanej aplikacji."
        result.pushError != null ->
            " Zapisano w skrzynce — push nie doszedł (${result.pushError})."
        else -> ""
    }
}
