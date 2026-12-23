package ru.smartcampus.feature.schedule

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.smartcampus.domain.GROUP
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Moment
import ru.smartcampus.ui.*
import java.time.LocalDate

@Composable
internal fun ScheduleScreen(state: PineState, actions: PineActions, preparing: Boolean) {
    if (state.weekly) key(state.day) {
        WeekScreen(state, actions)
    } else DayScreen(state, actions, preparing)
}

@Composable
private fun WeekScreen(state: PineState, actions: PineActions) {
    val schedule = state.schedule
    // Keep the viewport if a retry temporarily replaces the loaded list with an error or placeholders.
    val viewport = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableHeight = maxHeight
        Column(Modifier.fillMaxSize()) {
            if (schedule == null || schedule.lessons.isEmpty()) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WeekHeader(state, actions) { actions.schedule(state.today, true) }
                    Column(Modifier.padding(horizontal = 16.dp)) { WeekNotice(state, actions) }
                    if (schedule == null) {
                        WeekWait(state, actions, "Не удалось получить неделю", shape = Skeleton.Week)
                    } else {
                        EmptyPage("Calendar", "На этой неделе занятий нет") {
                            ActionButton("Обновить", actions::refresh, "RefreshCw")
                        }
                    }
                }
                return@Column
            }
            viewport.SaveableStateProvider("lessons") {
                WeekContent(state, actions, schedule.week(), availableHeight)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeekContent(
    state: PineState, actions: PineActions, days: Map<LocalDate, List<Lesson>>,
    height: Dp,
) {
    // Headers and rows are distinct lazy items. Pin the chosen day on entry only.
    fun indexOf(day: LocalDate): Int =
        days.entries.takeWhile { it.key != day }.sumOf { it.value.size + 1 }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = indexOf(state.day))
    val scope = rememberCoroutineScope()
    val today: () -> Unit = {
        if (state.today == state.day) {
            scope.launch { list.animateScrollToItem(indexOf(state.today)) }
        } else {
            actions.schedule(state.today, true)
        }
    }
    // Keep the same list indices across rotation and accessibility font changes.
    Column(Modifier.heightIn(max = height * .5f).verticalScroll(rememberScrollState())) {
        WeekHeader(state, actions, today)
    }
    // The warning has its own space, so showing an error never destroys the list anchor.
    if (!state.week.loading || state.week.slow || state.week.unsaved || state.demo.offline || state.week.stale) {
        Column(Modifier.heightIn(max = height * .28f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            WeekNotice(state, actions)
        }
    }
    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        days.forEach { (day, lessons) ->
            stickyHeader(key = day.toString()) {
                DayDivider(day, lessons.size) { actions.schedule(day) }
            }
            items(lessons, key = { it.id }) { lesson ->
                WeekRow(lesson, state.moment) { actions.lesson(lesson.id) }
                if (lesson != lessons.last()) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekHeader(state: PineState, actions: PineActions, today: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.2f
    val day = state.day
    Column(Modifier.fillMaxWidth().background(colors.background).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val size = if (large) with(LocalDensity.current) { 33.dp.toSp() } else 29.sp
                    Text(day.monthName(), fontFamily = Geologica, fontWeight = FontWeight.Bold, fontSize = size,
                        letterSpacing = (-1.3).sp, lineHeight = size * 1.2f)
                    Text(day.year.toString(), Modifier.align(Alignment.Bottom).rotate(-6f), fontFamily = Caveat,
                        fontWeight = FontWeight.Bold, fontSize = 25.sp, color = colors.secondary, lineHeight = 30.sp)
                }
                Text("$GROUP, $weekLabel", fontSize = 14.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant,
                    letterSpacing = (-.2).sp)
            }
            TopActions(state, actions)
        }
        Spacer(Modifier.height(13.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = large || maxWidth < 330.dp
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.selectableGroup().background(colors.surfaceVariant, RoundedCornerShape(19.dp))
                    .padding(4.dp)) {
                    listOf("День", "Неделя").forEachIndexed { index, label ->
                        val selected = index == 1
                        val dark = darkPaper
                        val active = if (dark) Mint else Pine
                        Box(
                            Modifier.clip(RoundedCornerShape(15.dp))
                                .background(if (selected) active else Color.Transparent)
                                .selectable(selected, role = Role.Tab) {
                                    if (!selected) actions.schedule(day)
                                }
                                .heightIn(min = 48.dp).padding(horizontal = if (compact) 10.dp else 17.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = if (selected && !dark) Color.White else if (selected) Pine else colors.onSurface,
                                fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                state.schedule?.let { data ->
                    Row(
                        Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = if (state.week.loading) "Обновляем расписание"
                                    else "${state.stampTitle} ${data.savedAt.stampLabel()}. Обновить расписание"
                            }
                            .clickable(enabled = !state.week.loading, role = Role.Button, onClick = actions::refresh),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        RefreshIcon(state.week.loading)
                        Text(data.savedAt.clockLabel(), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant)
                    }
                }
                Text("Сегодня", Modifier.align(Alignment.CenterVertically).clickable(role = Role.Button, onClick = today)
                    .heightIn(min = 48.dp).wrapContentHeight(),
                    color = colors.secondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun DayDivider(day: LocalDate, count: Int, openDay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.surfaceVariant).clickable(role = Role.Button, onClick = openDay)
            .heightIn(min = 48.dp).padding(horizontal = 17.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("${day.weekday()}, ${day.dayOfMonth}", Modifier.weight(1f), fontSize = 16.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
        Text(count.countLabel(), color = colors.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Glyph("ChevronRight", 16, colors.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekRow(lesson: Lesson, moment: Moment, open: () -> Unit) {
    val slot = lesson.current
    val colors = MaterialTheme.colorScheme
    val status = if (lesson == moment.item) moment.statusLabel() else ""
    val active = status.isNotEmpty()
    val large = LocalDensity.current.fontScale > 1.2f
    val time = if (large) slot.time else "${slot.from}\n${slot.until}"
    FlowRow(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val clock = if (large) Modifier else Modifier.width(with(LocalDensity.current) { 41.sp.toDp() })
        Text(time, clock, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            color = if (active) colors.secondary else colors.onSurface, letterSpacing = (-.35).sp)
        Column(if (large) Modifier.fillMaxWidth() else Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(lesson.subject, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-.4).sp, style = MaterialTheme.typography.bodyLarge.subjectStyle())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Text("${slot.room.name}, ${slot.room.floorLabel()}", Modifier.align(Alignment.CenterVertically),
                    fontSize = 14.sp, lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium, letterSpacing = (-.25).sp)
                if (active) Text(status, Modifier.offset(y = (-2).dp).rotate(-3f), color = colors.secondary, fontFamily = Caveat,
                    fontSize = 20.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (lesson.previous != null) Text(lesson.transferLabel(), color = colors.tertiary,
                fontSize = 14.sp, lineHeight = 17.sp)
            if (lesson in moment.conflict) Text("Совпадение по времени", color = colors.tertiary,
                fontSize = 14.sp, lineHeight = 17.sp)
        }
    }
}

