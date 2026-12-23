package ru.smartcampus.feature.campus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.smartcampus.domain.*
import ru.smartcampus.ui.*

internal val Place.routeTitle get() = "Маршрут в $name"

private fun PineState.routeRoom(id: String) =
    places.find { it.id == id && it.kind == PlaceKind.Room && it.routable }

@Composable
private fun MissingRoom(actions: PineActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Bar("Маршрут", actions::back)
        EmptyPage("MapPin", "Аудитории больше нет на плане") {
            ActionButton("Другая аудитория", actions::search, "Search")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSheet(state: PineState, actions: PineActions, id: String) {
    val place = state.places.find { it.id == id }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = actions::back, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = colors.background, scrimColor = Color(0x66001C16),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Glyph("MapPin", 24, colors.secondary)
                Text(place?.name ?: "Аудитория", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                PineIconButton("X", "Закрыть окно", actions::back)
            }
            if (place != null) Text(place.addressLabel(), color = colors.onSurfaceVariant)
            Text("Маршрут в эту аудиторию недоступен", Modifier.padding(bottom = 12.dp))
            ActionButton("Другая аудитория", actions::search, "Search")
            ActionButton("Закрыть", actions::back, null, soft = true)
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun RouteScreen(
    state: PineState,
    actions: PineActions,
    id: String,
    lessonId: String?,
    repository: CampusRepository,
) {
    val destination = state.routeRoom(id) ?: return MissingRoom(actions)
    val demo = state.demo
    // Persist completed routes only. An outstanding operation must be restarted after process death.
    var available by rememberSaveable(id, lessonId) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf<Problem?>(null) }
    var slow by remember { mutableStateOf(false) }
    val waiting = lessonId != null && state.schedule == null
    val lesson = state.schedule?.lessons?.find { it.id == lessonId }
    val valid = lessonId == null || lesson?.current?.room?.id == id
    LaunchedEffect(id, lessonId, demo.offline, attempt, valid) {
        if (!available && valid) {
            problem = null
            slow = false
            val hint = launch { delay(3000); slow = true }
            problem = repository.route(id, demo)
            hint.cancel()
            available = problem == null
        }
    }
    when {
        waiting -> Column(Modifier.fillMaxSize()) {
            Bar(destination.routeTitle, actions::back)
            Box(Modifier.verticalScroll(rememberScrollState())) {
                WeekWait(state, actions, "Адрес ещё не проверен", "Сверяем адрес")
            }
        }
        available -> IndoorMap(state, actions, destination = destination, lessonId = lessonId, close = actions::back)
        else -> Column(Modifier.fillMaxSize()) {
            Bar(destination.routeTitle, actions::back)
            if (!valid) {
                AddressWarning(lesson, actions)
            } else if (problem == null) {
                MapLoading(slow)
            } else {
                val offline = problem == Problem.Offline
                Box(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 12.dp)) {
                    EmptyPage("CloudOff", if (offline) "Нет подключения" else "Не удалось получить план",
                        destination.addressLabel()) {
                        ActionButton("Построить по плану", { available = true }, "MapPin")
                        Spacer(Modifier.height(10.dp))
                        ActionButton("Повторить", {
                            if (problem != null) {
                                problem = null
                                attempt++
                            }
                        }, "RefreshCw", soft = true)
                    }
                }
            }
        }
    }
}

@Composable
fun ArrivalScreen(state: PineState, actions: PineActions, id: String, lessonId: String?) {
    val destination = state.routeRoom(id) ?: return MissingRoom(actions)
    val colors = MaterialTheme.colorScheme
    val lesson = state.schedule?.lessons?.find { it.id == lessonId }
    Column(Modifier.fillMaxSize()) {
        Bar("Маршрут", actions::back)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val success = remember { Animatable(0f) }
            LaunchedEffect(Unit) { success.animateTo(1f, tween(220)) }
            Box(Modifier.size(96.dp).graphicsLayer {
                alpha = .3f + .7f * success.value
                scaleX = .86f + .14f * success.value
                scaleY = scaleX
            }.background(Mint, CircleShape), contentAlignment = Alignment.Center) {
                Glyph("Check", 48, Pine)
            }
            Text("Вы на месте", style = MaterialTheme.typography.headlineMedium)
            Text(destination.name, style = MaterialTheme.typography.headlineMedium, color = colors.secondary)
            Text(destination.addressLabel(), color = colors.onSurfaceVariant)
            if (lessonId != null) {
                when {
                    state.schedule == null -> WeekWait(state, actions, "Адрес ещё не проверен")
                    lesson?.current?.room?.id != id -> AddressWarning(lesson, actions)
                    else -> Column(
                        Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(20.dp))
                            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp)).padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(lesson.subject, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Text(lesson.current.time, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            ActionButton("К расписанию", { actions.schedule(lesson?.current?.date ?: state.today) }, "CalendarDays")
        }
    }
}

@Composable
internal fun AddressWarning(lesson: Lesson?, actions: PineActions) {
    if (lesson == null) Notice("Занятие не найдено", "Занятия больше нет в расписании", null, {})
    else Notice("Место изменилось", "${lesson.subject} теперь в ${lesson.current.room.name}",
        "Открыть новое место", { actions.place(lesson.current.room.id, lesson.id) })
}

