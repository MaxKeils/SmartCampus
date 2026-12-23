package ru.smartcampus.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.smartcampus.domain.GROUP
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Schedule
import ru.smartcampus.domain.Slot
import ru.smartcampus.domain.monday
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** The current cache keeps room IDs only. Nested rooms are accepted only by the v1 importer. */
internal object WeekCodec {
    private const val VERSION = 3
    // Also used for the previous slot and for read markers, even for older transfers.
    private val oldRoomIds = mapOf(
        "А-204" to "1-404", "А-205" to "1-205", "А-217" to "1-217", "А-304" to "1-511",
        "А-312" to "1-512", "Б-114" to "1-414", "Б-310" to "1-513", "Б-314" to "1-514",
        "В-206" to "1-501", "В-221" to "1-421", "В-410" to "1-410",
    )

    fun migrateReadMarker(key: String): String {
        // Lesson.version() separates both room IDs from their respective dates and times with '/'.
        return key.split('/').joinToString("/") { oldRoomIds[it] ?: it }
    }

    @Serializable
    private data class Snapshot(
        val version: Int, val group: String, val start: String,
        val savedAt: String, val lessons: List<Entry>,
    )

    @Serializable
    private data class LegacySnapshot(val savedAt: Long, val lessons: List<Entry>)

    @Serializable
    private data class Entry(
        val id: String, val subject: String, val current: Period,
        val previous: Period? = null, val note: String? = null,
    )

    @Serializable
    private data class Period(
        val date: String, val from: String, val until: String,
        val placeId: String? = null, val room: LegacyRoom? = null,
    )

    @Serializable
    private data class LegacyRoom(
        val number: String, val building: String, val floor: Int, val routable: Boolean = false,
    )

    fun encode(schedule: Schedule): String {
        fun Slot.period() = Period(date.toString(), from, until, room.id)
        val entries = schedule.lessons.map {
            Entry(it.id, it.subject, it.current.period(), it.previous?.period(), it.note)
        }
        return Json.encodeToString(Snapshot(VERSION, GROUP, monday.toString(), schedule.savedAt.toString(), entries))
    }

    fun decode(raw: String, legacy: Boolean = false): Schedule? = try {
        val result = if (legacy) {
            val v1 = Json.decodeFromString<LegacySnapshot>(raw)
            val savedAt = Instant.ofEpochMilli(v1.savedAt).atOffset(ZoneOffset.ofHours(3)).toLocalDateTime()
            Schedule(savedAt, v1.lessons.map { it.lesson(1) })
        } else {
            val snapshot = Json.decodeFromString<Snapshot>(raw)
            require(snapshot.version in 2..VERSION && snapshot.start == monday.toString() && snapshot.group == GROUP)
            Schedule(LocalDateTime.parse(snapshot.savedAt), snapshot.lessons.map { it.lesson(snapshot.version) })
        }
        require(result.lessons.distinctBy { it.id }.size == result.lessons.size)
        result
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DateTimeException) {
        null
    }

    private fun Entry.lesson(version: Int): Lesson {
        require(id.isNotBlank() && subject.isNotBlank())
        // The released v1 demo had a separate routable Б-312 for this one lesson.
        val migrateTarget = version == 1 && id == "databases" && current.room == LegacyRoom("312", "Корпус Б", 3, true)
        val message = when {
            migrateTarget -> TRANSFER_NOTE
            version != 2 || id != "databases" -> note
            note == "Лекция перенесена в корпус №1. Тема и состав группы прежние." -> TRANSFER_NOTE
            note == "Пару перенесли из корпуса №1 в корпус А." -> MOVE_NOTE
            else -> note
        }
        return Lesson(id, subject, current.toSlot(version, migrateTarget), previous?.toSlot(version), message)
    }

    private fun Period.toSlot(version: Int, migrateTarget: Boolean = false): Slot {
        val day = LocalDate.parse(date)
        require(day in monday..monday.plusDays(6))
        require(from.length == 5 && until.length == 5 && LocalTime.parse(from) < LocalTime.parse(until))
        val sourceId = if (version == 1) {
            require(placeId == null && room != null && room.building.startsWith("Корпус "))
            require(room.number.firstOrNull()?.digitToIntOrNull() == room.floor)
            if (migrateTarget) "1-312" else room.building.removePrefix("Корпус ") + "-" + room.number
        } else {
            require(room == null && placeId != null)
            placeId
        }
        val id = if (version < VERSION) oldRoomIds[sourceId] ?: sourceId else sourceId
        return Slot(day, from, until, Directory.classroom(id))
    }
}
