package ru.smartcampus.feature.schedule

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Slot
import ru.smartcampus.ui.*
import java.time.LocalTime

@Composable
internal fun JournalEntry(lesson: Lesson, state: PineState, actions: PineActions, compact: Boolean, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val current = lesson.current
    val active = lesson == state.moment.item
    val past = current.date.atTime(LocalTime.parse(current.until)) <= state.demo.now
    val tone = when {
        past -> colors.onSurfaceVariant
        active -> colors.secondary
        else -> colors.onSurface
    }
    val large = LocalDensity.current.fontScale > 1.15f
    val body: @Composable () -> Unit = {
        if (active) {
            LessonTicket(lesson, state.moment.statusLabel(), actions, large)
        } else {
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.lesson(lesson.id) }
                    .padding(start = 6.dp, top = 10.dp, bottom = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(lesson.subject, color = tone, style = MaterialTheme.typography.titleMedium.subjectStyle(Hyphens.None),
                    letterSpacing = (-.5).sp, fontSize = 17.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(current.room.name, style = MaterialTheme.typography.labelMedium, color = tone)
                    if (lesson.previous != null) {
                        Text("Перенос", Modifier.background(colors.tertiaryContainer, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp), color = colors.tertiary,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (lesson in state.moment.conflict) {
                    Text("Совпадение по времени", style = MaterialTheme.typography.bodyMedium, color = colors.tertiary)
                }
            }
        }
    }
    if (large) {
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(current.time, color = tone, style = MaterialTheme.typography.titleSmall)
            body()
        }
    } else {
        val timeWidth = if (compact) 44.dp else 49.dp
        val rail = if (compact) 20.dp else 27.dp
        val centerX = timeWidth + rail / 2
        Row(
            Modifier.fillMaxWidth().heightIn(min = 69.dp).drawBehind {
                if (!last) {
                    val x = centerX.toPx()
                    val y = 21.dp.toPx()
                    drawLine(colors.onSurfaceVariant.copy(alpha = .46f),
                        Offset(x, y), Offset(x, y + size.height), strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                }
            },
        ) {
            Column(Modifier.width(timeWidth).padding(top = 10.dp)) {
                Text(current.from, color = tone, fontSize = 16.sp, lineHeight = 20.sp,
                    letterSpacing = (-.65).sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(current.until, color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium)
            }
            Box(Modifier.width(rail).padding(top = 11.dp).height(20.dp), contentAlignment = Alignment.Center) {
                if (past) {
                    Box(Modifier.size(16.dp).background(colors.surfaceVariant, CircleShape),
                        contentAlignment = Alignment.Center) { Glyph("Check", 11, colors.onSurfaceVariant) }
                } else {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(if (active) colors.secondary.copy(.14f) else colors.background, 10.dp.toPx())
                        drawCircle(if (active) colors.secondary else colors.onSurfaceVariant, 6.dp.toPx())
                        if (!active) drawCircle(colors.background, 5.dp.toPx())
                    }
                }
            }
            Box(Modifier.weight(1f)) { body() }
        }
    }
}

@Composable
private fun LessonTicket(lesson: Lesson, status: String, actions: PineActions, large: Boolean) {
    val room = lesson.current.room
    val shape = RoundedCornerShape(3.dp, 2.dp, 14.dp, 3.dp)
    val fill = if (darkPaper) Color(0xFFA6DEBF) else Ticket
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 9.dp).rotate(if (large) 0f else -1.8f)
            .shadow(5.dp, shape, clip = false)
            .background(Brush.linearGradient(listOf(Color(0xFFC8EED8), fill, Ticket)), shape)
            .drawTape().padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.lesson(lesson.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, Modifier.weight(1f), fontFamily = Caveat, fontSize = 23.sp,
                    fontWeight = FontWeight.Bold, color = Pen, lineHeight = 29.sp)
                Glyph("ArrowUpRight", 18, Pen)
            }
            Text(lesson.subject, color = Pine, fontSize = 23.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp, lineHeight = 29.sp,
                style = MaterialTheme.typography.titleMedium.subjectStyle())
            lesson.previous?.let { TicketTransfer(it, lesson.current) }
        }
        Spacer(Modifier.height(11.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF11644F)).clickable(role = Role.Button) { actions.place(room.id, lesson.id) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Glyph(if (room.routable) "NavigationFilled" else "MapPin", 16, Color.White)
            val prefix = if (room.routable) "В " else ""
            Text("$prefix${room.name}, ${room.floorLabel()}", Modifier.weight(1f), color = Color.White,
                style = MaterialTheme.typography.labelMedium)
            Glyph("ArrowRight", 18, Color.White)
        }
    }
}

private fun Modifier.drawTape() = drawBehind {
    val w = size.width
    val h = 18.dp.toPx()
    val tape = Path().apply {
        moveTo(.34f * w, -.55f * h)
        lineTo(.69f * w, -.25f * h)
        lineTo(.68f * w, 0f)
        lineTo(.69f * w, .25f * h)
        lineTo(.68f * w, .5f * h)
        lineTo(.69f * w, .75f * h)
        lineTo(.34f * w, .45f * h)
        lineTo(.35f * w, .2f * h)
        lineTo(.34f * w, -.05f * h)
        lineTo(.35f * w, -.3f * h)
        close()
    }
    drawPath(tape, Color(0xA6CDDCC4))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TicketTransfer(before: Slot, current: Slot) {
    val date = if (before.date == current.date) "" else "${before.date.shortDate()}, "
    val style = MaterialTheme.typography.labelMedium.copy(letterSpacing = (-.45).sp)
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$date${before.from}, ${before.room.name}", color = Color(0xFF435D54),
            style = style, textDecoration = TextDecoration.LineThrough)
        Glyph("ArrowRight", 16, Pine)
        Text("${current.from}, ${current.room.name}", color = Pine, style = style, fontWeight = FontWeight.Bold)
    }
}

