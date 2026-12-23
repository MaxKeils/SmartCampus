package ru.smartcampus.feature.schedule

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.domain.GROUP
import ru.smartcampus.ui.*

internal val Pen = Color(0xFF0C5341)
internal val Ticket = Color(0xFFB9EFD0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleStamp(state: PineState, actions: PineActions, showGroup: Boolean = false) {
    val snapshot = state.schedule ?: return
    val faded = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (showGroup) Arrangement.SpaceBetween else Arrangement.End,
    ) {
        if (showGroup) Text(GROUP, Modifier.align(Alignment.CenterVertically), fontSize = 14.sp,
            lineHeight = 17.sp, color = faded)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${state.stampTitle} в ${snapshot.savedAt.clockLabel()}", Modifier.weight(1f, fill = false),
                fontSize = 14.sp, color = faded, letterSpacing = (-.2).sp, lineHeight = 17.sp)
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .clickable(enabled = !state.week.loading, role = Role.Button, onClick = actions::refresh)
                    .semantics { contentDescription = "Обновить расписание" },
                contentAlignment = Alignment.Center,
            ) {
                RefreshIcon(state.week.loading)
            }
        }
    }
}

internal val PineState.stampTitle get() = if (week.unsaved) "Получено" else "Обновлено"

// Use Russian line breaks for course names even on an English-language device.
private val courseLocale = LocaleList("ru")

internal fun TextStyle.subjectStyle(hyphens: Hyphens = Hyphens.Auto) = copy(
    localeList = courseLocale,
    hyphens = hyphens,
    lineBreak = LineBreak.Heading,
)

@Composable
internal fun Modifier.scheduleEntry(delayMillis: Int): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(durationMillis = 190, delayMillis = delayMillis))
    }
    return graphicsLayer {
        alpha = .55f + .45f * progress.value
        translationY = 3.dp.toPx() * (1f - progress.value)
    }
}
