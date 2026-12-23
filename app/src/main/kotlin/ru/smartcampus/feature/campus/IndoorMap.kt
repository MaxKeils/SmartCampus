package ru.smartcampus.feature.campus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.Place
import ru.smartcampus.ui.*

internal fun Place.matchesArrival(targetId: String?, level: Int?, step: Int?, lastStep: Int?) =
    id == targetId && floor == level && step != null && step >= 0 && step == lastStep

@Composable
fun FloorScreen(state: PineState, actions: PineActions, id: String) {
    IndoorMap(state, actions, id, close = actions::back)
}

@Composable
internal fun IndoorMap(
    state: PineState,
    actions: PineActions,
    selection: String = "none",
    destination: Place? = null,
    lessonId: String? = null,
    zoomOut: Boolean = false,
    active: Boolean = true,
    behindFacade: Boolean = false,
    onLoaded: (Offset) -> Unit = {},
    onMapHeight: (Int) -> Unit = {},
    close: () -> Unit,
) {
    // Local routes stay in the viewer. Only a navigation entry can confirm arrival.
    val route = destination != null
    val place = destination?.id ?: selection
    var full by rememberSaveable(place, route) { mutableStateOf(false) }
    var camera by rememberSaveable(place, route) { mutableStateOf("{}") }
    val initialLevel = state.places.find { it.id == selection }?.floor ?: 1
    var level by rememberSaveable(place, route) { mutableIntStateOf(initialLevel) }
    val lesson = state.schedule?.lessons?.find { it.id == lessonId }
    val changed = when {
        !route || lessonId == null || lesson?.current?.room?.id == place -> ""
        lesson == null -> "missing"
        else -> lesson.current.room.name
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < .4f
    val scale = LocalDensity.current.fontScale
    val context = LocalContext.current
    val injectedError = state.demo.failure == Failure.Floor
    var attempt by remember(injectedError) { mutableIntStateOf(0) }
    val geometry by produceState<JSONObject?>(null, state.places, attempt) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val spots = context.assets.open("campus/ground.json").bufferedReader().use { JSONArray(it.readText()) }
                for (index in 0 until spots.length()) {
                    val spot = spots.getJSONObject(index)
                    spot.put("name", state.places.first { it.id == spot.getString("id") }.name)
                }
                val legs = context.assets.open("campus/route.json").bufferedReader().use { JSONObject(it.readText()) }
                // WebView decodes the plan data once. Keep it out of the saved camera state.
                val plans = JSONObject()
                for (floor in 2..5) {
                    val source = context.assets.open("campus/level$floor.json").bufferedReader().use { it.readText() }
                    plans.put(floor.toString(), source)
                }
                JSONObject().put("spots", spots).put("legs", legs).put("plans", plans)
            }.getOrElse { JSONObject() }
        }
    }
    var failed by remember(injectedError, attempt) { mutableStateOf(injectedError && attempt == 0) }
    val channel = remember(place, route, changed, dark, attempt, injectedError) { MapChannel() }
    var ready by remember(channel) { mutableStateOf(false) }
    val back = {
        when {
            !ready || failed || channel.port == null -> if (full) full = false else close()
            else -> channel.send("back", full)
        }
    }
    BackHandler(enabled = active) { back() }
    val parked = !active && behindFacade
    val interactive = active && !behindFacade
    LaunchedEffect(channel, parked) {
        if (parked) {
            full = false
            camera = "{}"
            level = 1
            channel.send("resetEntrance")
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (!full) {
            val title = when {
                destination != null -> destination.routeTitle
                level == 1 -> "Первый этаж"
                else -> "Корпус №1, $level-й этаж"
            }
            Bar(title, { if (interactive) back() }) {
                if (!route || (!failed && ready)) PineIconButton("Maximize2", "Развернуть карту", { if (interactive) full = true })
            }
            if (route && state.demo.offline && changed.isEmpty()) {
                Text("Маршрут доступен без сети", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            PineIconButton("Minimize2", "Свернуть карту", { if (interactive) full = false }, Modifier.align(Alignment.End))
        }
        val content = geometry
        when {
            content == null -> if (!behindFacade) MapLoading(full = full)
            failed || content.length() == 0 -> {
                LaunchedEffect(Unit) { onLoaded(Offset(.5f, .72f)) }
                if (changed.isNotEmpty()) {
                    AddressWarning(lesson, actions)
                } else {
                    val snapshot = JSONObject(camera)
                    val targetId = snapshot.optString("targetId")
                    val target = destination ?: state.places.find { it.id == targetId }
                    FloorFallback(content, snapshot.optString("place", place), level,
                        target, snapshot.optJSONObject("origin")?.optString("id")) {
                        if (MapEngine.available == false) MapEngine.prepare(context)
                        attempt++
                    }
                }
            }
            else -> key(channel) {
                val initial = remember {
                    val restored = JSONObject(camera)
                    if (!restored.has("place")) restored.put("place", place)
                    // The camera can be focused on a different room while picking a start.
                    if (route) restored.put("targetId", place)
                    restored.put("changed", changed).put("route", route)
                    JSONObject().put("state", restored).put("spots", content.getJSONArray("spots"))
                        .put("legs", content.getJSONObject("legs"))
                        .put("plans", content.getJSONObject("plans"))
                        .put("zoomOut", zoomOut).put("dark", dark).put("scale", scale.toDouble())
                }
                Box(Modifier.fillMaxSize()) {
                    MapSurface(MapPage.Floor, channel, initial, ready, { failed = true },
                        Modifier.fillMaxSize().onSizeChanged { onMapHeight(it.height) },
                        // Expose the page only after it has removed body.inert and the
                        // loading overlay. A replaced route starts with a new document.
                        interactive = interactive && ready) { type, value ->
                        if (type == "ready" || (type == "camera" && ready && zoomOut)) {
                            onLoaded(Offset(value.optDouble("x", .5).toFloat().coerceIn(0f, 1f),
                                value.optDouble("y", .72).toFloat().coerceIn(0f, 1f)))
                        }
                        if (!active && type != "ready") return@MapSurface
                        when (type) {
                            "ready" -> ready = true
                            "camera" -> {
                                camera = value.toString()
                                level = value.optInt("level", 1).coerceIn(1, 5)
                            }
                            "arrived" -> if (destination != null && changed.isEmpty() && destination.matchesArrival(
                                value.opt("targetId") as? String, value.opt("level") as? Int,
                                value.opt("step") as? Int, value.opt("lastStep") as? Int,
                            )) actions.arrival(lessonId, destination.id)
                            "resolve" -> if (changed.isNotEmpty()) {
                                if (lesson == null) actions.schedule(state.today)
                                else actions.place(lesson.current.room.id, lesson.id)
                            }
                            "exit" -> if (zoomOut && !route) close()
                            "back" -> close()
                            "collapse" -> full = false
                        }
                    }
                    if (!ready && !behindFacade) MapLoading(full = full)
                }
            }
        }
    }
}

@Composable
internal fun MapLoading(slow: Boolean = false, full: Boolean = false) {
    // Balance the top bar (or the collapse control) to centre the mark on the screen.
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).notebook()
        .padding(bottom = if (full) 48.dp else 68.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        PineLoader(Modifier.size(64.dp), MaterialTheme.colorScheme.secondary)
        if (slow) Text("Это дольше обычного", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FloorFallback(
    content: JSONObject, place: String, level: Int, target: Place?, originId: String?, retry: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Не удалось показать план", fontFamily = Geologica, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("Корпус №1, Московская, 36")
        ActionButton("Повторить", retry, "RefreshCw")
        val fromEntry = originId == null || originId == "entry"
        val legs = content.optJSONObject("legs")
        if (fromEntry && target?.id == LEGACY_ROOM_ID && legs != null) {
            for (floor in 1..3) {
                val section = legs.getJSONObject(floor.toString())
                val caption = "$floor-й этаж"
                Text(caption, color = MaterialTheme.colorScheme.secondary)
                Text(section.getString("name"), style = MaterialTheme.typography.titleMedium)
                Directions(section.getJSONArray("hints"))
            }
            return@Column
        }
        val floor = target?.floor ?: level
        if (floor > 1 || !fromEntry) {
            val selection = when {
                target != null && floor > 1 -> "Аудитория ${target.name}, "
                target != null -> "${target.name}, "
                place.startsWith("1-") -> "Аудитория ${place.replace('-', '‑')}, "
                else -> ""
            }
            Text("$selection$floor-й этаж")
            return@Column
        }
        val spots = content.optJSONArray("spots") ?: return@Column
        Column {
            for (i in 0 until spots.length()) {
                val spot = spots.getJSONObject(i)
                var expanded by rememberSaveable { mutableStateOf(spot.getString("id") == (target?.id ?: place)) }
                Row(
                    Modifier.fillMaxWidth().semantics {
                        stateDescription = if (expanded) "Путь показан" else "Путь скрыт"
                    }.clickable(role = Role.Button) { expanded = !expanded }
                        .heightIn(min = 54.dp).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(if (expanded) "ChevronDown" else "ChevronRight", 17)
                    Text(spot.getString("name"), style = MaterialTheme.typography.labelLarge)
                }
                if (expanded) {
                    Column(Modifier.padding(start = 22.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Directions(spot.getJSONArray("hints"))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun Directions(hints: JSONArray) {
    for (n in 0 until hints.length()) Text("${n + 1}. ${hints.getString(n)}", fontWeight = FontWeight.Medium)
}
