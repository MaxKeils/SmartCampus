package ru.smartcampus.data

import androidx.datastore.preferences.core.emptyPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.PlaceKind
import ru.smartcampus.domain.Sample
import ru.smartcampus.domain.demoStart
import java.time.ZoneOffset

class WeekCodecTest {
    private val legacy = """
        {"savedAt":${demoStart.toInstant(ZoneOffset.ofHours(3)).toEpochMilli()},"lessons":[
          {"id":"databases","subject":"Базы данных","current":{
            "date":"2026-11-11","from":"12:20","until":"13:50",
            "room":{"number":"312","building":"Корпус Б","floor":3,"routable":true}
          },"previous":{"date":"2026-11-11","from":"10:30","until":"12:00",
             "room":{"number":"205","building":"Корпус А","floor":2}},
            "note":"Лекция перенесена в корпус Б. Тема и состав группы прежние."},
          {"id":"seminar","subject":"Семинар","current":{"date":"2026-11-13","from":"12:20","until":"13:50",
             "room":{"number":"312","building":"Корпус А","floor":3}}},
          {"id":"logic","subject":"Логика","current":{"date":"2026-11-11","from":"08:30","until":"10:00",
             "room":{"number":"114","building":"Корпус Б","floor":1}}}
        ]}
    """.trimIndent()

    @Test fun legacyUpgradeKeepsTimeAndMovesBothSlotsToTheCurrentCatalogue() {
        val migrated = importSnapshot(emptyPreferences(), legacy)
        val encoded = requireNotNull(migrated[snapshotKey])
        assertFalse(encoded.contains("Корпус Б"))
        val week = requireNotNull(WeekCodec.decode(encoded))
        assertEquals(demoStart, week.savedAt)
        assertEquals(listOf("1-312", "1-512", "1-414"), week.lessons.map { it.current.room.id })
        assertEquals("1-205", week.lessons.first().previous?.room?.id)
        assertEquals(TRANSFER_NOTE, week.lessons.first().note)
        assertTrue(migrated[staleKey] == true)
        assertSame(migrated, importSnapshot(migrated, "malformed"))
        assertNull(WeekCodec.decode(legacy.replace("databases", "other"), legacy = true))
        assertNull(WeekCodec.decode(legacy.replace("\"floor\":1", "\"floor\":4"), legacy = true))
    }

    @Test fun rejectsUnknownSchemasWrongAddressesDatesIdsAndIntervals() {
        val raw = WeekCodec.encode(DemoWeek.snapshot(Demo()))
        for (bad in listOf(
            "{}",
            raw.dropLast(1),
            raw.replace("\"version\":3", "\"version\":4"),
            raw.replace("2026-11-11", "2026-11-18"),
            raw.replace("1-312", "Б-312"),
            raw.replace("1-312", "А-312"),
            raw.replace("databases", "logic"),
            raw.replace("13:50", "12:19"),
            raw.replace("08:30", "88:30"),
        )) assertNull(WeekCodec.decode(bad))
        assertEquals(DAMAGED_SNAPSHOT, importSnapshot(emptyPreferences(), "invalid")[snapshotKey])
    }

    @Test fun secondTransferFromV2HasADistinctDestinationAndAnUpToDateNote() {
        val moved = DemoWeek.snapshot(Demo(sample = Sample.Move))
        val old = WeekCodec.encode(moved)
            .replace("\"version\":3", "\"version\":2")
            .replace("1-512", "А-312")
            .replace(MOVE_NOTE, "Пару перенесли из корпуса №1 в корпус А.")
        assertEquals(moved, WeekCodec.decode(old))
        val lesson = moved.lessons.first { it.id == "databases" }
        assertEquals("1-312", lesson.previous?.room?.id)
        assertEquals("1-512", lesson.current.room.id)
    }

    @Test fun everySampleRoundTripsIncludingEmptyAndShiftedVersions() {
        Sample.entries.forEach { sample ->
            val week = DemoWeek.snapshot(Demo(sample = sample))
            assertEquals(week, WeekCodec.decode(WeekCodec.encode(week)))
            for (lesson in week.lessons) {
                for (slot in listOfNotNull(lesson.current, lesson.previous)) {
                    val room = slot.room
                    assertEquals(PlaceKind.Room, room.kind)
                    assertEquals("1", room.building)
                    assertTrue(room.routable)
                    assertEquals(room.floor, room.id.substringAfter('-').first().digitToInt())
                    assertTrue(room.id.substringAfter('-') in BuildConfig.CAMPUS_ROOMS.split(','))
                    assertEquals(room.id.replace('-', '‑'), room.name)
                    assertEquals(listOf(room), Directory.search(room.name, "1"))
                }
                if (lesson.previous != null) assertFalse(lesson.previous?.room == lesson.current.room)
            }
        }
        val week = DemoWeek.snapshot(Demo())
        assertEquals(12, week.lessons.map { it.id }.distinct().size)
        assertEquals(4, week.lessons.count { it.previous != null })
        assertEquals(listOf("08:30", "10:10", "12:20", "14:00", "15:40"), week.on(demoStart.toLocalDate()).map { it.current.from })
        assertTrue(week.lessons.any { it.subject.length > 70 })
    }
}
