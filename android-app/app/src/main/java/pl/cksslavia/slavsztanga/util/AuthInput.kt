package pl.cksslavia.slavsztanga.util

/**
 * Normalizacja danych logowania. Hasło tymczasowe jest zwykle wklejane
 * z weba albo wiadomości i potrafi mieć spacje/nowe linie na brzegach —
 * bez przycięcia backend odrzuca je jako błędne, mimo że użytkownik
 * widzi poprawne hasło. Wielkość liter zostaje bez zmian: hasła
 * tymczasowe rozróżniają małe i wielkie litery.
 */
fun normalizeLoginInput(login: String): String = login.trim().lowercase()

fun normalizePasswordInput(password: String): String = password.trim()
