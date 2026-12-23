package ru.smartcampus.feature.campus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.smartcampus.domain.*
import ru.smartcampus.ui.*

private sealed interface Matches {
    data object Pending : Matches
    data object Waiting : Matches
    data object Slow : Matches
    data object Failed : Matches
    class Results(places: List<Place>) : Matches {
        val groups = places.groupBy { it.kind }
    }
}

@Composable
fun SearchScreen(state: PineState, actions: PineActions, repository: CampusRepository) {
    val text = rememberTextFieldState()
    val input = text.text.toString()
    var savedFilter by rememberSaveable { mutableStateOf("") }
    val filter = savedFilter.takeIf { it == "1" }.orEmpty()
    var submitted by rememberSaveable(input) { mutableStateOf(false) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val recentSelection = remember(input, filter) {
        if (normalizeQuery(input).isEmpty()) null else Recent(input.trim(), filter)
    }
    val empty = recentSelection == null && filter.isEmpty()
    val demo = state.demo
    var inFlight by remember(input, filter, demo.offline) { mutableStateOf(false) }
    val search: () -> Unit = {
        submitted = true
        if (!inFlight) attempt++
        focus.clearFocus()
    }
    // Replacing a search disposes the old coroutine and its delayed progress hint together.
    val (scroll, matches) = key(input, filter, demo.offline, attempt) {
        // Preserve the selected results and scroll anchor across a trip to a place or floor.
        val list = rememberLazyListState()
        var resultIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
        val cached = remember(resultIds, repository) {
            val restored = resultIds
            when {
                empty -> Matches.Results(repository.places.filter { it.kind != PlaceKind.Room })
                restored != null -> {
                    val byId = repository.places.associateBy { it.id }
                    Matches.Results(restored.mapNotNull(byId::get))
                }
                else -> null
            }
        }
        val matches = if (cached != null) cached else {
            val result by produceState<Matches>(Matches.Pending) {
                if (!submitted && !demo.offline) delay(180)
                inFlight = true
                val indicator = launch { delay(160); value = Matches.Waiting }
                val slow = launch { delay(3_000); value = Matches.Slow }
                val (places, error) = repository.search(input, filter, demo)
                indicator.cancel()
                slow.cancel()
                inFlight = false
                if (error == null) resultIds = places.map { it.id }
                else value = Matches.Failed
            }
            result
        }
        list to matches
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Bar("Поиск места", actions::back)
        LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(20.dp)) {
            // Keep the field in the same composition while the query and its results change.
            item(key = "header", contentType = "header") {
                SearchHeader(text, filter, search, clear = {
                    text.clearText()
                    submitted = false
                }, onFilter = {
                    savedFilter = if (filter.isEmpty()) "1" else ""
                    submitted = false
                })
                Spacer(Modifier.height(14.dp))
                if (demo.offline) {
                    Text("Поиск работает без интернета",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when {
                empty && submitted -> item {
                    Text("Введите номер или название", color = MaterialTheme.colorScheme.tertiary)
                }
                matches is Matches.Pending -> Unit
                matches is Matches.Waiting || matches is Matches.Slow -> item {
                    LoadingList(if (input.any(Char::isDigit)) "Ищем аудиторию" else "Ищем место", matches is Matches.Slow)
                }
                matches is Matches.Failed -> item {
                    EmptyPage("CloudOff", "Поиск не удался", "Попробуйте ещё раз") {
                        ActionButton("Повторить", search, "RefreshCw")
                    }
                }
                matches is Matches.Results && matches.groups.isEmpty() -> item {
                    EmptyPage("Search", "Место не найдено", "Проверьте название или номер") {
                        if (input.isNotEmpty()) {
                            ActionButton("Очистить запрос", { text.clearText(); submitted = false }, null)
                        }
                        if (filter.isNotEmpty()) {
                            if (input.isNotEmpty()) Spacer(Modifier.height(10.dp))
                            ActionButton("Убрать фильтр", { savedFilter = ""; submitted = false }, null, soft = input.isNotEmpty())
                        }
                    }
                }
                matches is Matches.Results -> {
                    if (empty) item(key = "suggestions") {
                        state.moment.item?.takeIf { state.moment.conflict.isEmpty() }?.let { lesson ->
                            GroupLabel(lesson.subject)
                            PlaceRow(lesson.current.room) {
                                focus.clearFocus()
                                actions.place(lesson.current.room.id, lesson.id)
                            }
                        }
                        if (state.prefs.recent.isNotEmpty()) GroupLabel("Недавние запросы")
                        state.prefs.recent.forEach { recent ->
                            ResultRow(recent.query, "History", recent.filter.takeIf { it.isNotEmpty() }?.let { "Корпус №$it" }) {
                                text.setTextAndPlaceCursorAtEnd(recent.query)
                                savedFilter = recent.filter
                                search()
                            }
                        }
                    }
                    for ((kind, places) in matches.groups) {
                        item(key = "heading:$kind", contentType = "heading") {
                            GroupLabel(when (kind) {
                                PlaceKind.Room -> "Аудитории"
                                PlaceKind.Ground -> "Корпус №1, 1-й этаж"
                                PlaceKind.City -> "Театральная площадь"
                            })
                        }
                        items(places, key = { "place:${it.id}" }, contentType = { it.kind }) { place ->
                            PlaceRow(place) {
                                focus.clearFocus()
                                recentSelection?.let(actions::remember)
                                actions.place(place.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHeader(
    fieldState: TextFieldState, filter: String, search: () -> Unit, clear: () -> Unit, onFilter: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            fieldState,
            Modifier.weight(1f).heightIn(min = 54.dp).background(colors.surface, shape)
                .border(1.dp, colors.outlineVariant, shape).padding(start = 14.dp)
                .semantics { contentDescription = "Номер или место" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary), lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = InputTransformation.maxLengthReject(60),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { search() },
            decorator = { field ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (fieldState.text.isEmpty()) Text("Номер или место", color = colors.onSurfaceVariant)
                        field()
                    }
                    if (fieldState.text.isNotEmpty()) {
                        IconButton(clear, Modifier.semantics { contentDescription = "Очистить запрос" }) {
                            Glyph("X", 19)
                        }
                    }
                }
            },
        )
        Button(search, Modifier.heightIn(min = 54.dp), shape = shape, contentPadding = PaddingValues(horizontal = 16.dp)) {
            Text("Найти")
        }
    }
    val active = filter.isNotEmpty()
    Box(
        Modifier.padding(top = 12.dp).heightIn(min = 48.dp).clip(shape)
            .background(if (active) colors.primary else colors.background)
            .border(1.dp, colors.outlineVariant, shape).semantics { selected = active }
            .clickable(role = Role.Button, onClick = onFilter).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Только корпус №1", fontWeight = FontWeight.SemiBold,
            color = if (active) colors.onPrimary else colors.onSurface)
    }
}

@Composable
private fun GroupLabel(label: String) {
    Text(label, Modifier.padding(top = 12.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun PlaceRow(place: Place, selected: () -> Unit) {
    if (place.kind == PlaceKind.Room) {
        ResultRow(place.name, "MapPin", place.addressLabel(), place.routable, selected)
    } else {
        val icon = when (place.id) {
            "eat" -> "Utensils"
            "med" -> "Cross"
            "wc" -> "Users"
            else -> if (place.kind == PlaceKind.City) cityIcons[place.id.last().digitToInt()] else "GraduationCap"
        }
        ResultRow(place.name, icon, onClick = selected)
    }
}

@Composable
private fun ResultRow(
    label: String, icon: String, details: String? = null, routable: Boolean? = null, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val surface = if (routable != null) {
        Modifier.padding(bottom = 6.dp).clip(shape).background(colors.surface).border(1.dp, colors.outlineVariant, shape)
    } else Modifier
    Row(surface.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = if (routable != null) 13.dp else 0.dp, vertical = if (routable != null) 15.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (routable == null) {
            Box(Modifier.size(38.dp).background(colors.secondaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Glyph(icon, 20, colors.secondary)
            }
        } else if (LocalDensity.current.fontScale <= 1.25f) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                Glyph(icon, 23, colors.secondary)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = if (routable != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
            if (details != null) Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (routable != null) Text(if (routable) "Есть схема" else "Без схемы",
                color = if (routable) colors.secondary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        Glyph("ChevronRight", 18, colors.onSurfaceVariant)
    }
    if (routable == null) HorizontalDivider(color = colors.outlineVariant)
}
