package pl.cksslavia.slavsztanga.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.cksslavia.slavsztanga.data.LoginBody
import pl.cksslavia.slavsztanga.data.PasswordBody
import pl.cksslavia.slavsztanga.data.SessionStore
import pl.cksslavia.slavsztanga.data.SlavApi
import pl.cksslavia.slavsztanga.shared.BuildConfig
import pl.cksslavia.slavsztanga.util.normalizeLoginInput
import pl.cksslavia.slavsztanga.util.normalizePasswordInput
import java.io.IOException
import javax.inject.Inject

val Pill = RoundedCornerShape(50)

fun lightScheme() = lightColorScheme(
    background = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFECEEF2),
    onSurface = Color(0xFF101828),
    onSurfaceVariant = Color(0xFF475467),
    outline = Color(0xFFD9DEE6),
    primary = Color(0xFFD32F2F),
    onPrimary = Color(0xFFFFFFFF),
    error = Color(0xFFB3261E),
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF5F1410),
)

fun darkScheme() = darkColorScheme(
    background = Color(0xFF101828),
    surface = Color(0xFF1D2939),
    surfaceVariant = Color(0xFF29364A),
    onSurface = Color(0xFFF2F4F7),
    onSurfaceVariant = Color(0xFFC3CAD4),
    outline = Color(0xFF344054),
    primary = Color(0xFFEF5350),
    onPrimary = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    primaryContainer = Color(0xFF7A1F1F),
    onPrimaryContainer = Color(0xFFFFD9D4),
)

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
            fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 6 }
        },
    ) { content() }
}

@Composable
fun successColor(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF2E7D32)

@Composable
fun SlavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkScheme() else lightScheme(),
        typography = Typography(
            headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp),
            titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp),
            titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp),
            bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
            bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
            labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp),
        ),
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
        ),
    ) {
        // Surface ustawia tło i LocalContentColor z motywu — bez tego gołe
        // Texty dziedziczą czerń i znikają w ciemnym motywie (tytuł logowania).
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurface,
            content = content,
        )
    }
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
    ) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.login(LoginBody(normalizeLoginInput(login), normalizePasswordInput(password)))
                if (allowedRoles != null && result.user.role !in allowedRoles) {
                    // Konto bez wymaganej roli (np. zawodnik w aplikacji
                    // trenera) nie dostaje sesji w tej aplikacji.
                    error = deniedMessage ?: "To konto nie ma dostępu do tej aplikacji."
                    return@launch
                }
                session.save(result.accessToken, result.refreshToken, result.mustChangePassword, result.user.id)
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

/**
 * Wspólny premium układ ekranów logowania i ustawiania hasła: poświata
 * w tle, znak z ikoną sztangi, tytuł w kolorze onSurface (w ciemnym
 * motywie jasny — wcześniej dziedziczył czerń i znikał na tle), karta
 * formularza i dyskretna wersja aplikacji na dole. Formularz przewija
 * się nad klawiaturą (imePadding + scroll).
 */
@Composable
fun AuthLayout(
    subtitle: String,
    tagline: String,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.background, colors.primaryContainer.copy(alpha = 0.35f), colors.background),
                ),
            ),
    ) {
        // Miękka czerwona poświata za nagłówkiem.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 90.dp, y = (-110).dp)
                .size(300.dp)
                .background(
                    Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.22f), Color.Transparent)),
                    CircleShape,
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wstecz",
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
                StaggeredItem(0) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.FitnessCenter,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "SlavSztanga",
                                color = colors.onSurface,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                ".",
                                color = colors.primary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Surface(shape = Pill, color = colors.primaryContainer) {
                            Text(
                                subtitle,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                color = colors.onPrimaryContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(tagline, color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
                StaggeredItem(1) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.6f)),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) { content() }
                    }
                }
                StaggeredItem(2) {
                    Text(
                        "SlavSztanga ${BuildConfig.VERSION_NAME} · dziennik treningowy dwuboju olimpijskiego",
                        color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun AuthErrorBanner(message: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.error.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            color = colors.error,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LoginScreen(
    model: LoginViewModel = hiltViewModel(),
    allowedRoles: Set<String>? = null,
    deniedMessage: String? = null,
    subtitle: String = "Aplikacja zawodnika",
) {
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loginTouched by remember { mutableStateOf(false) }
    var passwordTouched by remember { mutableStateOf(false) }
    val loginError = if (loginTouched && login.isBlank()) "Wpisz login" else null
    val passwordError = if (passwordTouched && password.isEmpty()) "Wpisz hasło" else null

    fun submit() {
        loginTouched = true
        passwordTouched = true
        if (!model.busy && login.isNotBlank() && password.isNotEmpty()) {
            model.submit(login, password, allowedRoles, deniedMessage)
        }
    }

    AuthLayout(
        subtitle = subtitle,
        tagline = "Zaloguj się kontem założonym przez trenera.",
    ) {
        model.error?.let { AuthErrorBanner(it) }
        OutlinedTextField(
            login,
            { login = it },
            label = { Text("Login") },
            modifier = Modifier.fillMaxWidth().autofillField(AutofillType.Username) { login = it },
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            isError = loginError != null,
            supportingText = loginError?.let { { Text(it) } },
            enabled = !model.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
        )
        PasswordField(
            password,
            { password = it },
            label = "Hasło",
            onImeAction = { submit() },
            isError = passwordError != null,
            supportingText = passwordError,
            autofillType = AutofillType.Password,
            enabled = !model.busy,
        )
        Button(
            onClick = { submit() },
            enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = Pill,
        ) {
            if (model.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text("Logowanie…", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("Zaloguj się", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Nie masz konta albo zapomniałeś hasła? Zgłoś się do trenera — konta zakłada trener, nie ma publicznej rejestracji.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@HiltViewModel
class PasswordViewModel @Inject constructor(
    private val api: SlavApi,
    private val session: SessionStore,
) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var done by mutableStateOf(false)

    // current == null tylko przy wymuszonej zmianie hasła tymczasowego.
    fun submit(current: String?, next: String, repeat: String) {
        if (busy) return
        if (next != repeat) {
            error = "Nowe hasła nie są takie same"
            return
        }
        if (next.length !in 10..128 || next.none { it.isLetter() } || next.none { it.isDigit() }) {
            error = "Hasło ma mieć 10–128 znaków, literę i cyfrę"
            return
        }
        viewModelScope.launch {
            busy = true
            error = null
            try {
                val result = api.changePassword(PasswordBody(current?.let(::normalizePasswordInput), normalizePasswordInput(next)))
                session.save(result.accessToken, result.refreshToken, false, result.user.id)
                done = true
            } catch (_: IOException) {
                error = "Brak połączenia z serwerem"
            } catch (_: Exception) {
                error = if (current == null) {
                    "Nie udało się ustawić hasła. Hasło ma mieć 10–128 znaków, literę i cyfrę."
                } else {
                    "Nie udało się zmienić hasła. Sprawdź obecne hasło; nowe ma mieć 10–128 znaków, literę i cyfrę."
                }
            } finally {
                busy = false
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PasswordScreen(
    mustChange: Boolean,
    onDone: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    model: PasswordViewModel = hiltViewModel(),
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(model.done) {
        if (model.done) onDone()
    }
    fun submit() {
        touched = true
        if (!model.busy) model.submit(if (mustChange) null else current, next, repeat)
    }
    val currentError = if (touched && !mustChange && current.isEmpty()) "Wpisz obecne hasło" else null
    val nextError = when {
        touched && next.isEmpty() -> "Wpisz nowe hasło"
        touched && (next.length !in 10..128 || next.none { it.isLetter() } || next.none { it.isDigit() }) ->
            "Hasło ma mieć 10–128 znaków, literę i cyfrę"
        else -> null
    }
    val repeatError = when {
        touched && repeat.isEmpty() -> "Powtórz nowe hasło"
        touched && repeat != next -> "Nowe hasła nie są takie same"
        else -> null
    }
    AuthLayout(
        subtitle = if (mustChange) "Pierwsze logowanie" else "Konto zawodnika",
        tagline = if (mustChange) {
            "Ustaw własne hasło. Hasło tymczasowe od trenera nie będzie już potrzebne i nie musisz go wpisywać ponownie."
        } else {
            "Podaj obecne hasło i ustaw nowe."
        },
        onBack = onBack,
    ) {
        Text(
            if (mustChange) "Ustaw hasło" else "Zmień hasło",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        model.error?.let { AuthErrorBanner(it) }
        if (!mustChange) {
            PasswordField(
                current,
                { current = it },
                label = "Obecne hasło",
                imeAction = ImeAction.Next,
                isError = currentError != null,
                supportingText = currentError,
                autofillType = AutofillType.Password,
                enabled = !model.busy,
            )
        }
        PasswordField(
            next,
            { next = it },
            label = "Nowe hasło",
            imeAction = ImeAction.Next,
            isError = nextError != null,
            supportingText = nextError ?: "10–128 znaków, litera i cyfra.",
            autofillType = AutofillType.NewPassword,
            enabled = !model.busy,
        )
        PasswordField(
            repeat,
            { repeat = it },
            label = "Powtórz nowe hasło",
            onImeAction = { submit() },
            isError = repeatError != null,
            supportingText = repeatError,
            autofillType = AutofillType.NewPassword,
            enabled = !model.busy,
        )
        Button(
            onClick = { submit() },
            enabled = !model.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = Pill,
        ) {
            if (model.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text("Zapisywanie…", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("Zapisz", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

