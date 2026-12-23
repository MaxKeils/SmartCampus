package ru.smartcampus.ui

import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Moment
import ru.smartcampus.domain.Place
import ru.smartcampus.domain.monday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val russian = Locale.forLanguageTag("ru")
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", russian)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", russian)

fun LocalDate.weekday(): String = dayOfWeek.getDisplayName(TextStyle.FULL, russian)
    .replaceFirstChar { it.titlecase(russian) }

fun LocalDate.monthName(): String = month.getDisplayName(TextStyle.FULL_STANDALONE, russian)
    .replaceFirstChar { it.titlecase(russian) }

fun LocalDate.shortDate(): String = format(dayFormat)
fun LocalDate.dayName(): String = "${weekday()}, ${shortDate()}"
fun LocalDateTime.clockLabel(): String = format(timeFormat)
fun LocalDate.stampDate(): String = "$dayOfMonth ${monthName().lowercase(russian).take(3)}"
fun LocalDateTime.stampLabel(): String = "${toLocalDate().stampDate()}, ${clockLabel()}"

val weekLabel = "с ${monday.dayOfMonth} по ${monday.plusDays(6).shortDate()}"

fun Place.floorLabel() = "$floor-й этаж"
fun Place.addressLabel(): String =
    "Корпус ${if (building.toIntOrNull() == null) building else "№$building"}, ${floorLabel()}"

private fun Int.plural(one: String, few: String, many: String): String = when {
    this % 100 in 11..14 -> many
    this % 10 == 1 -> one
    this % 10 in 2..4 -> few
    else -> many
}

fun Int.countLabel(): String = if (this == 0) "Нет пар" else "$this ${plural("пара", "пары", "пар")}"
fun Int.minuteWord(): String = plural("минута", "минуты", "минут")
fun Int.minutesLabel(): String = "$this ${minuteWord()}"

fun Moment.statusLabel(): String = when {
    item == null || conflict.isNotEmpty() -> ""
    soon -> "Пора выходить"
    ongoing -> "Идёт пара"
    else -> "Через ${minutes.minutesLabel()}"
}

fun Lesson.transferLabel(): String {
    val before = previous ?: return ""
    return when {
        before.date != current.date -> "Перенос с ${before.date.shortDate()}"
        before.from == current.from && before.until == current.until -> "Было в ${before.room.name}"
        else -> "Перенос с ${before.from} из ${before.room.name}"
    }
}

