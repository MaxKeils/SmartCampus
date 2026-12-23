package ru.smartcampus.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.delay
import ru.smartcampus.domain.*
import ru.smartcampus.feature.campus.*
import ru.smartcampus.feature.schedule.*
import ru.smartcampus.feature.session.*
import ru.smartcampus.ui.*
import java.time.LocalDate

@Composable
internal fun CampusNavigation(
    model: SessionViewModel,
    navigator: @Composable (LocalDate) -> Navigator = { rememberNavigator(model, it) },
) {
    val session by model.access.collectAsStateWithLifecycle()
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val demo by model.simulation.state.collectAsStateWithLifecycle()
    val week by model.week.collectAsStateWithLifecycle()
    PineTheme(prefs.theme) {
        val view = LocalView.current
        val window = androidx.activity.compose.LocalActivity.current?.window
        val light = MaterialTheme.colorScheme.background.luminance() > .5f
        val form = session.gate == Gate.SignedOut
        var firstWeek by rememberSaveable { mutableStateOf(true) }
        val waiting = session.gate == Gate.Active && firstWeek && week.loading && !week.slow &&
            week.schedule == null && !week.corrupted && !demo.offline
        val paper = (session.gate == Gate.Active && !waiting) || session.gate == Gate.Unavailable
        SideEffect {
            if (form) firstWeek = true
            if (session.gate == Gate.Active && !waiting) firstWeek = false
            if (window != null) WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light && paper
                isAppearanceLightNavigationBars = light && (form || paper)
            }
        }
        Surface(Modifier.fillMaxSize(), color = if (paper) MaterialTheme.colorScheme.background else Pine,
            contentColor = MaterialTheme.colorScheme.onBackground) {
            if (form) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars)
                    .background(MaterialTheme.colorScheme.background))
            }
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                when (session.gate) {
                    Gate.Restoring -> Unit
                    Gate.Unavailable -> Unavailable(model, session)
                    Gate.SignedOut -> SignIn(model, session)
                    Gate.Active -> key("pine-v2") {
                        // A new key isolates this stack from the v1 serializer containing full Room objects.
                        val nav = navigator(demo.now.toLocalDate())
                        // Only the initial home destination may prepare a local plan while
                        // the first request is in flight. Never start a restored route early.
                        val home = nav.stack.lastOrNull() == Shell && nav.tab.value == Tab.Now
                        if (home || !waiting) {
                            val moment = remember(week.schedule, demo.now) { week.schedule?.moment(demo.now) ?: Moment() }
                            val state = PineState(demo, week, prefs, moment, LocalDate.ofEpochDay(nav.day.value), nav.weekly.value, session.temporary, model.campus.places)
                            val viewport = if (waiting) Modifier.fillMaxSize().clipToBounds().excludeFromTraversal()
                                else Modifier.fillMaxSize().notebook()
                            NavDisplay(backStack = nav.stack, onBack = nav::back, modifier = viewport,
                                entryProvider = entryProvider {
                                    entry<Shell> { HomeTabs(state, nav, waiting) }
                                    entry<Changes> { ChangesScreen(state, nav) }
                                    entry<LessonDetails> { key ->
                                        val lesson = state.schedule?.lessons?.find { it.id == key.id }
                                        LaunchedEffect(lesson) { if (lesson?.previous != null) model.mark(listOf(lesson)) }
                                        DetailsScreen(state, nav, key.id)
                                    }
                                    entry<Search> { SearchScreen(state, nav, model.campus) }
                                    entry<Landmark> { CampusScreen(state, nav, it.index) }
                                    entry<Floor> { FloorScreen(state, nav, it.id) }
                                    entry<RoomRoute> { RouteScreen(state, nav, it.id, it.lessonId, model.campus) }
                                    entry<Arrival> { ArrivalScreen(state, nav, it.id, it.lessonId) }
                                })
                            if (!waiting) {
                                nav.room.value?.let { RoomSheet(state, nav, it) }
                                if (nav.profile.value) Profile(state, model, session, nav::back)
                            }
                        }
                        // An opaque Surface also blocks touches to the shell while the
                        // renderer prepares its first shadows, fonts and gradients.
                        if (waiting) Surface(Modifier.fillMaxSize(), color = Pine) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                PineLoader(Modifier.size(98.dp, 71.dp))
                            }
                        }
                    }
                }
            }
            // Fade over already loaded content. No timer holds the session or the first request.
            val splash = remember { MutableTransitionState(session.gate == Gate.Restoring) }
            splash.targetState = session.gate == Gate.Restoring
            AnimatedVisibility(splash, exit = fadeOut(tween(310))) {
                Box(Modifier.fillMaxSize().background(Pine).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Welcome()
                }
            }
        }
    }
}

@Composable
internal fun rememberNavigator(model: SessionViewModel, today: LocalDate): Navigator {
    val stack = rememberNavBackStack(Shell)
    val tab = rememberSaveable { mutableStateOf(Tab.Now) }
    val date = rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val weekly = rememberSaveable { mutableStateOf(false) }
    val profile = rememberSaveable { mutableStateOf(false) }
    val room = rememberSaveable { mutableStateOf<String?>(null) }
    val immersive = rememberSaveable { mutableStateOf(false) }
    return remember(stack, model) {
        Navigator(stack, model, tab, date, weekly, profile, room, immersive)
    }
}

// Wait for the loading animation to sustain a few smooth frames before adding work.
// On a busy device the request may finish first, cancelling preparation altogether.
private suspend fun awaitSmoothFrames() {
    var last = withFrameNanos { it }
    var smooth = 0
    while (smooth < 3) {
        val now = withFrameNanos { it }
        smooth = if (now - last <= 25_000_000L) smooth + 1 else 0
        last = now
    }
}

@Composable
private fun homeStage(waiting: Boolean, canPrepare: Boolean, scroll: ScrollState): HomeStage {
    // A response always wins. Avoid measuring partial content against a restored scroll offset.
    if (!waiting) return HomeStage.Ready
    val atTop by remember(scroll) { derivedStateOf { scroll.value == 0 } }
    if (!canPrepare || !atTop) return HomeStage.Empty
    LaunchedEffect(Unit) { prepareOrbit() }
    val stage by produceState(HomeStage.Empty) {
        awaitSmoothFrames()
        value = HomeStage.Navigation
        awaitSmoothFrames()
        value = HomeStage.Header
        // Give the first WebView priority over the card and its bitmap uploads.
        if (MapEngine.needsFirstView) delay(MapEngine.entranceDelayMillis)
        awaitSmoothFrames()
        value = HomeStage.Card
        // Measuring the card and uploading its gradients and shadows are both
        // expensive. Keep the draws out of the frame that measures the card.
        awaitSmoothFrames()
        value = HomeStage.Painted
    }
    return stage
}

@Composable
private fun HomeTabs(state: PineState, nav: Navigator, waiting: Boolean) {
    val holder = rememberSaveableStateHolder()
    val tab = nav.tab.value
    val visibleNow = rememberUpdatedState(!waiting && tab == Tab.Now)
    val homeScroll = rememberScrollState()
    val loaded = state.schedule != null && !state.week.loading
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shellVisible = lifecycle == Lifecycle.State.RESUMED &&
        !nav.profile.value && nav.room.value == null && nav.stack.lastOrNull() == Shell
    val canPrepare = (loaded || waiting) && tab == Tab.Now && shellVisible
    val stage = homeStage(waiting, canPrepare, homeScroll)
    Box(Modifier.fillMaxSize().semantics { if (!waiting) paneTitle = tab.label }) {
        for (item in Tab.entries) {
            val active = item == tab && (!waiting || (item == Tab.Now && stage >= HomeStage.Header))
            val eligible = item == Tab.Campus || (item == Tab.Schedule && !waiting && !state.weekly)
            val keepMap = item == Tab.Campus && shellVisible && !MapEngine.needsFirstView &&
                (tab == Tab.Schedule || (tab == Tab.Now && state.week.loading && state.week.slow))
            TabPage(item, active, loaded || waiting, canPrepare && eligible, keepMap, homeScroll, waiting) { preparing ->
                holder.SaveableStateProvider(item.name) {
                    when (item) {
                        Tab.Now -> NowScreen(state, nav, visibleNow, homeScroll, stage)
                        Tab.Schedule -> ScheduleScreen(state, nav, preparing)
                        Tab.Campus -> CampusScreen(state, nav, 0, active, preparing)
                    }
                }
            }
        }
        if (stage >= HomeStage.Navigation && (!nav.fullscreen.value || tab != Tab.Campus)) Box(Modifier.align(Alignment.BottomCenter)) {
            NavigationPill(tab, interactive = !waiting, select = nav::select)
        }
    }
}

@Composable
private fun TabPage(
    item: Tab,
    active: Boolean,
    loaded: Boolean,
    canPrepare: Boolean,
    keepMap: Boolean,
    homeScroll: ScrollState,
    waiting: Boolean,
    content: @Composable (preparing: Boolean) -> Unit,
) {
    if (!active && !loaded && !keepMap) return
    var visited by remember { mutableStateOf(active) }
    val preparing = !active && !visited
    if (preparing) {
        if (!canPrepare && !keepMap) return
        var ready by remember { mutableStateOf(false) }
        // The journal and a slow response can retain a live first map, never start a new one.
        // Keep the same effect so switching tabs cannot renew its 15-second lease.
        if (!ready && (!canPrepare || homeScroll.isScrollInProgress)) return
        LaunchedEffect(Unit) {
            // Stagger both tasks after the home animation.
            if (!waiting) delay(if (item == Tab.Campus) 1_050 else 700)
            if (item == Tab.Campus && !MapEngine.needsFirstView) return@LaunchedEffect
            ready = true
            if (item == Tab.Campus) {
                delay(15_000)
                ready = false
            }
        }
        if (!ready) return
    }
    if (active) SideEffect { visited = true }
    val bottom = if (item == Tab.Campus) 0.dp else 80.dp
    Box(Modifier.tabViewport(active, preparing).padding(bottom = bottom)) { content(preparing) }
}

private fun Modifier.excludeFromTraversal() = clearAndSetSemantics {}.focusProperties {
    canFocus = false
    onEnter = { cancelFocusChange() }
}.focusGroup()

private fun Modifier.tabViewport(active: Boolean, preparing: Boolean): Modifier {
    if (active) return fillMaxSize()
    val hidden = excludeFromTraversal()
    // The first map needs a real viewport for the SVG and its labels. Keep its
    // bounds outside the touch area and its draw layer invisible until the tap.
    if (preparing) return hidden.fillMaxSize().graphicsLayer {
        translationX = -size.width
        alpha = 0f
    }
    return hidden.layout { _, _ -> layout(0, 0) {} }
}

@Composable
private fun NavigationPill(active: Tab, interactive: Boolean, select: (Tab) -> Unit) {
    val ink = Color(0xFFCDE4DA)
    val showIcons = LocalDensity.current.fontScale <= 1.15f
    val label = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp)
    val autoSize = remember { TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 13.sp, stepSize = .5.sp) }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        shape = CircleShape, color = Pine, shadowElevation = 6.dp) {
        val group = if (interactive) Modifier.selectableGroup() else Modifier.clearAndSetSemantics {}
        Row(Modifier.padding(5.dp).then(group), verticalAlignment = Alignment.CenterVertically) {
            for (item in Tab.entries) {
                val selected = item == active
                val fg = if (selected) Pine else ink
                // Install the actual tab nodes on reveal so accessibility services
                // learn about them even when labels and bounds have not changed.
                val tab = if (interactive) Modifier.selectable(selected, role = Role.Tab) { select(item) } else Modifier
                Row(Modifier.weight(if (item == Tab.Schedule) 1.33f else 1f)
                    .heightIn(min = 52.dp).clip(CircleShape).background(if (selected) Mint else Color.Transparent)
                    .then(tab).padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (showIcons) {
                        Glyph(item.icon, 18, fg)
                        Spacer(Modifier.width(4.dp))
                    }
                    BasicText(item.label, maxLines = 1, autoSize = autoSize, style = label, color = { fg })
                }
            }
        }
    }
}
