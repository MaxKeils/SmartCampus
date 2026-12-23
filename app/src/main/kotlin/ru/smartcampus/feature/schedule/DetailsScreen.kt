package ru.smartcampus.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Slot
import ru.smartcampus.ui.*
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@Composable
internal fun DetailsScreen(state: PineState, actions: PineActions, id: String) {
    val schedule = state.schedule
    val lesson = schedule?.lessons?.find { it.id == id }
    Column(Modifier.fillMaxSize()) {
        Bar("Занятие", actions::back)
        if (lesson == null) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.padding(horizontal = 18.dp)) { WeekNotice(state, actions) }
                if (schedule == null) {
                    WeekWait(state, actions, "Не удалось открыть занятие", "Открываем занятие", Skeleton.Details)
                } else {
                    EmptyPage("Calendar", "Занятие недоступно", "Занятия больше нет в расписании") {
                        ActionButton("К расписанию", { actions.schedule(state.today) }, null)
                        Spacer(Modifier.height(10.dp))
                        ActionButton("Обновить", actions::refresh, "RefreshCw", soft = true)
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val room = lesson.current.room
                val openAddress = { actions.place(room.id, lesson.id) }
                val openDay = { actions.schedule(lesson.current.date) }
                val actionsHeight = maxHeight * .4f
                val margin = if (maxWidth <= 350.dp) 15.dp else 21.dp
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(horizontal = margin, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        WeekNotice(state, actions)
                        LessonTitle(lesson, if (lesson == state.moment.item) state.moment.statusLabel() else "")
                        TimeAndPlace(lesson.current, openAddress)
                        lesson.previous?.let { TransferNote(it, lesson.current, lesson.note) }
                        Text("${state.stampTitle} ${schedule.savedAt.stampLabel()}",
                            modifier = Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                    Box(Modifier.heightIn(max = actionsHeight).background(MaterialTheme.colorScheme.background)
                        .verticalScroll(rememberScrollState()).padding(horizontal = margin, vertical = 9.dp)) {
                        LessonActions(lesson.current, openAddress, openDay)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonTitle(lesson: Lesson, status: String) {
    val icon = when (lesson.id) {
        "logic", "math" -> "Puzzle"
        "networks", "methods" -> "Network"
        "databases" -> "Database"
        "design" -> "Laptop"
        "english" -> "BookText"
        "practice" -> "CodeXml"
        "quality" -> "ListTodo"
        "systems" -> "Layers"
        else -> "BookOpen"
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(56.dp).background(colors.secondaryContainer, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(icon, 28, colors.secondary)
            }
            if (status.isNotEmpty()) {
                Text(status, Modifier.align(Alignment.CenterVertically)
                    .rotate(if (LocalDensity.current.fontScale > 1.2f) 0f else -3f)
                    .background(Ticket, RoundedCornerShape(5.dp, 10.dp, 6.dp, 9.dp)).padding(horizontal = 11.dp, vertical = 5.dp),
                    fontFamily = Caveat, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 25.sp, color = Pen)
            }
        }
        Spacer(Modifier.height(15.dp))
        Text(lesson.subject, style = MaterialTheme.typography.headlineMedium.subjectStyle())
        Spacer(Modifier.height(6.dp))
        Text(lesson.current.date.dayName(), color = colors.onSurfaceVariant)
    }
}

@Composable
private fun TimeAndPlace(slot: Slot, openAddress: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(21.dp)
    val duration = ChronoUnit.MINUTES.between(LocalTime.parse(slot.from), LocalTime.parse(slot.until)).toInt()
    val title = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 24.sp)
    Column(Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.outlineVariant, shape)) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp, 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glyph("Clock3", 21, colors.secondary)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(slot.time, style = title)
                Text(duration.minutesLabel(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 18.dp))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openAddress)
                .padding(18.dp, 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glyph("MapPin", 21, colors.secondary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(slot.room.name, style = title)
                Text(slot.room.addressLabel(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Glyph("ChevronRight", 17, colors.secondary)
        }
    }
}

@Composable
private fun TransferNote(previous: Slot, current: Slot, note: String?) {
    val colors = MaterialTheme.colorScheme
    val roomOnly = current.date == previous.date && current.time == previous.time
    Column(
        Modifier.fillMaxWidth().scheduleEntry(delayMillis = 80)
            .background(colors.tertiaryContainer, RoundedCornerShape(19.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Glyph("ArrowLeftRight", 17, colors.tertiary)
            Text(if (roomOnly) "Смена аудитории" else "Перенос занятия", color = colors.tertiary,
                style = MaterialTheme.typography.labelLarge)
        }
        for (slot in listOf(previous, current)) {
            val old = slot === previous
            val style = if (old) SpanStyle(textDecoration = TextDecoration.LineThrough)
                else SpanStyle(fontWeight = FontWeight.Bold)
            Text(buildAnnotatedString {
                append(if (old) "Было " else "Теперь ")
                withStyle(style) {
                    append("${slot.date.stampDate()} ${slot.time} в ${slot.room.name}")
                }
            }, style = MaterialTheme.typography.bodyMedium)
        }
        if (!note.isNullOrBlank()) Text(note, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp))
    }
}

@Composable
private fun LessonActions(slot: Slot, openAddress: () -> Unit, openDay: () -> Unit) {
    val room = slot.room
    val route = room.routable
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Button(
            openAddress, Modifier.fillMaxWidth().heightIn(min = 52.dp),
            contentPadding = PaddingValues(horizontal = 17.dp, vertical = 10.dp),
            shape = RoundedCornerShape(26.dp),
        ) {
            Glyph(if (route) "Navigation" else "MapPin", 19)
            Text(if (route) "Маршрут в ${room.name}" else "Об аудитории ${room.name}",
                Modifier.weight(1f).padding(horizontal = 8.dp))
            Glyph(if (route) "ArrowRight" else "ChevronRight", 18)
        }
        ActionButton("Показать весь день", openDay, "CalendarDays", soft = true)
    }
}

