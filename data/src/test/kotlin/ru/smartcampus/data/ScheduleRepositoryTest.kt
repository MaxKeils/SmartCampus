package ru.smartcampus.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.GROUP
import ru.smartcampus.domain.Problem
import ru.smartcampus.domain.Sample
import ru.smartcampus.domain.Speed
import ru.smartcampus.domain.WeekState
import ru.smartcampus.domain.demoStart
import ru.smartcampus.domain.moment
import ru.smartcampus.domain.version

class ScheduleRepositoryTest {
    private val disk = MemoryPreferences()
    private val repo = LocalScheduleRepository(disk, immediate)
    private val offline = Demo(offline = true)

    @Test fun missingBrokenAndEmptyAreDifferentAndCorruptionCanBeRepaired() = runBlocking {
        repo.restore()
        assertEquals(WeekState(), repo.week.value)
        repo.seed(null, true, offline)
        repo.restore()
        repo.refresh(offline)
        assertTrue(repo.week.value.corrupted)
        assertNull(repo.week.value.schedule)
        assertEquals(Problem.Offline, repo.week.value.error)
        repo.refresh(Demo(sample = Sample.Empty))
        repo.restore()
        assertFalse(repo.week.value.corrupted)
        assertTrue(repo.week.value.schedule?.lessons?.isEmpty() == true)
    }

    @Test fun damagedImportIsReplacedByNormalWeekAndSurvivesOfflineRestart() = runBlocking {
        disk.data.value = importSnapshot(disk.data.value, "not a valid legacy snapshot")
        repo.restore()
        assertTrue(repo.week.value.corrupted)
        repo.refresh(Demo(failure = Failure.Week))
        assertTrue(repo.week.value.corrupted)
        repo.refresh(Demo())
        assertFalse(repo.week.value.corrupted)
        val reopened = LocalScheduleRepository(disk, immediate)
        reopened.restore()
        reopened.refresh(offline)
        assertFalse(reopened.week.value.corrupted)
        val schedule = requireNotNull(reopened.week.value.schedule)
        assertEquals(12, schedule.lessons.size)
        assertEquals("1-312", schedule.moment(demoStart).item?.current?.room?.id)
    }

    @Test fun oldCacheThenRefreshReplacesPlaceAndCountdownTogether() = runBlocking {
        val at = demoStart.withHour(11).withMinute(45)
        repo.seed(Sample.Old, false, offline)
        repo.restore()
        repo.refresh(offline)
        val old = requireNotNull(repo.week.value.schedule)
        assertEquals(2, old.moment(at.withHour(10)).conflict.size)
        assertEquals("1-205", old.moment(at).item?.current?.room?.id)
        assertEquals(15, old.moment(at).minutes)
        repo.refresh(Demo(now = at))
        val fresh = requireNotNull(repo.week.value.schedule)
        assertEquals("1-312", fresh.moment(at).item?.current?.room?.id)
        assertEquals(35, fresh.moment(at).minutes)
        assertFalse(repo.week.value.stale)
        assertNull(repo.week.value.error)
    }

    @Test fun v2SnapshotAndReadMarkersRestoreOfflineEvenWhenDiskIsReadOnly() = runBlocking {
        val snapshot = """
            {"version":2,"group":"$GROUP","start":"2026-11-09","savedAt":"$demoStart","lessons":[
             {"id":"databases","subject":"Базы данных",
              "current":{"date":"2026-11-11","from":"12:20","until":"13:50","placeId":"1-312"},
              "previous":{"date":"2026-11-11","from":"10:30","until":"12:00","placeId":"А-205"},
              "note":"Лекция перенесена в корпус №1. Тема и состав группы прежние."},
             {"id":"design","subject":"Проектирование пользовательских интерфейсов",
              "current":{"date":"2026-11-09","from":"12:20","until":"13:50","placeId":"Б-310"},
              "previous":{"date":"2026-11-09","from":"10:10","until":"11:40","placeId":"Б-314"},
              "note":"Сохранённое примечание"}
            ]}
        """.trimIndent()
        val read = "design/2026-11-09/12:20/13:50/Б-310/2026-11-09/10:10/11:40/Б-314"
        disk.data.value = mutablePreferencesOf(snapshotKey to snapshot, staleKey to true, seenKey to setOf(read))
        disk.writable = false
        repo.restore()
        repo.refresh(offline)
        val restored = repo.week.value
        assertFalse(restored.corrupted)
        assertTrue(restored.stale)
        assertEquals(demoStart, restored.savedAt)
        val (databases, design) = requireNotNull(restored.schedule).lessons
        val fresh = DemoWeek.snapshot(Demo())
        assertEquals(fresh.lessons.first { it.id == "databases" }, databases)
        assertEquals(fresh.lessons.first { it.id == "design" }.copy(note = "Сохранённое примечание"), design)
        assertEquals(setOf(design.version()), restored.seen)
        disk.writable = true
        repo.refresh(Demo())
        repo.restore()
        assertEquals(setOf(design.version()), repo.week.value.seen)
        assertEquals(WeekCodec.encode(fresh), disk.data.value[snapshotKey])
    }

    @Test fun failedSaveLeavesOldCopyUntilLocalRetryEvenWhenOffline() = runBlocking {
        val delays = mutableListOf<Long>()
        val active = LocalScheduleRepository(disk, DemoRequests { delays += it })
        active.seed(Sample.Old, false, offline)
        val old = active.week.value
        disk.writable = false
        active.refresh(Demo())
        assertTrue(active.week.value.unsaved)
        assertEquals(old.savedAt, active.week.value.savedAt)
        assertEquals(demoStart, active.week.value.schedule?.savedAt)
        repo.restore()
        assertEquals(old, repo.week.value)
        disk.writable = true
        active.retrySave(offline)
        assertEquals(listOf(1_140L), delays)
        assertFalse(active.week.value.unsaved)
        repo.restore()
        assertEquals(active.week.value, repo.week.value)
    }

    @Test fun onlyOneRefreshCanRunAndLateResponsesCannotRestoreLoggedOutData() = runBlocking {
        val released = CompletableDeferred<Unit>()
        var count = 0
        val active = LocalScheduleRepository(disk, DemoRequests { count++; released.await() })
        val job = launch(start = CoroutineStart.UNDISPATCHED) { active.refresh(Demo()) }
        assertTrue(active.week.value.loading)
        active.refresh(offline)
        assertEquals(1, count)
        assertTrue(active.week.value.loading)
        active.clearMemory()
        released.complete(Unit)
        job.join()
        assertEquals(WeekState(), active.week.value)
        repo.restore()
        assertNull(repo.week.value.schedule)
    }

    @Test fun cancellationAlwaysClearsBusyAndAllowsNextRequest() = runBlocking {
        val released = CompletableDeferred<Unit>()
        val active = LocalScheduleRepository(disk, DemoRequests { released.await() })
        val job = launch(start = CoroutineStart.UNDISPATCHED) { active.refresh(Demo()) }
        job.cancelAndJoin()
        assertFalse(active.week.value.loading)
        released.complete(Unit)
        active.refresh(Demo())
        assertEquals(demoStart, active.week.value.savedAt)
    }

    @Test fun timeoutPreservesVisibleCopyAndReportsSlowAfterThreeSeconds() = runBlocking {
        val waits = mutableListOf<Long>()
        lateinit var active: LocalScheduleRepository
        active = LocalScheduleRepository(disk, DemoRequests { delay ->
            assertEquals(waits.isNotEmpty(), active.week.value.slow)
            waits += delay
        })
        active.seed(Sample.Fresh, false, offline)
        val visible = active.week.value.schedule
        active.refresh(Demo(speed = Speed.Timeout))
        assertEquals(listOf(3_000L, 7_000L), waits)
        assertEquals(Problem.Timeout, active.week.value.error)
        assertEquals(visible, active.week.value.schedule)
        assertFalse(active.week.value.slow)
        assertFalse(active.week.value.loading)
    }

    @Test fun offlineReadMarkersPersistButDoNotHideNewTransfers() = runBlocking {
        repo.refresh(Demo())
        repo.refresh(offline)
        val schedule = requireNotNull(repo.week.value.schedule)
        repo.markRead(schedule.lessons)
        repo.restore()
        val seen = repo.week.value.seen
        assertEquals(4, seen.size)
        repo.refresh(Demo(sample = Sample.Move, failure = Failure.Write))
        val current = requireNotNull(repo.week.value.schedule).lessons.first { it.id == "databases" }
        assertNotEquals(current.current.room, schedule.lessons.first { it.id == "databases" }.current.room)
        assertFalse(current.version() in seen)
        assertTrue(repo.week.value.unsaved)
        repo.clearMemory()
        repo.markRead(listOf(current))
        assertTrue(repo.week.value.seen.isEmpty())
    }
}
