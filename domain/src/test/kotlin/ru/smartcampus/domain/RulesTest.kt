package ru.smartcampus.domain

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val place = Place("1-312", "1‑312", "1", 3, routable = true)
    private val day = demoStart.toLocalDate()
    private val first = Lesson("a", "Базы данных", Slot(day, "12:20", "13:50", place))
    private val second = Lesson("b", "Сети", Slot(day, "14:00", "15:30", place))
    private val week = Schedule(demoStart, listOf(second, first))

    private fun moment(time: String) = week.moment(day.atTime(LocalTime.parse(time)))

    @Test fun weekIncludesEmptyWeekendAndSortsLessonsByTime() {
        assertEquals((9..15).toList(), week.week().keys.map { it.dayOfMonth })
        assertEquals(listOf(first, second), week.on(day))
        assertTrue(week.week().getValue(monday.plusDays(5)).isEmpty())
        assertNull(week.moment(monday.atTime(12, 0)).item)
    }

    @Test fun clockBoundariesAndNearestLessonAreConsistent() {
        assertEquals(18, moment("12:02").minutes)
        assertFalse(moment("12:14").soon)
        assertTrue(moment("12:15").soon)
        assertTrue(moment("12:19:59").soon)
        assertTrue(moment("12:20").ongoing)
        assertFalse(moment("12:20").soon)
        assertEquals(75, moment("12:35").minutes)
        assertEquals(listOf(second), moment("13:49").following)
        assertEquals(second, moment("13:50").item)
        assertFalse(moment("13:50").ongoing)
        assertEquals(10, moment("13:50").minutes)
        assertNull(moment("15:30").item)
    }

    @Test fun overlapProducesAConflictInsteadOfChoosingOneDestination() {
        val concurrent = second.copy(current = second.current.copy(from = "12:40"))
        val current = week.copy(lessons = listOf(concurrent, first)).moment(day.atTime(13, 0))
        assertEquals(listOf(first, concurrent), current.conflict)
        assertNull(current.item)
        assertFalse(current.soon)
    }

    @Test fun changingEitherSlotMakesAReadTransferNewAgain() {
        val moved = second.copy(previous = first.current)
        assertNotEquals(moved.version(), moved.copy(previous = first.current.copy(from = "12:30")).version())
        assertNotEquals(moved.version(), moved.copy(current = second.current.copy(from = "14:05")).version())
        assertEquals(moved.version(), moved.copy(note = "Новая пометка").version())
    }

    @Test fun changesPrioritizeTodayAndUpcomingBeforeOlderTransfers() {
        val today = second.copy(previous = first.current)
        val tomorrow = today.copy(id = "c", current = second.current.copy(date = day.plusDays(1)))
        val earlier = today.copy(id = "d", current = second.current.copy(date = day.minusDays(1)))
        val changes = week.copy(lessons = listOf(earlier, tomorrow, first, today)).changes(day)
        assertEquals(listOf(today, tomorrow, earlier), changes)
        assertEquals(listOf(tomorrow, earlier), changes.unread(setOf(today.version())))
    }

    @Test fun searchHistoryDeduplicatesWithinFilterOnly() {
        var history = listOf<Recent>()
        for (id in listOf("414", "1-312", "217", "1-312", "205", "1‑312", "")) {
            history = history.withSelection(Recent(id, ""))
        }
        assertEquals(listOf("1‑312", "205", "217", "414"), history.map { it.query })
        assertEquals(listOf("1", "", "", ""), history.withSelection(Recent("1-312", "1")).map { it.filter })
    }

    @Test fun credentialsMatchPrototypeAndPasswordIsNotTrimmed() {
        assertTrue(validCredentials(" stud ", "stud"))
        assertFalse(validCredentials("stud", "stud "))
        assertFalse(validCredentials("other", "stud"))
    }
}
