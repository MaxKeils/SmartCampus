package ru.smartcampus

import org.junit.Assert.*
import org.junit.Test
import ru.smartcampus.domain.*
import ru.smartcampus.ui.*

class PineUiTest {
    private val room = Place("1-312", "1‑312", "1", 3, routable = true)
    private val previous = Place("1-205", "1‑205", "1", 2, routable = true)
    private val day = demoStart.toLocalDate()
    private val slot = Slot(day, "12:20", "13:50", room)
    private val lesson = Lesson("databases", "Базы данных", slot, Slot(day, "10:30", "12:00", previous))
    private val schedule = Schedule(demoStart, listOf(lesson))

    @Test fun weekStatusFollowsTheSharedClock() {
        fun status(minutes: Long) = schedule.moment(demoStart.plusMinutes(minutes)).statusLabel()
        assertEquals("Через 18 минут", status(0))
        assertEquals("Через 6 минут", status(12))
        assertEquals("Пора выходить", status(13))
        assertEquals("Идёт пара", status(18))
        assertEquals("", status(108))
        assertEquals("11 ноя, 12:02", demoStart.stampLabel())
    }

    @Test fun transferTextDistinguishesDayRoomAndTime() {
        assertEquals("Перенос с 10:30 из 1‑205", lesson.transferLabel())
        assertEquals("Было в 1‑205", lesson.copy(previous = slot.copy(room = previous)).transferLabel())
        assertEquals("Перенос с 10 ноября", lesson.copy(previous = slot.copy(date = day.minusDays(1))).transferLabel())
        assertEquals("Корпус №1, 3-й этаж", room.addressLabel())
        assertEquals("Корпус №1, 2-й этаж", previous.addressLabel())
    }

    @Test fun aSecondRelocationAppearsAsNewInTheBell() {
        val confirmed = WeekState(schedule = schedule, seen = setOf(lesson.version()))
        val state = PineState(Demo(), confirmed, Preferences(), Moment(), day, true, false, listOf(room, previous))
        assertTrue(state.unread.isEmpty())
        val moved = lesson.copy(current = slot.copy(room = previous), previous = slot)
        val changed = state.copy(week = confirmed.copy(schedule = schedule.copy(lessons = listOf(moved))))
        assertEquals(listOf(moved), changed.unread)
    }

    @Test fun noUniqueStatusForOverlappingLessons() {
        val clash = schedule.copy(lessons = listOf(lesson, lesson.copy(id = "second")))
        assertEquals("", clash.moment(demoStart.plusMinutes(20)).statusLabel())
        assertEquals(listOf("1 пара", "2 пары", "5 пар", "11 пар", "21 пара"), listOf(1, 2, 5, 11, 21).map { it.countLabel() })
    }
}
