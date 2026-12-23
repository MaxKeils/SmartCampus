package ru.smartcampus.feature.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.yield
import ru.smartcampus.domain.monday
import ru.smartcampus.ui.*
import java.time.LocalDate
import kotlin.math.abs

@Composable
internal fun DayScreen(state: PineState, actions: PineActions, preparing: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fixed = maxHeight >= 460.dp && LocalDensity.current.fontScale <= 1.2f
        val margin = if (maxWidth < 365.dp) 11.dp else 19.dp
        // Match the two rounded edges of Modifier.padding on fractional densities.
        val contentWidth = with(LocalDensity.current) {
            (constraints.maxWidth - 2 * margin.roundToPx()).coerceAtLeast(0).toDp()
        }
        DayViewport(preparing, constraints) {
            Column(Modifier.fillMaxSize()) {
                if (fixed) JournalHeader(state, actions, margin, contentWidth)
                val pageScroll = key(state.day) { rememberScrollState() }
                Column(Modifier.fillMaxSize().verticalScroll(pageScroll)) {
                    if (!fixed) JournalHeader(state, actions, margin, contentWidth)
                    if (state.schedule == null) {
                        Column(Modifier.padding(horizontal = if (state.week.loading) 0.dp else margin)) {
                            WeekWait(state, actions)
                        }
                        if (state.today != state.day) {
                            Box(Modifier.padding(horizontal = margin)) { TodayButton(state, actions) }
                        }
                    } else {
                        WeekNotice(state, actions, Modifier.padding(horizontal = margin + 14.dp))
                        AnimatedContent(
                            targetState = state.day,
                            modifier = Modifier.padding(horizontal = margin),
                            transitionSpec = {
                                val direction = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(180)) { direction * it / 12 } +
                                    fadeIn(tween(160))).togetherWith(fadeOut(tween(80)))
                            },
                            label = "Дата расписания",
                        ) { date -> JournalPage(date, state, actions, contentWidth) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayViewport(preparing: Boolean, bounds: Constraints, content: @Composable () -> Unit) {
    val viewport = remember { SubcomposeLayoutState() }
    if (preparing) {
        LaunchedEffect(viewport, content, bounds) {
            val page = viewport.createPausedPrecomposition(Unit, content)
            // Split composition across frames. Measure the same slot next, without
            // placing it or drawing any page until the first actual visit.
            while (!page.isComplete) {
                withFrameNanos { }
                yield()
                val end = System.nanoTime() + 2_000_000L
                page.resume { System.nanoTime() >= end }
            }
            // Snapshot changes can invalidate a completed slot before the next frame.
            // Apply immediately after the final isComplete check.
            val handle = page.apply()
            withFrameNanos { }
            yield()
            handle.premeasure(0, bounds)
        }
    }
    SubcomposeLayout(state = viewport) { constraints ->
        if (preparing) layout(0, 0) {} else {
            val page = subcompose(Unit, content).single().measure(constraints)
            layout(page.width, page.height) { page.placeRelative(0, 0) }
        }
    }
}

@Composable
private fun JournalHeader(state: PineState, actions: PineActions, margin: Dp, contentWidth: Dp) {
    val day = state.day
    val colors = MaterialTheme.colorScheme
    val normalScale = LocalDensity.current.fontScale <= 1.05f
    Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
        val compact = contentWidth < 348.dp
        val titleSize = if (!normalScale) {
            with(LocalDensity.current) { ((contentWidth - 130.dp) / 3.65f).coerceAtMost(46.dp).toSp() }
        } else if (compact) 30.sp else 37.sp
        Row(Modifier.fillMaxWidth().heightIn(min = 80.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f)
                    .clickable(role = Role.Button, onClickLabel = "Открыть неделю") { actions.schedule(day, true) }
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val month: @Composable () -> Unit = {
                    Text(day.monthName(), fontFamily = Geologica, fontSize = titleSize, lineHeight = titleSize * 1.15f,
                        letterSpacing = (-1.85).sp, fontWeight = FontWeight.Bold)
                }
                val year: @Composable () -> Unit = {
                    Text(day.year.toString(), Modifier.rotate(-8f), fontFamily = Caveat, fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, color = colors.secondary, lineHeight = 30.sp)
                }
                if (normalScale) {
                    month()
                    year()
                } else {
                    Column(Modifier.weight(1f)) {
                        month()
                        year()
                    }
                }
                Glyph("ChevronDown", 18, colors.onSurface)
            }
            TopActions(state, actions)
        }
        HorizontalDivider(color = colors.onSurface.copy(.55f))
        DateStrip(day, contentWidth) { actions.schedule(it) }
        HorizontalDivider(color = colors.onSurface.copy(.55f))
    }
}

@Composable
private fun DateStrip(day: LocalDate, width: Dp, select: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val cellWidth = maxOf(width / 7, (42 * density.fontScale).dp)
    val overflow = with(density) { cellWidth.roundToPx() * 7 > width.roundToPx() }
    var placed by remember { mutableStateOf(false) }
    if (overflow && placed) {
        LaunchedEffect(day, cellWidth, width) {
            val center = with(density) { (cellWidth * (day.dayOfWeek.value - .5f) - width / 2).roundToPx() }
            scroll.animateScrollTo(center.coerceAtLeast(0))
        }
    }
    // A premeasured strip is not visible yet. Start centering only on placement.
    val strip = if (overflow && !placed) Modifier.onPlaced { placed = true } else Modifier
    Row(strip.horizontalScroll(scroll).selectableGroup().padding(vertical = 8.dp)) {
        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEachIndexed { i, name ->
            val date = monday.plusDays(i.toLong())
            val active = day == date
            val ink = when {
                active -> colors.secondary
                i >= 5 -> colors.tertiary
                else -> colors.onSurface
            }
            Column(
                Modifier.width(cellWidth)
                    .semantics { contentDescription = date.dayName() }
                    .selectable(active, role = Role.Tab) { select(date) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(name, fontSize = 14.sp, lineHeight = 18.sp,
                    color = if (i < 5 && !active) colors.onSurfaceVariant else ink,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                Box(Modifier.size((42 * density.fontScale).dp), contentAlignment = Alignment.Center) {
                    if (active) Canvas(Modifier.fillMaxSize()) {
                        scale(size.width / 50f, pivot = Offset.Zero) {
                            val line = Path().apply {
                                moveTo(36f, 6f)
                                cubicTo(16f, -1f, -4f, 22f, 6f, 37f)
                                cubicTo(17f, 53f, 49f, 43f, 45f, 19f)
                                cubicTo(41f, -6f, 4f, 6f, 6f, 27f)
                            }
                            drawPath(line, ink, style = Stroke(3f, cap = StrokeCap.Round))
                        }
                    }
                    Text(date.dayOfMonth.toString(), fontSize = 20.sp, color = ink, lineHeight = 24.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalPage(day: LocalDate, state: PineState, actions: PineActions, contentWidth: Dp) {
    val lessons = state.schedule?.on(day).orEmpty()
    val compact = state.demo.offline || state.week.stale
    val colors = MaterialTheme.colorScheme
    val week = { actions.schedule(day, true) }
    Column(Modifier.fillMaxWidth().pointerInput(day, actions) {
        var dx = 0f
        detectHorizontalDragGestures(
            onDragStart = { dx = 0f },
            onHorizontalDrag = { _, amount -> dx += amount },
            onDragEnd = {
                if (abs(dx) > 56.dp.toPx()) {
                    val target = day.plusDays(if (dx < 0) 1L else -1L)
                    if (target in monday..monday.plusDays(6)) actions.schedule(target)
                }
            },
        )
    }) {
        Row(
            Modifier.fillMaxWidth().padding(start = 5.dp, end = 5.dp,
                top = if (compact) 4.dp else 15.dp, bottom = if (compact) 4.dp else 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val title = if (day == state.today) "Сегодня, ${day.shortDate()}" else day.dayName()
            Text(title, Modifier.weight(1f).semantics { heading() }, fontFamily = Geologica, fontSize = 18.sp,
                lineHeight = 23.sp, letterSpacing = (-.9).sp, fontWeight = FontWeight.SemiBold)
            if (lessons.isNotEmpty()) {
                Text(lessons.size.countLabel(), Modifier.rotate(-6f).drawBehind {
                    val underline = Path().apply {
                        moveTo(0f, size.height)
                        quadraticTo(size.width * .5f, size.height - 4.dp.toPx(), size.width, size.height)
                    }
                    drawPath(underline, colors.secondary, style = Stroke(1.4.dp.toPx()))
                }, color = colors.secondary, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                    lineHeight = 25.sp, fontFamily = Caveat)
            }
        }
        if (lessons.isEmpty()) {
            EmptyPage("Sun", "Занятий нет") { ActionButton("Вся неделя", week, "CalendarRange") }
        } else {
            val compactEntries = contentWidth < 340.dp && LocalDensity.current.fontScale <= 1.05f
            lessons.forEachIndexed { i, lesson ->
                JournalEntry(lesson, state, actions, compact = compactEntries, last = i == lessons.lastIndex)
            }
        }
        Spacer(Modifier.height(12.dp))
        ScheduleStamp(state, actions, showGroup = true)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (lessons.isNotEmpty()) {
                Row(Modifier.clickable(role = Role.Button, onClick = week).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph("CalendarRange", 17, colors.secondary)
                    Text("Вся неделя", color = colors.secondary, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (day != state.today) TodayButton(state, actions)
        }
    }
}

@Composable
private fun TodayButton(state: PineState, actions: PineActions) {
    Box(Modifier.clickable(role = Role.Button) { actions.schedule(state.today) }
        .heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Text("Сегодня", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
    }
}

