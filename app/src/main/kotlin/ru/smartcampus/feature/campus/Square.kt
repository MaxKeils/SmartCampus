package ru.smartcampus.feature.campus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.smartcampus.ui.*

internal val cityIcons = listOf("School", "Library", "Building2", "CircleDot")
internal val PineState.landmarks: List<String>
    get() = places.filter { it.kind == ru.smartcampus.domain.PlaceKind.City }.sortedBy { it.id }.map { it.name }
private val descriptions = listOf(
    "Московская, 36, ВятГУ", "Московская, 39, ВятГУ",
    "Рядом с открытой сценой, напротив сквера", "В сквере у Владимирской улицы",
)

@Composable
internal fun NightVeil() {
    if (MaterialTheme.colorScheme.background.luminance() < .4f) {
        Box(Modifier.fillMaxSize().background(Color(0x431D2845)))
    }
}

@Composable
internal fun CityImage(id: Int, modifier: Modifier = Modifier, onError: () -> Unit = {}) {
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth.coerceIn(1, 1720)
        val picture = rememberCampusImage(id, width, onError)
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        NightVeil()
    }
}

@Composable
internal fun MapButton(label: String, icon: String, action: () -> Unit) {
    Surface(onClick = action, shape = CircleShape, shadowElevation = 4.dp) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Glyph(icon, 19, MaterialTheme.colorScheme.secondary)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun MapPin(
    label: String, featured: Boolean, modifier: Modifier, icon: String = "MapPin",
    action: () -> Unit,
) {
    val facade = icon == "Layers"
    val color = if (featured) Color(0xFF105A49) else Color(0xFFFFFEFA)
    val text = if (featured) Color.White else Pine
    Box(modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center) {
        Box(Modifier.align(if (facade) Alignment.TopCenter else Alignment.BottomCenter)
            .offset(y = if (facade) (-6).dp else 0.dp).size(16.dp).rotate(45f).background(color)
            .then(if (facade) Modifier.border(2.dp, Color.White) else Modifier))
        Surface(color = color, shape = RoundedCornerShape(if (facade) 27.dp else 12.dp),
            shadowElevation = 3.dp, border = if (featured) BorderStroke(if (facade) 2.dp else 1.dp, Color.White) else null) {
            Row(Modifier.heightIn(min = if (facade) 48.dp else 34.dp)
                .padding(horizontal = if (facade) 17.dp else 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph(icon, if (facade) 18 else 14, text)
                Text(label, color = text, style = if (facade) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun Square(
    state: PineState, actions: PineActions, selected: Int, bottom: Dp,
    jump: (Int) -> Unit, threeD: () -> Unit, onImageError: () -> Unit = {}, fromSearch: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val landmarks = state.landmarks
    val large = LocalDensity.current.fontScale > 1.25f
    Column(Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(bottom = bottom)) {
        Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable {
                if (fromSearch) actions.back() else jump(-1)
            }, verticalAlignment = Alignment.CenterVertically) {
                Glyph("ArrowLeft", 19, colors.secondary)
                Text(if (fromSearch) " К поиску" else " Корпус №1", color = colors.secondary, style = MaterialTheme.typography.titleSmall)
            }
            PineIconButton("Search", "Найти место", actions::search)
            TopActions(state, actions)
        }
        Row(Modifier.fillMaxWidth().padding(18.dp, 12.dp), verticalAlignment = Alignment.Bottom) {
            Text("Театральная\nплощадь", Modifier.weight(1f), fontFamily = Geologica,
                fontWeight = FontWeight.Bold, fontSize = if (large) 22.sp else 35.sp,
                lineHeight = if (large) 25.sp else 36.sp, letterSpacing = (-1.4).sp)
            Button(threeD, contentPadding = PaddingValues(14.dp, 10.dp)) { Glyph("Maximize2", 17); Text(" 3D") }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            CityImage(selected + 1, Modifier.fillMaxSize(), onImageError)
            if (selected > 0) Box(Modifier.align(Alignment.BottomStart).padding(15.dp)) {
                MapButton("Вся площадь", "Maximize2") { jump(0) }
            } else if (!large) {
                // Marker anchors are tied to the square camera's normalized coordinates.
                val anchors = listOf(.51f to .8f, .30f to .24f, .67f to .20f, .713f to .45f)
                anchors.forEachIndexed { index, (x, y) ->
                    val align = Alignment { size, space, _ ->
                        androidx.compose.ui.unit.IntOffset((space.width * x).toInt() - size.width / 2,
                            (space.height * y).toInt() - size.height)
                    }
                    MapPin(landmarks[index], index == 0, Modifier.align(align)) { jump(if (index == 0) -1 else index) }
                }
            }
        }
        if (selected == 0) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                landmarks.indices.chunked(if (large) 1 else 2).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { index ->
                            Surface(
                                onClick = { jump(if (index == 0) -1 else index) },
                                modifier = Modifier.weight(1f), shape = RoundedCornerShape(17.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Row(Modifier.padding(10.dp).heightIn(min = 30.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Glyph(cityIcons[index], 20, colors.secondary)
                                    Text(landmarks[index], Modifier.weight(1f).padding(start = 6.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                    Glyph("ChevronRight", 16)
                                }
                            }
                        }
                    }
                }
            }
        } else Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(cityIcons[selected], 22, colors.secondary)
                Text(" ${landmarks[selected]}", style = MaterialTheme.typography.titleLarge)
            }
            Text(descriptions[selected])
            TextButton({ jump(0) }) { Text("Все места  "); Glyph("ArrowRight", 18) }
        }
    }
}

@Composable
internal fun NoGraphics(state: PineState, actions: PineActions, root: Boolean, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp).padding(bottom = if (root) 80.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!root) PineIconButton("ArrowLeft", "Назад", actions::back)
            Text("Кампус", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            TopActions(state, actions)
        }
        val colors = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().background(colors.tertiaryContainer, RoundedCornerShape(17.dp)).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph("Map", 21, colors.tertiary)
            Text("Не удалось открыть карту", color = colors.tertiary, style = MaterialTheme.typography.bodyMedium)
        }
        ActionButton("Повторить", retry, "RefreshCw", soft = true)
        ActionButton("Найти место", actions::search, "Search")
        ActionButton("План корпуса №1", { actions.floor() }, "Layers", soft = true)
        state.landmarks.forEachIndexed { index, name ->
            Text(name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            Text(descriptions[index], color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
