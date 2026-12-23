package ru.smartcampus.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.smartcampus.domain.Problem
import kotlin.math.min

@Composable
fun PineLoader(modifier: Modifier = Modifier, color: Color = Color.White, moving: Boolean = true) {
    val wings = remember { PathParser().parsePathString("M0 0C34 0 63 14 63 43V79C30 68 6 40 0 0ZM171 0C137 0 108 14 108 43V79C141 68 165 40 171 0Z").toPath() }
    val arc = remember { PathParser().parsePathString("M44 96L62 81C70 109 101 109 109 81L127 96C109 129 62 129 44 96Z").toPath() }
    val cycle = if (moving) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1420, easing = LinearEasing))) else null
    Canvas(modifier.size(74.dp, 54.dp).semantics { contentDescription = if (moving) "Ожидание ответа" else "ВятГУ" }) {
        val scale = min(size.width / 177, size.height / 127)
        fun light(offset: Float): Color {
            val phase = ((cycle?.value ?: return color) + 1f - offset) % 1f
            val wave = when {
                phase < .31f -> phase / .31f
                phase < .72f -> (.72f - phase) / .41f
                else -> 0f
            }
            val intensity = glowCurve.transform(wave)
            return if (color == Color.White) lerp(color, Color(0xFF7BF0B3), intensity)
            else color.copy(alpha = color.alpha * (1f - .36f * intensity))
        }
        withTransform({
            translate(center.x - scale * 85.5f, center.y - scale * 60.5f)
            scale(scale, scale, Offset.Zero)
        }) {
            drawPath(wings, light(.12f))
            drawCircle(light(.06f), 17.3f, Offset(85.5f, 40f))
            drawPath(arc, light(0f))
        }
    }
}

private val glowCurve = CubicBezierEasing(.45f, 0f, .55f, 1f)

@Composable
internal fun RefreshIcon(loading: Boolean, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val spin = if (loading) rememberInfiniteTransition(label = "Обновление").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "Поворот",
    ) else null
    Box(Modifier.graphicsLayer { rotationZ = spin?.value ?: 0f }) {
        Glyph("RefreshCw", 17, tint)
    }
}

@Composable
fun WeekNotice(state: PineState, actions: PineActions, modifier: Modifier = Modifier) {
    val week = state.week
    val current = week.schedule ?: return
    val offline = state.demo.offline
    val message = when {
        offline -> "Нет связи"
        week.error != null -> "Не удалось обновить"
        week.slow -> "Это дольше обычного"
        week.loading -> "Обновляем расписание"
        week.stale -> "Сохранённое расписание"
        else -> null
    }
    if (message == null && !week.unsaved) return
    val saved = week.savedAt?.let { "Сохранено ${it.stampLabel()}" } ?: "Расписание не сохранено"
    val details = if (week.unsaved) "Получено ${current.savedAt.stampLabel()}. $saved" else saved
    Column(modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (message != null) {
            val warn = offline || week.error != null || week.stale
            Notice(message, if (warn) "$details. Возможны изменения." else details,
                if (week.loading) null else "Проверить снова", actions::refresh,
                loading = week.loading && !offline && week.error == null, offline = offline)
        }
        if (week.unsaved) {
            Notice("Не удалось сохранить расписание",
                details, "Повторить сохранение", actions::retrySave)
        }
    }
}

@Composable
internal fun Notice(
    title: String, text: String, action: String?, onClick: () -> Unit,
    loading: Boolean = false, offline: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (loading) colors.onSurface else colors.tertiary
    Row(Modifier.fillMaxWidth()
        .background(if (loading) colors.secondaryContainer else colors.tertiaryContainer, RoundedCornerShape(17.dp))
        .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = if (action == null) 14.dp else 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (loading) RefreshIcon(true, colors.secondary)
        else Glyph(if (offline) "WifiOff" else "TriangleAlert", 19, ink)
        Column {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ink)
            Text(text, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = ink)
            if (action != null) Text(action, Modifier.clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp).wrapContentHeight(), color = ink,
                style = MaterialTheme.typography.labelMedium, textDecoration = TextDecoration.Underline)
        }
    }
}

enum class Skeleton { Day, Week, Changes, Details, Search, Home }

@Composable
internal fun LoadingList(label: String, slow: Boolean, shape: Skeleton = Skeleton.Search) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.heightIn(min = 42.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            PineLoader(Modifier.size(23.dp, 18.dp), colors.secondary)
            Text(label, color = colors.secondary, style = MaterialTheme.typography.titleMedium)
        }
        if (slow) Text(if (shape == Skeleton.Search) "Это дольше обычного" else "Загрузка занимает больше времени",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        PlaceholderRows(shape)
    }
}

@Composable
private fun PlaceholderRows(shape: Skeleton) {
    val colors = MaterialTheme.colorScheme
    val sheen = rememberInfiniteTransition(label = "Загрузка").animateFloat(
        -1f, 1.5f, infiniteRepeatable(tween(1450, easing = LinearEasing)), label = "Блик",
    )
    val stops = remember(colors.surface) { listOf(Color.Transparent, colors.surface.copy(.49f), Color.Transparent) }
    fun Modifier.shimmer() = clip(RoundedCornerShape(14.dp)).drawWithCache {
        val shine = Brush.linearGradient(stops, Offset.Zero, Offset(size.width, size.height * .45f))
        onDrawBehind {
            drawRect(colors.surfaceVariant)
            val start = sheen.value * size.width
            translate(left = start) {
                drawRect(shine, topLeft = Offset(-start, 0f), size = size)
            }
        }
    }
    @Composable fun lines(short: Boolean = false, heading: Boolean = false) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.fillMaxWidth(if (short) .68f else .82f).height(if (heading) 29.dp else 14.dp).shimmer())
            Spacer(Modifier.fillMaxWidth(.47f).height(11.dp).shimmer())
        }
    }
    val day = shape == Skeleton.Day
    @Composable fun row(index: Int) {
        Column {
            Row(Modifier.fillMaxWidth().height(if (day) 65.dp else 76.dp), verticalAlignment = Alignment.CenterVertically) {
                val block = if (day || shape == Skeleton.Week) Modifier.size(47.dp, 17.dp) else Modifier.size(40.dp)
                Spacer(block.shimmer())
                if (day) {
                    Canvas(Modifier.width(30.dp).fillMaxHeight()) {
                        val dot = Offset(14.dp.toPx(), 20.dp.toPx())
                        if (index < 3) drawLine(colors.outlineVariant, dot, dot.copy(y = dot.y + 70.dp.toPx()),
                            strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                        drawCircle(colors.secondaryContainer, 5.5.dp.toPx(), dot)
                    }
                } else Spacer(Modifier.width(18.dp))
                lines(short = index % 2 != 0)
            }
            if (!day) HorizontalDivider()
        }
    }
    val spacing = when (shape) {
        Skeleton.Day -> 5.dp
        Skeleton.Changes -> 6.dp
        else -> 16.dp
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        when (shape) {
            Skeleton.Changes -> repeat(2) {
                Box(Modifier.padding(top = 18.dp)) { lines() }
                row(1)
            }
            Skeleton.Details -> {
                Spacer(Modifier.size(59.dp).shimmer())
                lines(heading = true)
                row(0)
                row(1)
                lines()
            }
            Skeleton.Week -> repeat(3) { i ->
                if (i != 1) Spacer(Modifier.fillMaxWidth(.36f).height(19.dp).shimmer())
                row(if (i == 0) 1 else 0)
            }
            Skeleton.Day -> repeat(4) { row(it) }
            Skeleton.Search, Skeleton.Home -> repeat(2) { row(it) }
        }
    }
}

@Composable
fun WeekWait(
    state: PineState, actions: PineActions, title: String = "Не удалось получить пары",
    loading: String = "Получаем занятия", shape: Skeleton = Skeleton.Day,
) {
    val week = state.week
    if (week.loading) {
        var show by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(160); show = true }
        if (!show && !week.slow) return
        Column(Modifier.fillMaxWidth().padding(horizontal = if (shape == Skeleton.Day) 39.dp else 20.dp, vertical = 12.dp)) {
            if (week.corrupted) Text("Не удалось открыть расписание", color = MaterialTheme.colorScheme.tertiary)
            LoadingList(loading, week.slow, shape)
        }
        return
    }
    val offline = state.demo.offline
    val headline = when {
        week.corrupted -> "Не удалось открыть расписание"
        offline -> "Расписание ещё не сохранено"
        else -> title
    }
    val message = when {
        offline -> "Нет связи. Доступны поиск и план корпуса №1."
        week.error == Problem.Timeout -> "Не удалось обновить расписание. Попробуйте ещё раз."
        else -> "Проверьте подключение к интернету"
    }
    val home = shape == Skeleton.Home
    EmptyPage(if (offline) "WifiOff" else "CloudOff", headline, message, compact = home) {
        ActionButton("Повторить", actions::refresh, "RefreshCw")
        if (!home) {
            Spacer(Modifier.height(10.dp))
            ActionButton("В кампус", { actions.campus() }, "Map", soft = true)
        }
    }
}
