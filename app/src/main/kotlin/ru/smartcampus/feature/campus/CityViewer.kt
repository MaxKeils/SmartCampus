package ru.smartcampus.feature.campus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import ru.smartcampus.ui.*

@Composable
internal fun CityViewer(
    landmarks: List<String>, start: Int, motion: DoorTransition,
    close: () -> Unit, enter: () -> Unit,
) {
    val views = listOf("Главный вход", "Вся площадь") + landmarks.drop(1) +
        listOf("Памятник", "На юг", "Сверху", landmarks.first())
    val channel = remember { MapChannel() }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var camera by rememberSaveable { mutableStateOf("") }
    var preset by rememberSaveable { mutableIntStateOf(start) }
    var streets by rememberSaveable { mutableStateOf(true) }
    val initial = remember {
        JSONObject().put("preset", preset).put("streets", streets).apply {
            if (camera.isNotEmpty()) put("camera", JSONArray(camera))
        }
    }
    val colors = MaterialTheme.colorScheme
    BackHandler { close() }
    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(motion.controls.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Театральная площадь", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            PineIconButton("X", "Закрыть 3D", close)
        }
        Box(Modifier.weight(1f).fillMaxWidth().then(motion.frame)) {
            if (failed || !ready) CityImage(preset, Modifier.fillMaxSize())
            if (!failed) {
                MapSurface(MapPage.City, channel, initial, ready, { failed = true }, motion.exterior) { type, value ->
                    when (type) {
                        "ready" -> ready = true
                        "inside", "camera" -> if (value.optInt("preset") == preset) {
                            if (value.has("x") && value.has("y")) {
                                motion.viewerDoor = Offset(value.getDouble("x").toFloat(), value.getDouble("y").toFloat())
                            }
                            camera = if (value.optBoolean("moved")) value.optJSONArray("a")?.toString().orEmpty() else ""
                            if (type == "inside" && !motion.ready) enter()
                        }
                    }
                }
                if (ready) {
                    Row(
                        motion.controls.align(Alignment.BottomCenter).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PineIconButton("RotateCcw", "Повернуть влево", { channel.send("turn", -25) })
                        PineIconButton("RotateCw", "Повернуть вправо", { channel.send("turn", 25) })
                        PineIconButton("Plus", "Приблизить", { channel.send("zoom", 1.28) })
                        PineIconButton("Minus", "Отдалить", { channel.send("zoom", 1 / 1.28) })
                    }
                    if (preset == 7 && camera.isEmpty()) {
                        FilterChip(
                            streets, { streets = !streets; channel.send("street", streets) }, { Text("Улицы") },
                            modifier = motion.controls.align(Alignment.TopEnd).padding(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surface, selectedContainerColor = colors.primary,
                                selectedLabelColor = colors.onPrimary,
                            ),
                        )
                    }
                } else PineLoader(Modifier.align(Alignment.Center).size(52.dp), Pine)
            }
        }
        Row(
            motion.controls.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (id in listOf(1, 7, 6, 8, 0, 2, 3, 4, 5)) {
                FilterChip(id == preset && camera.isEmpty(), {
                    preset = id
                    camera = ""
                    if (!failed) channel.send("preset", id)
                }, { Text(views[id]) }, enabled = ready || failed)
            }
        }
        Text(
            if (failed) "Выберите вид на площадь" else "Потяните, чтобы повернуть карту. Сведите пальцы, чтобы отдалить.",
            motion.controls.padding(start = 15.dp, end = 15.dp, bottom = 12.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}
