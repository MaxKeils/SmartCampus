package ru.smartcampus.data

import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Sample
import ru.smartcampus.domain.Schedule
import ru.smartcampus.domain.Slot
import ru.smartcampus.domain.monday

internal const val TRANSFER_NOTE = "Изменились время и аудитория. Тема и состав группы прежние."
internal const val MOVE_NOTE = "Лекция пройдёт в другой аудитории. Время начала прежнее."

object DemoWeek {
    private fun slot(day: Int, from: String, until: String, room: String) =
        Slot(monday.withDayOfMonth(day), from, until, Directory.classroom(room))

    private val lessons = listOf(
        Lesson("logic", "Логика", slot(11, "08:30", "10:00", "1-414")),
        Lesson("methods", "Методы анализа и проектирования информационных систем", slot(11, "10:10", "11:40", "1-217")),
        Lesson("databases", "Базы данных", slot(11, "12:20", "13:50", "1-312"),
            slot(11, "10:30", "12:00", "1-205"), TRANSFER_NOTE),
        Lesson("networks", "Компьютерные сети", slot(11, "14:00", "15:30", "1-404")),
        Lesson("ethics", "Цифровая этика", slot(11, "15:40", "17:10", "1-501")),
        Lesson("math", "Дискретная математика", slot(9, "10:10", "11:40", "1-511")),
        Lesson("design", "Проектирование пользовательских интерфейсов", slot(9, "12:20", "13:50", "1-513"),
            slot(9, "10:10", "11:40", "1-514"), "Практика начнётся позже. Перед занятием откройте ноябрьский макет и подготовьте два примера экранов для разбора."),
        Lesson("english", "Английский", slot(10, "12:20", "13:50", "1-421")),
        Lesson("practice", "Проектный практикум", slot(12, "10:30", "12:00", "1-217")),
        Lesson("quality", "Управление качеством и рисками в проектах разработки программного обеспечения", slot(12, "14:00", "15:30", "1-410"),
            slot(12, "14:00", "15:30", "1-511"), "Изменилась только аудитория"),
        Lesson("systems", "Архитектура распределённых приложений и интеграция университетских сервисов", slot(13, "10:10", "11:40", "1-514"),
            slot(12, "15:40", "17:10", "1-501"), "Занятие перенесено на пятницу. Для практики подготовьте схему обмена данными и краткое описание обработки ошибок источника."),
        Lesson("seminar", "Семинар", slot(13, "12:20", "13:50", "1-512")),
    )

    fun snapshot(demo: Demo): Schedule {
        val entries = when (demo.sample) {
            Sample.Fresh -> lessons
            Sample.Empty -> emptyList()
            Sample.Plain -> lessons.map { it.copy(previous = null, note = null) }
            Sample.Missing -> lessons.filterNot { it.id == "databases" }
            Sample.Old -> lessons.map { lesson ->
                if (lesson.id == "databases") lesson.copy(
                    current = requireNotNull(lesson.previous), previous = null, note = null,
                ) else lesson
            }
            Sample.Move -> lessons.map { lesson ->
                if (lesson.id == "databases") lesson.copy(
                    previous = lesson.current,
                    current = lesson.current.copy(room = Directory.classroom("1-512")),
                    note = MOVE_NOTE,
                ) else lesson
            }
        }
        val stamp = if (demo.sample == Sample.Old) {
            maxOf(monday.atStartOfDay(), demo.now.toLocalDate().minusDays(1).atTime(18, 40))
        } else demo.now
        return Schedule(stamp, entries)
    }
}
