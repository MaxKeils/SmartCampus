package ru.smartcampus.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.Lesson
import ru.smartcampus.domain.Sample
import ru.smartcampus.domain.Schedule
import ru.smartcampus.domain.ScheduleRepository
import ru.smartcampus.domain.WeekState
import ru.smartcampus.domain.version
import java.io.IOException

class LocalScheduleRepository internal constructor(
    private val store: DataStore<Preferences>,
    private val requests: DemoRequests,
) : ScheduleRepository {
    constructor(context: Context) : this(context.weekStore, DemoRequests())

    private val state = MutableStateFlow(WeekState())
    override val week = state.asStateFlow()
    private val lock = Mutex()
    private var generation = 0L

    override suspend fun restore() = lock.withLock {
        generation++
        state.value = try {
            val disk = store.data.first()
            val raw = disk[snapshotKey]
            val schedule = raw?.let { WeekCodec.decode(it) }
            WeekState(
                schedule = schedule,
                savedAt = schedule?.savedAt,
                stale = disk[staleKey] == true,
                corrupted = raw != null && schedule == null,
                seen = disk[seenKey].orEmpty().mapTo(mutableSetOf(), WeekCodec::migrateReadMarker),
            )
        } catch (_: IOException) {
            WeekState(corrupted = true)
        } catch (_: ClassCastException) {
            WeekState(corrupted = true)
        }
    }

    override suspend fun refresh(demo: Demo) {
        val request = lock.withLock {
            if (state.value.loading) return
            state.value = state.value.copy(loading = true, slow = false, error = null)
            ++generation
        }
        // Never hold a disk lock over the simulated network wait. A logout or seed invalidates this request.
        try {
            val failure = requests.request(Failure.Week, demo) {
                lock.withLock { if (request == generation) state.value = state.value.copy(slow = true) }
            }
            lock.withLock {
                if (request != generation) return
                val idle = state.value.copy(loading = false, slow = false)
                state.value = if (failure == null) {
                    save(idle.copy(stale = demo.sample == Sample.Old), DemoWeek.snapshot(demo), demo)
                } else {
                    idle.copy(error = failure, stale = idle.schedule != null)
                }
            }
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    if (request == generation && state.value.loading) {
                        state.value = state.value.copy(loading = false, slow = false)
                    }
                }
            }
        }
    }

    private suspend fun save(before: WeekState, fresh: Schedule, demo: Demo): WeekState {
        val updated = before.copy(schedule = fresh, corrupted = false)
        if (demo.failure == Failure.Write) return updated.copy(unsaved = true)
        return try {
            store.edit {
                it[snapshotKey] = WeekCodec.encode(fresh)
                it[staleKey] = updated.stale
                it[seenKey] = updated.seen
            }
            updated.copy(savedAt = fresh.savedAt, unsaved = false)
        } catch (_: IOException) {
            updated.copy(unsaved = true)
        }
    }

    override suspend fun retrySave(demo: Demo) = lock.withLock {
        val current = state.value
        val snapshot = current.schedule ?: return@withLock
        if (current.unsaved) state.value = save(current, snapshot, demo)
    }

    override suspend fun markRead(lessons: List<Lesson>) = lock.withLock {
        val current = state.value
        val visible = current.schedule?.lessons ?: return@withLock
        val versions = lessons.filter { it.previous != null && it in visible }.map { it.version() }
        if (current.seen.containsAll(versions)) return@withLock
        val seen = current.seen + versions
        state.value = current.copy(seen = seen)
        try {
            store.edit { it[seenKey] = seen }
        } catch (_: IOException) {
            // The next successful week write also persists the current read markers.
        }
        Unit
    }

    override suspend fun clearMemory() = lock.withLock {
        generation++
        state.value = WeekState()
    }

    override suspend fun seed(sample: Sample?, corrupted: Boolean, demo: Demo) = lock.withLock {
        generation++
        val snapshot = if (corrupted || sample == null) null else DemoWeek.snapshot(demo.copy(sample = sample))
        val seeded = WeekState(
            schedule = snapshot, savedAt = snapshot?.savedAt, stale = sample == Sample.Old, corrupted = corrupted,
        )
        state.value = try {
            store.edit {
                it.clear()
                if (corrupted) it[snapshotKey] = DAMAGED_SNAPSHOT
                if (snapshot != null) it[snapshotKey] = WeekCodec.encode(snapshot)
                it[staleKey] = seeded.stale
            }
            seeded
        } catch (_: IOException) {
            seeded.copy(unsaved = snapshot != null, savedAt = state.value.savedAt)
        }
    }
}
