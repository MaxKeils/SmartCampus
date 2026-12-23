package ru.smartcampus.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Half-open intervals avoid two active lessons at a shared boundary. */
fun Schedule.moment(now: LocalDateTime): Moment {
    val time = now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
    val remaining = on(now.toLocalDate()).filter { LocalTime.parse(it.current.until) > time }
    val first = remaining.firstOrNull() ?: return Moment()
    val active = remaining.takeWhile { LocalTime.parse(it.current.from) <= time }
    if (active.size > 1) return Moment(conflict = active, following = remaining.drop(active.size).take(2))

    val ongoing = active.isNotEmpty()
    val boundary = if (ongoing) first.current.until else first.current.from
    return Moment(
        item = first,
        minutes = time.until(LocalTime.parse(boundary), ChronoUnit.MINUTES).toInt(),
        ongoing = ongoing,
        following = remaining.drop(1).take(2),
    )
}

/** Reading an earlier transfer must not dismiss another change of the same class. */
fun Lesson.version(): String {
    fun Slot.key() = "$date/$from/$until/${room.id}"
    return "$id/${current.key()}/${previous?.key().orEmpty()}"
}

fun Schedule.changes(today: LocalDate): List<Lesson> = lessons
    .filter { it.previous != null }
    .sortedWith(compareBy({ it.current.date < today }, { it.current.date }, { it.current.from }))

fun List<Lesson>.unread(seen: Set<String>): List<Lesson> =
    filter { it.previous != null && it.version() !in seen }

fun validCredentials(login: String, password: String) = login.trim() == "stud" && password == "stud"
