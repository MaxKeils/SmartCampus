package ru.smartcampus.domain

import java.time.LocalDate
import java.time.LocalDateTime

val monday: LocalDate = LocalDate.of(2026, 11, 9)
val demoStart: LocalDateTime = monday.plusDays(2).atTime(12, 2)
const val GROUP = "ИВТб‑4303"

enum class PlaceKind { Room, Ground, City }
data class Place(
    val id: String, val name: String, val building: String, val floor: Int,
    val kind: PlaceKind = PlaceKind.Room, val routable: Boolean = false,
)
data class Slot(val date: LocalDate, val from: String, val until: String, val room: Place) {
    val time get() = "с $from до $until"
}
data class Lesson(
    val id: String, val subject: String, val current: Slot,
    val previous: Slot? = null, val note: String? = null,
)
data class Schedule(val savedAt: LocalDateTime, val lessons: List<Lesson>) {
    fun on(date: LocalDate) = lessons.filter { it.current.date == date }.sortedBy { it.current.from }
    fun week() = (0L..6L).associate { monday.plusDays(it).let { d -> d to on(d) } }
}
data class Moment(
    val item: Lesson? = null, val minutes: Int = 0, val ongoing: Boolean = false,
    val conflict: List<Lesson> = emptyList(), val following: List<Lesson> = emptyList(),
) {
    val soon get() = !ongoing && minutes in 1..5
}
enum class Failure { None, Read, Login, Session, Week, Write, Search, Path, Art, Floor, Logout }
enum class Speed { Fast, Normal, Slow, Timeout }
enum class Sample { Fresh, Empty, Plain, Old, Move, Missing }
enum class Theme { System, Light, Night }
enum class Problem { Offline, Timeout, Failed, Invalid, Save }
data class Demo(
    val now: LocalDateTime = demoStart, val offline: Boolean = false,
    val failure: Failure = Failure.None, val speed: Speed = Speed.Normal, val sample: Sample = Sample.Fresh,
)
data class WeekState(
    val schedule: Schedule? = null, val savedAt: LocalDateTime? = null,
    val loading: Boolean = false, val slow: Boolean = false, val unsaved: Boolean = false,
    val stale: Boolean = false, val corrupted: Boolean = false, val error: Problem? = null,
    val seen: Set<String> = emptySet(),
)
data class Recent(val query: String, val filter: String)
data class Preferences(val signedIn: Boolean = false, val theme: Theme = Theme.System, val recent: List<Recent> = emptyList())
