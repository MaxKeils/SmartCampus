package ru.smartcampus.feature.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import ru.smartcampus.domain.Problem
import ru.smartcampus.ui.*

@Composable
internal fun Welcome() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PineLoader(Modifier.size(98.dp, 71.dp), moving = false)
        Text("SmartCampus", Modifier.offset(y = 72.dp), color = Color.White,
            fontFamily = Geologica, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Unavailable(model: SessionViewModel, session: SessionState) {
    Column(Modifier.fillMaxSize().notebook().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center) {
        EmptyPage("Lock", "Не удалось проверить вход", "Ваши данные скрыты") {
            ActionButton("Повторить", model::restore, "RefreshCw")
            if (session.error != null) {
                Text("Не удалось завершить прошлый сеанс. Попробуйте ещё раз.", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(10.dp))
            ActionButton("Войти заново", model::discardPreviousSession, null, soft = true)
        }
    }
}

@Composable
internal fun SignIn(model: SessionViewModel, session: SessionState) {
    val colors = MaterialTheme.colorScheme
    val connection by model.simulation.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val login = rememberTextFieldState()
    val name = login.text.toString()
    val secret = remember { TextFieldState() }
    val password = secret.text.toString()
    LaunchedEffect(login, secret) {
        snapshotFlow { login.text to secret.text }.drop(1).collect { model.clearError() }
    }
    var visible by remember { mutableStateOf(false) }
    var missingFields by rememberSaveable { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(session.busy) {
        slow = false
        if (session.busy) { delay(3000); slow = true }
    }
    fun submit() {
        if (session.busy) return
        missingFields = name.isBlank() || password.isBlank()
        if (!missingFields) {
            visible = false
            focus.clearFocus()
            model.login(name, password)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)) {
            Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = 135.dp), contentAlignment = Alignment.Center) {
                PineLoader(Modifier.size(82.dp, 60.dp), moving = false)
            }
            Column(Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 25.dp)) {
                Text("Вход в SmartCampus", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(22.dp))
                Field("Логин", missingFields && name.isBlank()) { modifier, shape, palette, missing ->
                    OutlinedTextField(state = login, modifier = modifier, shape = shape, colors = palette,
                        placeholder = { if (!missing) Text("Ваш логин") }, enabled = !session.busy, isError = missing,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next))
                }
                Spacer(Modifier.height(21.dp))
                Field("Пароль", missingFields && password.isBlank()) { modifier, shape, palette, missing ->
                    OutlinedSecureTextField(state = secret, modifier = modifier, shape = shape, colors = palette,
                        placeholder = { if (!missing) Text("Ваш пароль") }, enabled = !session.busy, isError = missing,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        onKeyboardAction = { submit() },
                        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }, enabled = !session.busy, modifier = Modifier.semantics {
                                contentDescription = if (visible) "Скрыть пароль" else "Показать пароль"
                            }) { Glyph(if (visible) "EyeOff" else "Eye") }
                        })
                }
                Spacer(Modifier.height(24.dp))
                Button({ submit() }, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = !session.busy,
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = colors.primary.copy(alpha = .84f),
                        disabledContentColor = colors.onPrimary,
                    )) {
                    if (session.busy) PineLoader(Modifier.size(24.dp), colors.onPrimary)
                    if (session.busy) Spacer(Modifier.width(8.dp))
                    Text(if (session.busy) "Проверяем данные" else "Войти")
                    if (!session.busy) Spacer(Modifier.width(8.dp))
                    if (!session.busy) Glyph("ArrowRight", 18)
                }
                AnimatedVisibility(slow) { Text("Это дольше обычного", Modifier.padding(top = 9.dp)) }
                val error = when {
                    session.busy -> null
                    session.error == Problem.Save -> Problem.Save
                    connection.offline -> Problem.Offline
                    else -> session.error
                }
                if (error != null) {
                    Spacer(Modifier.height(14.dp))
                    SessionWarning(when (error) {
                        Problem.Invalid -> "Неверный логин или пароль"
                        Problem.Offline -> "Нет связи. Повторите вход позже."
                        Problem.Save -> "При следующем входе потребуется пароль"
                        Problem.Timeout -> "Вход занял слишком много времени. Попробуйте ещё раз."
                        Problem.Failed -> "Не удалось проверить данные. Попробуйте ещё раз."
                    })
                    if (error == Problem.Save) {
                        Spacer(Modifier.height(14.dp))
                        ActionButton("Войти без сохранения", model::once, null, soft = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String, missing: Boolean,
    content: @Composable (Modifier, RoundedCornerShape, TextFieldColors, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Text(label, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(6.dp))
    content(
        Modifier.fillMaxWidth().semantics { contentDescription = label },
        RoundedCornerShape(16.dp), OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
            unfocusedBorderColor = colors.outlineVariant,
            disabledContainerColor = colors.surface, disabledBorderColor = colors.outlineVariant,
            disabledTextColor = colors.onSurface, disabledTrailingIconColor = colors.onSurfaceVariant,
        ), missing,
    )
    if (missing) Text("Введите ${label.lowercase()}", Modifier.padding(top = 8.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }, color = colors.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun SessionWarning(message: String, icon: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.tertiaryContainer, RoundedCornerShape(16.dp))
        .padding(13.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon) Glyph("TriangleAlert", 18, colors.tertiary)
        Text(message, color = colors.tertiary, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
    }
}
