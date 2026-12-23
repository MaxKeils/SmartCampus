package ru.smartcampus.feature.campus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.smartcampus.domain.Failure
import ru.smartcampus.ui.*

@Composable
fun CampusScreen(
    state: PineState, actions: PineActions, poi: Int, active: Boolean = true, preparing: Boolean = false,
) {
    val root = poi == 0
    var view by rememberSaveable(poi) { mutableIntStateOf(if (poi > 0) poi else -1) }
    var scene by rememberSaveable { mutableIntStateOf(-1) }
    var indoor by rememberSaveable { mutableStateOf(false) }
    val immersive = indoor || scene >= 0
    val artUnavailable = state.demo.failure == Failure.Art
    var retryArt by remember(artUnavailable) { mutableStateOf(false) }
    var imageFailed by remember { mutableStateOf(false) }
    val onImageError = { imageFailed = true }
    // Keep static pages and their scroll positions, never an offscreen interactive map.
    if (!active && immersive) return
    if (root && active) {
        val navigation by rememberUpdatedState(actions)
        LaunchedEffect(immersive) { navigation.immersive(immersive) }
        DisposableEffect(Unit) { onDispose { navigation.immersive(false) } }
    }
    val bottom = if (root) 80.dp else 0.dp
    BackHandler(enabled = active && view >= 0 && root && !immersive) { view = if (view == 0) -1 else 0 }
    when {
        scene < 0 && !indoor && (imageFailed || (artUnavailable && !retryArt)) ->
            NoGraphics(state, actions, root) {
                imageFailed = false
                retryArt = true
            }
        scene < 0 && view >= 0 -> Square(
            state, actions, view, bottom, jump = { view = it },
            threeD = { scene = view + 1 }, onImageError = onImageError, fromSearch = !root,
        )
        else -> CampusEntrance(
            state, actions, root, indoor, scene, active || preparing, switch = { indoor = it },
            wide = { view = 0 }, setScene = { scene = it }, onImageError = onImageError,
        )
    }
}

@Composable
private fun CampusEntrance(
    state: PineState, actions: PineActions, root: Boolean, indoor: Boolean, scene: Int, active: Boolean,
    switch: (Boolean) -> Unit, wide: () -> Unit, setScene: (Int) -> Unit, onImageError: () -> Unit,
) {
    val motion = remember(scene) {
        // The activity can be restored on the floor without a fresh enter gesture.
        DoorTransition().apply { retained = indoor && scene < 0 }
    }
    val enter: () -> Unit = {
        motion.release()
        motion.retained = scene < 0
        switch(true)
    }
    val idleFacade = active && scene < 0 && !indoor && !motion.tracking && !motion.preparing && !motion.retained
    LaunchedEffect(motion, idleFacade) {
        if (idleFacade) {
            // Allow the first renderer more time. Later visits can skip this work
            // while the user switches tabs. Touch and pinch bypass either delay.
            delay(MapEngine.entranceDelayMillis)
            // A DOWN may arrive before Compose cancels this effect on the next frame.
            // Leave a press-owned preview disposable on ACTION_CANCEL.
            if (!motion.preparing && !motion.tracking) motion.retained = true
        }
    }
    LaunchedEffect(motion, active, indoor, motion.tracking) {
        if (!active) motion.hide() else if (!motion.tracking) motion.settle(indoor)
    }
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { motion.viewportHeight = it.height }) {
        Box(Modifier.fillMaxSize().obscured(indoor)) {
            if (scene >= 0) {
                CityViewer(state.landmarks, scene, motion, close = { setScene(-1) }, enter = enter)
            } else {
                EntranceFacade(state, actions, root, motion,
                    enter = enter, wide = wide, threeD = { setScene(0) },
                    onImageError = onImageError)
            }
        }
        if (indoor && !motion.ready) {
            Surface(Modifier.align(Alignment.Center), shape = CircleShape, color = Pine) {
                PineLoader(Modifier.size(56.dp).padding(7.dp))
            }
        }
        // Never keep a second renderer alive alongside the 3D viewer after exit.
        if (active && (indoor || motion.retained || motion.preparing || motion.floorVisible)) {
            DisposableEffect(motion) { onDispose { motion.hall = Offset.Unspecified } }
            val behind = !motion.floorVisible
            val floor = if (behind) Modifier.zIndex(-1f) else Modifier
            Box(floor.obscured(!indoor || behind)
                .then(motion.interior).background(MaterialTheme.colorScheme.background)) {
                IndoorMap(
                    state, actions, "none", zoomOut = true,
                    active = indoor, behindFacade = behind,
                    onLoaded = { motion.hall = it }, onMapHeight = { motion.mapHeight = it },
                    close = { motion.release(); switch(false) },
                )
            }
        }
        BackHandler(enabled = active && !indoor && (motion.tracking || motion.preparing)) { motion.release() }
    }
}

// Exclude the covered map from keyboard traversal as well as touch and accessibility.
private fun Modifier.obscured(hidden: Boolean): Modifier = if (!hidden) this else
    clearAndSetSemantics {}.focusProperties {
        canFocus = false
        onEnter = { cancelFocusChange() }
    }.focusGroup().pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

@Composable
private fun EntranceFacade(
    state: PineState, actions: PineActions, root: Boolean, motion: DoorTransition,
    enter: () -> Unit,
    wide: () -> Unit, threeD: () -> Unit, onImageError: () -> Unit,
) {
    var folded by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardMax = (maxHeight - (if (root) 320.dp else 296.dp)).coerceAtLeast(120.dp)
        val compact = maxHeight < 710.dp || LocalDensity.current.fontScale > 1.3f
        Column(
            Modifier.fillMaxSize()
                .padding(bottom = if (root) 80.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (root) (-30).dp else 0.dp),
        ) {
            if (!root) Box(motion.controls) { Bar("Место на карте", actions::back) }
            Box(Modifier.weight(1f).fillMaxWidth().then(motion.frame).facadePinch(motion, enter)) {
                Box(motion.exterior.pointerInput(motion) { detectTapGestures(onDoubleTap = { enter() }) }) {
                    EntranceImage(Modifier.fillMaxSize(), onError = onImageError)
                    NightVeil()
                }
                Box(Modifier.fillMaxSize().then(motion.controls)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(onClick = actions::search, modifier = Modifier.weight(1f),
                            shape = CircleShape, shadowElevation = 3.dp) {
                            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Glyph("Search", 21)
                                Text("Найти место", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TopActions(state, actions)
                    }
                    MapPin("План корпуса №1", true, Modifier.align(BiasAlignment(0f, if (compact) .04f else .31f))
                        .pointerInput(motion) {
                            awaitEachGesture {
                                awaitFirstDown(pass = PointerEventPass.Initial)
                                motion.pinPressed(true)
                                try {
                                    val up = waitForUpOrCancellation(PointerEventPass.Initial)
                                    if (!motion.preparing) up?.consume()
                                } finally {
                                    motion.pinPressed(false)
                                }
                            }
                        }, icon = "Layers", action = enter)
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(horizontal = 15.dp).padding(bottom = if (root) 54.dp else 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        MapButton("Вся площадь", "Map", wide)
                        MapButton("3D", "Maximize2", threeD)
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().heightIn(max = cardMax).then(motion.lessonPanel)
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            ) { LessonPanel(state, actions, folded) { folded = !folded } }
        }
    }
}

// One-finger drags belong to the bottom sheet. Only consume an actual two-finger zoom.
private fun Modifier.facadePinch(motion: DoorTransition, enter: () -> Unit) = pointerInput(motion) {
    awaitEachGesture {
        awaitFirstDown(pass = PointerEventPass.Initial)
        var zoom = 1f
        var moved = false
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                if (event.changes.count { it.pressed } > 1) {
                    zoom = (zoom * event.calculateZoom()).coerceIn(1f, 2f)
                    if (!moved || motion.tracking) motion.drag(zoom)
                    moved = true
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
            if (moved && motion.tracking && zoom > 1.31f) enter()
        } finally {
            if (moved) motion.release()
        }
    }
}

@Composable
private fun LessonPanel(state: PineState, actions: PineActions, folded: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val lesson = state.moment.item
    val conflict = state.moment.conflict.isNotEmpty()
    val onToggle by rememberUpdatedState(toggle)
    Box(Modifier.fillMaxWidth().height(40.dp).semantics {
        contentDescription = if (folded) "Развернуть пару" else "Свернуть пару"
    }.pointerInput(folded) {
        var distance = 0f
        detectVerticalDragGestures(
            onDragStart = { distance = 0f },
            onVerticalDrag = { change, amount -> change.consume(); distance += amount },
            onDragEnd = { if ((if (folded) -distance else distance) > 12.dp.toPx()) onToggle() },
        )
    }.clickable(role = Role.Button, onClick = toggle), contentAlignment = Alignment.Center) {
        Box(Modifier.size(48.dp, 5.dp).background(colors.outlineVariant, CircleShape))
    }
    if (folded) {
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(bottom = 14.dp)) {
            Text(when {
                state.schedule == null -> "Расписание"
                conflict -> "Совпадение по времени"
                lesson == null -> "Места рядом"
                else -> "${lesson.subject}, ${lesson.current.from}"
            }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Glyph("ChevronUp")
        }
        return
    }
    WeekNotice(state, actions)
    when {
        state.schedule == null -> if (state.week.loading) {
            PineLoader(Modifier.size(42.dp), colors.secondary)
        } else {
            Text(if (state.demo.offline) "Нет связи" else "Не удалось получить пары", Modifier.padding(bottom = 8.dp))
            ActionButton("Повторить", actions::refresh, "RefreshCw", soft = true)
        }
        conflict -> ActionButton("Совпадение по времени", { actions.schedule(state.today) },
            "TriangleAlert", soft = true, trailingIcon = "ChevronRight")
        lesson == null -> ActionButton("Места рядом", actions::search, "MapPin", soft = true, trailingIcon = "ChevronRight")
        else -> {
            val room = lesson.current.room
            Column(Modifier.fillMaxWidth().clickable { actions.lesson(lesson.id) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(state.moment.statusLabel(), Modifier.weight(1f, fill = false).graphicsLayer { rotationZ = -3f }
                        .background(Mint, RoundedCornerShape(7.dp)).padding(horizontal = 10.dp, vertical = 2.dp),
                        color = Pine, fontFamily = Caveat, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 24.sp)
                    Text(lesson.current.time, style = MaterialTheme.typography.labelLarge)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp, bottom = 5.dp)) {
                    Text(lesson.subject, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    Glyph("ChevronRight", 22)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph("MapPin", 19, colors.secondary)
                    Text(" ${room.name}", style = MaterialTheme.typography.titleMedium)
                    Text(", ${room.addressLabel()}", style = MaterialTheme.typography.bodyLarge)
                }
                if (lesson.previous != null) Row(
                    Modifier.padding(top = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Glyph("ArrowLeftRight", 17, colors.tertiary)
                    Text(lesson.transferLabel(), style = MaterialTheme.typography.bodyMedium, color = colors.tertiary)
                }
            }
            Button(
                onClick = { actions.place(room.id, lesson.id) },
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp).heightIn(min = 52.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Glyph("NavigationFilled", 19)
                Text(if (room.routable) "Маршрут в ${room.name}" else "Об аудитории ${room.name}",
                    Modifier.weight(1f).padding(horizontal = 8.dp))
                Glyph("ArrowRight", 18)
            }
        }
    }
}
