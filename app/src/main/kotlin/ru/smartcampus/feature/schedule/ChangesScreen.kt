package ru.smartcampus.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.version
import ru.smartcampus.ui.*

@Composable
internal fun ChangesScreen(state: PineState, actions: PineActions) {
    val changes = state.changes
    val today = state.today
    Column(Modifier.fillMaxSize()) {
        Bar("Изменения", actions::back)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val margin = if (maxWidth <= 350.dp) 12.dp else 20.dp
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column(Modifier.padding(horizontal = 14.dp)) { WeekNotice(state, actions) }
                when {
                    state.schedule == null -> WeekWait(state, actions, "Не удалось получить изменения", "Получаем изменения", Skeleton.Changes)
                    changes.isEmpty() -> EmptyPage("CheckCheck", "За неделю изменений нет", weekLabel)
                    else -> Column(Modifier.padding(horizontal = margin)) {
                        FeedHeader(state.unread.size, actions::markAll)
                        changes.forEachIndexed { index, lesson ->
                            if (lesson.current.date < today && (index == 0 || changes[index - 1].current.date >= today)) {
                                Text("Ранее", Modifier.padding(top = 12.dp, bottom = 9.dp).semantics { heading() },
                                    style = MaterialTheme.typography.titleLarge, fontSize = 18.sp)
                            }
                            ChangeCard(lesson, lesson.version() !in state.week.seen, index) { actions.lesson(lesson.id) }
                            Spacer(Modifier.height(9.dp))
                        }
                        ScheduleStamp(state, actions)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedHeader(unread: Int, markRead: () -> Unit) {
    val ink = MaterialTheme.colorScheme.secondary
    val large = LocalDensity.current.fontScale > 1.2f
    FlowRow(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(if (unread > 0) "Новых изменений $unread" else "Всё прочитано",
            Modifier.then(if (large) Modifier.fillMaxWidth() else Modifier)
                .align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val action = if (unread == 0) Modifier else Modifier.clickable(role = Role.Button, onClick = markRead)
        Row(
            action.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Glyph("CheckCheck", 19, ink)
            if (unread > 0) Text("Прочитать все", color = ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChangeCard(lesson: Lesson, unread: Boolean, index: Int, open: () -> Unit) {
    val previous = lesson.previous ?: return
    val current = lesson.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val side = if (LocalDensity.current.fontScale > 1.2f) 13.dp else 17.dp
    Column(
        Modifier.fillMaxWidth().scheduleEntry(delayMillis = index.coerceAtMost(2) * 35).clip(shape).background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape).clickable(role = Role.Button, onClick = open)
            .padding(horizontal = side, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(current.date.dayName(), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            // Keep the same line breaks after reading, including when the date wraps.
            val marker = if (unread) Modifier else Modifier.alpha(0f).clearAndSetSemantics { }
            Row(marker, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Новое", style = MaterialTheme.typography.labelMedium, color = colors.tertiary)
                Box(Modifier.size(9.dp).background(Color(0xFFEC672D), CircleShape))
            }
        }
        Text(lesson.subject, style = MaterialTheme.typography.titleMedium.subjectStyle(),
            fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = (-.48).sp, fontWeight = FontWeight.SemiBold)
        Text(buildAnnotatedString {
            append("Было ")
            withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                if (previous.date != current.date) append("${previous.date.shortDate()} ")
                append("${previous.time} в ${previous.room.name}")
            }
        }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text("Теперь ${current.time} в ${current.room.name}", style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold)
    }
}

