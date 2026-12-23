package ru.smartcampus.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Moment
import ru.smartcampus.ui.*

private val snow = Color(0xFFF3FFF6)
private val mist = Color(0xFFC3DAD1)
private val apricot = Color(0xFFFFC191)

internal enum class HomeStage { Empty, Navigation, Header, Card, Painted, Ready }

@Composable
internal fun NowScreen(
    state: PineState, actions: PineActions, visible: State<Boolean>, scroll: ScrollState, stage: HomeStage,
) {
    val moment = state.moment
    val lesson = moment.item
    val conflict = moment.conflict.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val missing = state.schedule == null && !state.week.loading
    val preparing = stage != HomeStage.Ready
    // Measure the padded width once. Propagate the viewport minimum through the scroll
    // container so short states still fill the screen and long ones can grow.
    BoxWithConstraints(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 15.dp),
        propagateMinConstraints = true,
    ) {
        val contentWidth = maxWidth
        Column {
            NowHeader(state, actions, contentWidth)
            if (stage == HomeStage.Header) return@Column
            if (lesson == null && !preparing) WeekNotice(state, actions)
            if (conflict || missing) {
                if (conflict) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp)
                            .background(colors.tertiaryContainer, RoundedCornerShape(16.dp)).padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph("TriangleAlert", 19, colors.tertiary)
                        Text("Совпадение по времени", color = colors.tertiary, style = MaterialTheme.typography.bodyMedium)
                    }
                    moment.conflict.forEach { Following(it, actions) }
                } else {
                    Spacer(Modifier.weight(1f))
                    WeekWait(state, actions, shape = Skeleton.Home)
                    Spacer(Modifier.weight(1f))
                }
                CampusRibbon(null, actions, contentWidth, Modifier.padding(vertical = 12.dp).heightIn(min = 128.dp)
                    .clip(RoundedCornerShape(25.dp)))
                return@Column
            }
            val shape = RoundedCornerShape(31.dp)
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = if (stage >= HomeStage.Painted) 1f else 0f }
                .shadow(7.dp, shape).background(Pine)
                .border(1.dp, colors.outlineVariant, shape)) {
                Column(
                    Modifier.fillMaxWidth().drawBehind {
                        val center = Offset(size.width * .49f, size.height * .34f)
                        val gradient = Brush.radialGradient(
                            0f to Color(0xFF164C3E), .53f to Pine, 1f to Color(0xFF0A2823),
                            center = center, radius = maxOf(size.width, size.height) * .8f,
                        )
                        drawRect(gradient)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        state.schedule == null && !preparing -> WaitingCard(state)
                        state.schedule != null && lesson == null -> FreeDay(state, actions)
                        else -> {
                            // The covered first layout measures the dial and row structure
                            // with empty fields. No guessed lesson or timer enters the UI.
                            Countdown(moment, contentWidth, visible)
                            NowLesson(moment, lesson, actions)
                        }
                    }
                }
                CampusRibbon(lesson, actions, contentWidth, preparing = preparing)
            }
            if (lesson != null || preparing) {
                WeekNotice(state, actions)
                val following = if (preparing) listOf(null) else moment.following
                if (following.isNotEmpty()) {
                    val today = { actions.schedule(state.today) }
                    Column(Modifier.padding(start = 5.dp, end = 5.dp, top = if (moment.soon) 8.dp else 13.dp, bottom = 8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(enabled = !preparing, role = Role.Button, onClick = today),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Дальше", Modifier.weight(1f), fontSize = 20.sp, fontFamily = Geologica,
                                lineHeight = 24.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Bold)
                            Text("Весь день", color = colors.secondary, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(4.dp))
                            Glyph("ArrowUpRight", 17, colors.secondary)
                        }
                        following.forEach { Following(it, actions) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowHeader(state: PineState, actions: PineActions, contentWidth: Dp) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    val compact = contentWidth < 344.dp
    val titleSize = if (fontScale > 1.05f) {
        with(LocalDensity.current) { ((contentWidth - 126.dp) / 4.1f).coerceAtMost(48.dp).toSp() }
    } else if (compact) 30.sp else 37.sp
    Row(
        Modifier.fillMaxWidth().heightIn(min = 94.dp).padding(start = 1.dp, end = 1.dp, top = 5.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).clickable(role = Role.Button) { actions.schedule(state.today) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Сегодня", fontSize = titleSize, fontFamily = Geologica, lineHeight = titleSize * 1.15f,
                    letterSpacing = (-1.8).sp, fontWeight = FontWeight.Bold)
                if (fontScale <= 1.05f) {
                    Spacer(Modifier.width(6.dp))
                    Glyph("ChevronDown", 18)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(state.today.dayName(), color = colors.onSurfaceVariant, fontSize = 14.sp,
                lineHeight = 18.sp, letterSpacing = (-.3).sp, fontWeight = FontWeight.Medium)
        }
        if ((state.moment.item != null || state.moment.conflict.isNotEmpty() || state.schedule == null) &&
            fontScale <= 1.05f) {
            SunSticker(Modifier.padding(end = if (compact) 3.dp else 12.dp)
                .size(if (compact) 48.dp else 68.dp).rotate(3f))
        }
        TopActions(state, actions)
    }
}

@Composable
private fun WaitingCard(state: PineState) {
    Column(Modifier.fillMaxWidth().heightIn(min = 341.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        PineLoader()
        if (state.week.corrupted) {
            Text("Не удалось открыть расписание", Modifier.padding(top = 18.dp), color = mist, textAlign = TextAlign.Center)
        }
        if (state.week.slow) {
            Text("Загрузка занимает больше времени", Modifier.padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = mist, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun FreeDay(state: PineState, actions: PineActions) {
    val lessons = state.schedule?.lessons.orEmpty()
    val hasPast = lessons.any { it.current.date == state.today }
    val nextDay = lessons.map { it.current.date }.filter { it > state.today }.minOrNull()
    Column(Modifier.fillMaxWidth().heightIn(min = 341.dp).padding(horizontal = 18.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(128.dp)
            .background(Brush.radialGradient(listOf(Mint.copy(.19f), Color.Transparent)), CircleShape)
            .drawBehind {
                val dash = PathEffect.dashPathEffect(floatArrayOf(1.5.dp.toPx(), 2.5.dp.toPx()))
                drawCircle(Mint.copy(.2f), size.minDimension / 2f - 9.dp.toPx(),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dash))
            }
            .border(1.dp, Mint.copy(.3f), CircleShape).padding(10.dp)) {
            Box(Modifier.align(Alignment.Center)) { Glyph(if (hasPast) "Moon" else "Sun", 46, Mint) }
            Box(Modifier.align(Alignment.TopEnd)) { Glyph("Sparkles", 21, Mint) }
            Box(Modifier.align(Alignment.BottomStart)) { Glyph("Sparkles", 14, Mint) }
        }
        Text(if (hasPast) "На сегодня всё" else "Сегодня без пар", Modifier.padding(top = 20.dp),
            color = snow, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (nextDay != null) {
            Text("Следующие занятия\n${nextDay.dayName()}", Modifier.padding(top = 10.dp),
                color = mist, textAlign = TextAlign.Center)
        }
        Row(
            Modifier.padding(top = 20.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
                .background(Mint).clickable(role = Role.Button) { actions.schedule(nextDay ?: state.today, nextDay == null) }
                .padding(horizontal = 20.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph(if (nextDay == null) "CalendarDays" else "ArrowRight", 19, Pine)
            Text(if (nextDay == null) "Вся неделя" else "К занятиям", color = Pine, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowLesson(moment: Moment, lesson: Lesson?, actions: PineActions) {
    val slot = lesson?.current
    val open: () -> Unit = { if (lesson != null) actions.lesson(lesson.id) }
    if (moment.soon) {
        Text("Пора выходить", Modifier.background(apricot, CircleShape).padding(13.dp, 6.dp),
            color = Pine, style = MaterialTheme.typography.labelMedium)
    }
    Row(
        Modifier.heightIn(min = 51.dp).clickable(enabled = lesson != null, role = Role.Button, onClick = open)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(lesson?.subject.orEmpty(), Modifier.weight(1f, fill = false), color = snow, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium.copy(hyphens = Hyphens.Auto))
        Glyph("ChevronRight", 18, mist)
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center,
    ) {
        Text(slot?.time.orEmpty(), Modifier.align(Alignment.CenterVertically).padding(horizontal = 12.dp),
            color = snow, style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.heightIn(min = 48.dp).clickable(enabled = lesson != null, role = Role.Button) {
                if (lesson != null) actions.place(lesson.current.room.id, lesson.id)
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Glyph("MapPin", 17, Mint)
            Text(slot?.room?.let { "${it.name}, ${it.floorLabel()}" }.orEmpty(), color = snow,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        }
    }
    if (lesson == null) return
    lesson.previous?.let { old ->
        Row(
            Modifier.heightIn(min = 43.dp).clickable(role = Role.Button, onClick = open)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Glyph("ArrowLeftRight", 16, apricot)
            if (old.from != lesson.current.from && old.date == lesson.current.date) {
                Text("Было", color = apricot, style = MaterialTheme.typography.labelMedium)
                Text("${old.from} в ${old.room.name}", color = mist, style = MaterialTheme.typography.labelMedium,
                    textDecoration = TextDecoration.LineThrough)
            } else {
                Text(lesson.transferLabel(), color = apricot, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Spacer(Modifier.height(5.dp))
}

@Composable
private fun Countdown(moment: Moment, contentWidth: Dp, visible: State<Boolean>) {
    val scale = LocalDensity.current.fontScale
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Leave space for the departure reminder without shrinking the following lessons.
        val base = if (moment.soon) 196.dp else 216.dp
        val diameter = minOf(contentWidth, base * scale.coerceIn(1f, 1.35f))
        val digits = if (moment.minutes > 99) 49 else 57
        Box(
            Modifier.size(diameter).semantics(mergeDescendants = true) { },
            contentAlignment = Alignment.Center,
        ) {
            if (visible.value || moment.item == null) Orbit(Modifier.matchParentSize(), animate = visible.value)
            val minutes = moment.minutes.takeIf { moment.item != null }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Keep the three lines inside the dial when Android applies nonlinear font scaling.
                val density = LocalDensity.current
                val captionSize = with(density) { (diameter * (15f / 216)).toSp() }
                val caption = if (minutes == null) "" else if (moment.ongoing) "До конца" else "До пары"
                Text(caption, Modifier.offset(y = 5.dp), fontSize = captionSize, lineHeight = captionSize * 1.15f,
                    fontFamily = Geologica, color = snow, fontWeight = FontWeight.Medium)
                val numberSize = with(density) { (diameter * (digits / 216f)).toSp() }
                Text(minutes?.toString().orEmpty(), color = snow, fontSize = numberSize, lineHeight = numberSize,
                    fontFamily = Geologica, fontWeight = FontWeight.Bold, letterSpacing = (-3).sp)
                Text(minutes?.minuteWord().orEmpty(), Modifier.offset(y = (-5).dp), color = Color(0xFFB6F6CB),
                    fontSize = captionSize, lineHeight = captionSize * 1.15f,
                    fontFamily = Geologica, fontWeight = FontWeight.Bold)
            }
        }
    }
}


@Composable
private fun CampusRibbon(
    lesson: Lesson?, actions: PineActions, contentWidth: Dp, modifier: Modifier = Modifier, preparing: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val target = lesson?.takeIf { it.current.room.routable }
    val large = LocalDensity.current.fontScale > 1.1f
    val label = target?.let { "Маршрут в ${it.current.room.name}" } ?: "Открыть кампус ВятГУ"
    Box(
        modifier.fillMaxWidth().heightIn(min = if (large) 134.dp else 94.dp)
            .clickable(enabled = !preparing, role = Role.Button) {
                if (target == null) actions.campus() else actions.place(target.current.room.id, target.id)
            }.semantics { contentDescription = label },
    ) {
        EntranceImage(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(
            Brush.horizontalGradient(listOf(Color.Black.copy(.22f), Color.Transparent))))
        if (darkPaper) Box(Modifier.matchParentSize().background(Color.Black.copy(.28f)))
        Row(
            Modifier.align(if (large) Alignment.BottomStart else Alignment.CenterStart)
                .padding(start = 14.dp, end = 12.dp, top = if (large) 58.dp else 8.dp, bottom = 8.dp)
                .heightIn(min = 52.dp).shadow(7.dp, RoundedCornerShape(26.dp)).background(colors.primary)
                .border(1.5.dp, colors.onPrimary.copy(.72f), RoundedCornerShape(26.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph("NavigationFilled", 18, colors.onPrimary)
            Text(if (target == null) "Кампус" else "Маршрут", Modifier.weight(1f, fill = false),
                color = colors.onPrimary, style = MaterialTheme.typography.labelLarge)
            Glyph("ArrowUpRight", 18, colors.onPrimary)
        }
        if (target != null || preparing) {
            Box(
                Modifier.fillMaxWidth(if (large || contentWidth < 340.dp) .94f else .76f).padding(top = 9.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Text(target?.current?.room?.name.orEmpty(), Modifier.drawBehind {
                    val tip = Path().apply {
                        moveTo(center.x - 8.dp.toPx(), size.height - 1.dp.toPx())
                        lineTo(center.x, size.height + 7.dp.toPx())
                        lineTo(center.x + 8.dp.toPx(), size.height - 1.dp.toPx())
                    }
                    drawPath(tip, Color.White)
                    val fill = Path().apply {
                        moveTo(center.x - 6.dp.toPx(), size.height - 2.dp.toPx())
                        lineTo(center.x, size.height + 4.dp.toPx())
                        lineTo(center.x + 6.dp.toPx(), size.height - 2.dp.toPx())
                    }
                    drawPath(fill, Color(0xFF11644F))
                }.background(Color(0xFF11644F), RoundedCornerShape(13.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(13.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp), color = Color.White,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Following(lesson: Lesson?, actions: PineActions) {
    val colors = MaterialTheme.colorScheme
    val large = LocalDensity.current.fontScale > 1.2f
    val room: @Composable () -> Unit = {
        Text(lesson?.current?.room?.name.orEmpty(), Modifier.background(colors.surfaceVariant, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
    HorizontalDivider()
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = lesson != null, role = Role.Button) {
            if (lesson != null) actions.lesson(lesson.id)
        }.padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(lesson?.current?.from.orEmpty(), Modifier.align(Alignment.CenterVertically), color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(8.dp).align(Alignment.CenterVertically).border(1.dp, colors.onSurface, CircleShape))
        if (large) room()
        Text(lesson?.subject.orEmpty(), if (large) Modifier.fillMaxWidth() else Modifier.weight(1f).align(Alignment.CenterVertically),
            style = MaterialTheme.typography.titleSmall.copy(hyphens = Hyphens.Auto))
        if (!large) room()
    }
}

