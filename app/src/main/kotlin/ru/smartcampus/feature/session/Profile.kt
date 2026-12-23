package ru.smartcampus.feature.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import ru.smartcampus.domain.GROUP
import ru.smartcampus.domain.Theme
import ru.smartcampus.ui.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Profile(state: PineState, model: SessionViewModel, session: SessionState, close: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var confirm by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    if (confirm) {
        ConfirmLogout(session, model::logout) {
            if (!session.busy) {
                model.clearError()
                confirm = false
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = close,
        scrimColor = if (darkPaper) Color(0xB0010E0B) else Color(0x66001C16),
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = colors.background, contentColor = colors.onBackground, dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(scroll).padding(21.dp, 18.dp, 21.dp, 25.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph("GraduationCap", 24, colors.secondary)
                Text("Профиль", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                PineIconButton("X", "Закрыть окно", close)
            }
            Text(GROUP, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text("Оформление", Modifier.padding(top = 22.dp, bottom = 9.dp), style = MaterialTheme.typography.titleMedium)
            ThemePicker(state.prefs.theme, model::theme)
            Text("Расписание", Modifier.padding(top = 22.dp, bottom = 7.dp), style = MaterialTheme.typography.titleMedium)
            Text(state.week.savedAt?.let { "Сохранено ${it.stampLabel()}" } ?: "Расписание не сохранено",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (state.temporary) Text("В следующий раз потребуется пароль", Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(22.dp))
            ExitButton("Выйти", { confirm = true }, icon = true)
        }
    }
}

@Composable
private fun ThemePicker(active: Theme, select: (Theme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.surfaceVariant, RoundedCornerShape(20.dp)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        for (theme in Theme.entries) {
            val selected = active == theme
            val label = when (theme) {
                Theme.System -> "Система"
                Theme.Light -> "День"
                Theme.Night -> "Ночь"
            }
            Box(Modifier.weight(if (theme == Theme.System) 1.1f else 1f)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) colors.primary else colors.surfaceVariant)
                .selectable(selected, role = Role.RadioButton) { select(theme) }
                .heightIn(min = 48.dp).padding(vertical = 6.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ConfirmLogout(session: SessionState, logout: () -> Unit, cancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = cancel, properties = DialogProperties(
        dismissOnBackPress = !session.busy,
        dismissOnClickOutside = !session.busy,
        usePlatformDefaultWidth = false,
    )) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val dim = if (darkPaper) .69f else .36f
        SideEffect { window?.setDimAmount(dim) }
        Surface(Modifier.padding(16.dp).widthIn(max = 450.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp),
            color = colors.background, contentColor = colors.onBackground) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(21.dp, 28.dp)) {
                Text("Выйти из SmartCampus?", style = MaterialTheme.typography.headlineSmall)
                Text("Для следующего входа потребуются логин и пароль", Modifier.padding(top = 8.dp, bottom = 16.dp))
                if (session.error != null) {
                    SessionWarning("Не удалось выйти", icon = false)
                    Spacer(Modifier.height(14.dp))
                }
                Button(cancel, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = !session.busy) {
                    Text("Остаться")
                }
                Spacer(Modifier.height(14.dp))
                ExitButton(when {
                    session.busy -> "Выходим"
                    session.error != null -> "Повторить выход"
                    else -> "Выйти"
                }, logout, enabled = !session.busy)
            }
        }
    }
}

@Composable
private fun ExitButton(label: String, onClick: () -> Unit, enabled: Boolean = true, icon: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.tertiaryContainer, contentColor = colors.tertiary,
            disabledContainerColor = colors.tertiaryContainer, disabledContentColor = colors.tertiary)) {
        if (icon) {
            Glyph("DoorOpen", 18)
            Spacer(Modifier.width(8.dp))
        }
        Text(label)
    }
}
