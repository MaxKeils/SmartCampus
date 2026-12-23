package ru.smartcampus.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.PlaceKind
import ru.smartcampus.domain.Problem
import ru.smartcampus.domain.Recent
import ru.smartcampus.domain.Theme

class SessionCampusTest {
    private val disk = MemoryPreferences()
    private val session = LocalSessionRepository(disk, immediate)
    private val campus = LocalCampusRepository(immediate)
    private val offline = Demo(offline = true)

    @Test fun cancellationDuringLoginCommitCannotLeaveMemorySignedOut() = runBlocking {
        val committed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        disk.afterCommit = { committed.complete(Unit); release.await() }
        val login = launch { session.login("stud", "stud", Demo()) }
        committed.await()
        login.cancel()
        release.complete(Unit)
        login.join()
        val restarted = LocalSessionRepository(disk, immediate)
        assertNull(restarted.restore(offline))
        assertTrue(restarted.preferences.value.signedIn)
        assertEquals(restarted.preferences.value, session.preferences.value)
    }

    @Test fun oldSessionKeyRestoresAfterUpgradeAndErrorsAreExplicit() = runBlocking {
        val legacy = MemoryPreferences(mutablePreferencesOf(booleanPreferencesKey("signed_in") to true))
        val upgraded = LocalSessionRepository(legacy, immediate)
        assertEquals(Problem.Failed, upgraded.restore(Demo(failure = Failure.Read)))
        assertFalse(upgraded.preferences.value.signedIn)
        assertNull(upgraded.restore(offline))
        assertTrue(upgraded.preferences.value.signedIn)
    }

    @Test fun failedSessionWriteDoesNotCreateADurableLogin() = runBlocking {
        assertEquals(Problem.Invalid, session.login("stud", "wrong", Demo()))
        assertEquals(Problem.Offline, session.login("stud", "stud", offline))
        disk.writable = false
        assertEquals(Problem.Save, session.login("stud", "stud", Demo()))
        assertFalse(session.preferences.value.signedIn)
        disk.writable = true
        assertNull(session.login("stud", "stud", Demo()))
        assertTrue(session.preferences.value.signedIn)
        assertFalse(disk.data.value.toString().contains("stud"))
    }

    @Test fun temporarySessionCannotPersistLoginOrSearchHistory() = runBlocking {
        assertEquals(Problem.Save, session.login("stud", "stud", Demo(failure = Failure.Session)))
        session.remember(Recent("312", ""))
        assertEquals(1, session.preferences.value.recent.size)
        session.restore(Demo())
        assertFalse(session.preferences.value.signedIn)
        assertTrue(session.preferences.value.recent.isEmpty())
    }

    @Test fun explicitLoginRepairsAnUnreadableSession() = runBlocking {
        disk.data.value = mutablePreferencesOf(booleanPreferencesKey("unreadable") to true)
        assertEquals(Problem.Failed, session.restore(Demo()))
        assertNull(session.login("stud", "stud", Demo()))
        assertNull(session.restore(offline))
        assertTrue(session.preferences.value.signedIn)
    }

    @Test fun selectionsPersistUntilSuccessfulLogoutAndThemeSurvives() = runBlocking {
        session.login("stud", "stud", Demo())
        session.setTheme(Theme.Night)
        listOf("414", "312", "404", "205", "217", "404", "312", "999", "").forEach {
            session.remember(Recent(it, ""))
        }
        session.restore(offline)
        assertEquals(listOf("312", "404", "217", "205"), session.preferences.value.recent.map { it.query })
        session.remember(Recent("312", "1"))
        assertEquals(Recent("312", "1"), session.preferences.value.recent.first())
        val profile = session.preferences.value
        assertEquals(Problem.Failed, session.logout(Demo(failure = Failure.Logout)))
        assertEquals(profile, session.preferences.value)
        assertNull(session.logout(offline))
        session.restore(Demo())
        assertTrue(session.preferences.value.recent.isEmpty())
        assertFalse(session.preferences.value.signedIn)
        assertEquals(Theme.Night, session.preferences.value.theme)
    }

    @Test fun restoredHistoryOmitsRemovedBuildingsAndDuplicates() = runBlocking {
        val history = """
            [{"query":"1‑312","filter":""},{"query":"А-312","filter":""},
             {"query":"1-312","filter":""},{"query":"206","filter":"В"}]
        """.trimIndent()
        disk.data.value = mutablePreferencesOf(
            booleanPreferencesKey("signed_in") to true,
            stringPreferencesKey("recent") to history,
        )
        assertNull(session.restore(offline))
        session.remember(Recent("Б-114", ""))
        assertEquals(listOf(Recent("1‑312", "")), session.preferences.value.recent)
    }

    @Test fun onlineOfflineSearchAndFiltersShareOneCatalogue() = runBlocking {
        suspend fun ids(query: String, filter: String = "") =
            campus.search(query, filter, offline).first.map { it.id }
        assertEquals(campus.places.size, campus.places.map { it.id }.distinct().size)
        for (id in listOf("1-231", "1-232", "1-312", "1-438", "1-534")) {
            assertTrue(id in ids(id, "1"))
            assertTrue(campus.places.single { it.id == id }.routable)
        }
        assertEquals(listOf("1-312"), ids("312"))
        assertTrue(ids("312", "А").isEmpty())
        assertTrue(ids("B‑206").isEmpty())
        assertTrue(ids("b-114").isEmpty())
        assertEquals(listOf("1-312"), ids("Ауд. №1‑312"))
        assertEquals(listOf("1-416Б"), ids("1-416B"))
        for (number in listOf("100А", "106", "128")) {
            val id = number.take(3)
            assertEquals(listOf(id), ids(number))
            assertEquals(listOf(id), ids("1-$number"))
            assertEquals(listOf(id), ids("Ауд. №1‑$number", "1"))
            val place = campus.places.single { it.id == id }
            assertEquals(PlaceKind.Ground, place.kind)
            assertEquals("Аудитория 1‑$number", place.name)
        }
        assertEquals(listOf("eat"), ids("кафе"))
        assertEquals(listOf("city3"), ids("фонтан"))
        assertTrue(ids("фонтан", "1").isEmpty())
        assertTrue(ids("999").isEmpty())
        assertEquals(ids("312"), campus.search("312", "", Demo()).first.map { it.id })
        assertEquals(Problem.Failed, campus.search("312", "", Demo(failure = Failure.Search)).second)
    }

    @Test fun routeAvailabilityDependsOnPlanAndSource() = runBlocking {
        assertEquals(Problem.Invalid, campus.route("А-312", Demo()))
        for (place in campus.places) {
            val id = place.id
            when (place.kind) {
                PlaceKind.City -> assertEquals(Problem.Invalid, campus.route(id, Demo()))
                PlaceKind.Ground -> assertNull(campus.route(id, offline))
                PlaceKind.Room -> {
                    assertEquals("1", place.building)
                    assertEquals(Problem.Offline, campus.route(id, offline))
                    assertEquals(Problem.Failed, campus.route(id, Demo(failure = Failure.Path)))
                    assertNull(campus.route(id, Demo()))
                }
            }
        }
    }
}
