package ru.smartcampus

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import ru.smartcampus.domain.*
import ru.smartcampus.feature.campus.matchesArrival
import ru.smartcampus.feature.campus.routeTitle
import ru.smartcampus.navigation.Arrival
import ru.smartcampus.navigation.RoomRoute
import ru.smartcampus.navigation.isCurrent

class RoomRouteTest {
    private val rooms = listOf("231", "332", "416Б", "534").map { number ->
        Place("1-$number", "1‑$number", "1", number.first().digitToInt(), routable = true)
    }

    @Test fun routeAndArrivalRestoreTheRoomWithOrWithoutALesson() {
        for (room in rooms) for (lessonId in listOf(null, "seminar")) {
            val route = RoomRoute(lessonId, room.id)
            val arrival = Arrival(lessonId, room.id)
            val routeJson = Json.encodeToString(RoomRoute.serializer(), route)
            val arrivalJson = Json.encodeToString(Arrival.serializer(), arrival)
            assertEquals(route, Json.decodeFromString(RoomRoute.serializer(), routeJson))
            assertEquals(arrival, Json.decodeFromString(Arrival.serializer(), arrivalJson))
            assertEquals("Маршрут в ${room.name}", room.routeTitle)
        }
        val legacy = """{"lessonId":"databases"}"""
        assertEquals("1-312", Json.decodeFromString(RoomRoute.serializer(), legacy).id)
        assertEquals("1-312", Json.decodeFromString(Arrival.serializer(), legacy).id)
    }

    @Test fun onlyTheFinalStepAtTheCorrectRoomAndFloorCanFinish() {
        for ((step, room) in rooms.withIndex()) {
            assertTrue(room.matchesArrival(room.id, room.floor, step, step))
            assertFalse(room.matchesArrival("1-312", room.floor, step, step))
            assertFalse(room.matchesArrival(room.id, room.floor - 1, step, step))
            assertFalse(room.matchesArrival(room.id, room.floor, step, step + 1))
            assertFalse(room.matchesArrival(room.id, room.floor, -1, -1))
            assertFalse(room.matchesArrival(room.id, room.floor, null, null))
        }
    }

    @Test fun aMovedOrRemovedLessonInvalidatesItsRouteButNotASearch() {
        val slot = Slot(monday, "12:20", "13:50", rooms.first())
        val lesson = Lesson("seminar", "Семинар", slot)
        val route = RoomRoute(lesson.id, slot.room.id)
        val moved = lesson.copy(current = slot.copy(room = rooms.last()))
        assertTrue(route.isCurrent(Schedule(demoStart, listOf(lesson))))
        assertFalse(route.isCurrent(Schedule(demoStart, listOf(moved))))
        assertFalse(route.isCurrent(Schedule(demoStart, emptyList())))
        assertFalse(route.isCurrent(null))
        assertTrue(RoomRoute(null, slot.room.id).isCurrent(null))
    }
}
