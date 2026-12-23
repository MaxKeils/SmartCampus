package ru.smartcampus.navigation

import androidx.compose.runtime.*
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import ru.smartcampus.domain.PlaceKind
import ru.smartcampus.domain.Recent
import ru.smartcampus.domain.Schedule
import ru.smartcampus.feature.session.SessionViewModel
import ru.smartcampus.ui.LEGACY_ROOM_ID
import ru.smartcampus.ui.PineActions
import java.time.LocalDate

@Serializable internal data object Shell : NavKey
@Serializable internal data class LessonDetails(val id: String) : NavKey
@Serializable internal data object Changes : NavKey
@Serializable internal data object Search : NavKey
@Serializable internal data class Landmark(val index: Int) : NavKey
@Serializable internal data class Floor(val id: String) : NavKey
@Serializable internal data class RoomRoute(val lessonId: String?, val id: String = LEGACY_ROOM_ID) : NavKey
@Serializable internal data class Arrival(val lessonId: String?, val id: String = LEGACY_ROOM_ID) : NavKey

internal fun RoomRoute.isCurrent(schedule: Schedule?) =
    lessonId == null || schedule?.lessons?.find { it.id == lessonId }?.current?.room?.id == id

internal enum class Tab(val label: String, val icon: String) {
    Now("Сейчас", "Orbit"), Schedule("Расписание", "CalendarDays"), Campus("Кампус", "Map")
}

internal class Navigator(
    val stack: MutableList<NavKey>,
    private val model: SessionViewModel,
    val tab: MutableState<Tab>, val day: MutableState<Long>, val weekly: MutableState<Boolean>,
    val profile: MutableState<Boolean>, val room: MutableState<String?>, val fullscreen: MutableState<Boolean>,
) : PineActions {
    private fun open(key: NavKey) {
        room.value = null
        profile.value = false
        if (stack.lastOrNull() != key) stack.add(key)
    }

    override fun back() {
        when {
            room.value != null -> room.value = null
            profile.value -> profile.value = false
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
        }
    }

    fun select(target: Tab) {
        room.value = null
        profile.value = false
        fullscreen.value = false
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        tab.value = target
    }

    override fun session() { profile.value = true }
    override fun changes() = open(Changes)
    override fun schedule(day: LocalDate, week: Boolean) {
        this.day.value = day.toEpochDay()
        weekly.value = week
        select(Tab.Schedule)
    }

    override fun lesson(id: String) = open(LessonDetails(id))
    override fun campus(poi: Int) {
        if (stack.lastOrNull() == Search || poi != 0) open(Landmark(if (poi == 0) -1 else poi))
        else select(Tab.Campus)
    }

    override fun place(id: String, lessonId: String?) {
        val place = model.campus.places.find { it.id == id } ?: return
        when {
            place.kind == PlaceKind.Ground -> floor(id)
            place.kind == PlaceKind.City -> campus(id.removePrefix("city").toInt())
            place.routable -> open(RoomRoute(lessonId, id))
            else -> room.value = id
        }
    }
    override fun floor(id: String) = open(Floor(id))
    override fun search() = open(Search)
    override fun arrival(lessonId: String?, id: String) {
        // The schedule can change between the last composition and a message from WebView.
        val route = stack.lastOrNull() as? RoomRoute
        if (route != null) {
            if (route.id != id || route.lessonId != lessonId) return
            if (!route.isCurrent(model.week.value.schedule)) return
        }
        open(Arrival(lessonId, id))
    }
    override fun refresh() = model.refresh()
    override fun retrySave() = model.retrySave()
    override fun markAll() = model.mark(model.week.value.schedule?.lessons.orEmpty())
    override fun remember(recent: Recent) = model.record(recent)
    override fun immersive(on: Boolean) { fullscreen.value = on }
}
