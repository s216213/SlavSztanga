package pl.cksslavia.slavsztanga.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.LoginBody
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.util.normalizeLoginInput
import pl.cksslavia.slavsztanga.util.normalizePasswordInput
import java.io.IOException
import javax.inject.Inject

/**
 * Czy system ma wyłączone animacje (skala animacji 0 w ustawieniach
 * dostępności / opcjach programisty). Wtedy przechodzimy bez ruchu:
 * przejścia natychmiastowe, skeleton bez pulsowania, brak konfetti.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val resolver = context.contentResolver
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
                Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Delikatne, kaskadowe wejście wiersza listy (maks. 8 kroków opóźnienia). */
@Composable
fun StaggeredItem(index: Int, content: @Composable () -> Unit) {
    val reducedMotion = rememberReducedMotion()
    var visible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) {
        if (!visible) {
            delay((index.coerceIn(0, 8) * 45).toLong())
            visible = true
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(SLAV_MOTION_FAST_MS, easing = SlavEasing)) +
                slideInVertically(tween(SLAV_MOTION_FAST_MS, easing = SlavEasing)) { it / 6 }
        },
    ) { content() }
}

/**
 * Podpięcie pola pod systemowy autofill (menedżer haseł): login, hasło
 * i nowe hasło. Compose 1.7 nie ma jeszcze publicznego ContentType,
 * więc używamy AutofillNode z LocalAutofillTree.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modifier.autofillField(type: AutofillType, onFill: (String) -> Unit): Modifier {
    val autofill = LocalAutofill.current
    val node = remember(type) { AutofillNode(onFill = onFill, autofillTypes = listOf(type)) }
    LocalAutofillTree.current += node
    return this
        .onGloballyPositioned { node.boundingBox = it.boundsInWindow() }
        .onFocusChanged { state ->
            if (state.isFocused) autofill?.requestAutofillForNode(node)
            else autofill?.cancelAutofillForNode(node)
        }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    isError: Boolean = false,
    supportingText: String? = null,
    autofillType: AutofillType? = null,
    enabled: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value,
        onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().then(
            if (autofillType != null) Modifier.autofillField(autofillType, onValueChange) else Modifier,
        ),
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        isError = isError,
        enabled = enabled,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onImeAction() }, onNext = { onImeAction() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }, enabled = enabled) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Ukryj hasło" else "Pokaż hasło",
                )
            }
        },
    )
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: SlavApi,
    private val session: SessionStore,
) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    fun submit(
        login: String,
        password: String,
        allowedRoles: Set<String>? = null,
        deniedMessage: String? = null,
        deniedMessages: Map<String, String> = emptyMap(),
    ) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.login(LoginBody(normalizeLoginInput(login), normalizePasswordInput(password)))
                val userRoles = pl.cksslavia.slavsztanga.data.accountRoles(result.user.role, result.user.roles)
                if (allowedRoles != null && userRoles.none { it in allowedRoles }) {
                    // Konto bez wymaganej roli (np. zawodnik w aplikacji
                    // trenera) nie dostaje sesji w tej aplikacji.
                    error = deniedMessages[result.user.role] ?: deniedMessage ?: "To konto nie ma dostępu do tej aplikacji."
                    return@launch
                }
                session.save(result.accessToken, result.refreshToken, result.mustChangePassword, result.user.id, result.user.role)
            } catch (e: retrofit2.HttpException) {
                error = when (e.code()) {
                    401, 403 -> "Błędny login lub hasło. Hasło tymczasowe rozróżnia małe i wielkie litery — sprawdź je znak po znaku. Jeśli dane są poprawne, konto może być zablokowane; skontaktuj się z trenerem."
                    429 -> "Za dużo prób logowania z tej sieci. Odczekaj minutę."
                    else -> "Nie udało się zalogować (${e.code()})"
                }
            } catch (_: java.io.IOException) {
                error = "Brak połączenia z serwerem. Sprawdź internet i spróbuj ponownie."
            } catch (_: Exception) {
                error = "Nie udało się zalogować. Spróbuj ponownie za chwilę."
            } finally {
                busy = false
            }
        }
    }
}
