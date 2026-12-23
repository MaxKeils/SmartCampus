package ru.smartcampus.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences as StoredPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.Preferences
import ru.smartcampus.domain.Problem
import ru.smartcampus.domain.Recent
import ru.smartcampus.domain.SessionRepository
import ru.smartcampus.domain.Theme
import ru.smartcampus.domain.validCredentials
import ru.smartcampus.domain.withSelection
import java.io.IOException

private val unreadableKey = booleanPreferencesKey("unreadable")
private val Context.sessionStore by preferencesDataStore(
    name = "campus_session",
    corruptionHandler = ReplaceFileCorruptionHandler { mutablePreferencesOf(unreadableKey to true) },
)
private val signedInKey = booleanPreferencesKey("signed_in")
private val themeKey = stringPreferencesKey("theme")
private val historyKey = stringPreferencesKey("recent")

@Serializable
private data class Entry(val query: String, val filter: String)

class LocalSessionRepository internal constructor(
    private val store: DataStore<StoredPreferences>,
    private val requests: DemoRequests,
) : SessionRepository {
    constructor(context: Context) : this(context.sessionStore, DemoRequests())

    private val state = MutableStateFlow(Preferences())
    override val preferences = state.asStateFlow()
    private val lock = Mutex()

    override suspend fun restore(demo: Demo): Problem? = lock.withLock {
        if (demo.failure == Failure.Read) return Problem.Failed
        try {
            val disk = store.data.first()
            if (disk[unreadableKey] == true) return Problem.Failed
            state.value = Preferences(
                signedIn = disk[signedInKey] == true,
                theme = Theme.entries.find { it.name == disk[themeKey] } ?: Theme.System,
                recent = decodeRecent(disk[historyKey]),
            )
            null
        } catch (_: IOException) {
            Problem.Failed
        } catch (_: ClassCastException) {
            Problem.Failed
        }
    }

    private fun decodeRecent(raw: String?): List<Recent> = try {
        if (raw == null) emptyList()
        else Json.decodeFromString<List<Entry>>(raw).take(4).foldRight(emptyList()) { entry, history ->
            // Older sessions can reference filters or rooms no longer in the catalogue.
            if (Directory.search(entry.query, entry.filter).isEmpty()) history
            else history.withSelection(Recent(entry.query, entry.filter))
        }
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    override suspend fun login(login: String, password: String, demo: Demo): Problem? = lock.withLock {
        requests.request(Failure.Login, demo)?.let { return it }
        if (!validCredentials(login, password)) return Problem.Invalid
        if (demo.failure == Failure.Session) return Problem.Save
        // Once the write starts, publish its result even if the network mode changes.
        withContext(NonCancellable) { persist(state.value.copy(signedIn = true)) }
    }

    override suspend fun logout(demo: Demo): Problem? = lock.withLock {
        requests.request(Failure.Logout, demo)?.let { return it }
        persist(state.value.copy(signedIn = false, recent = emptyList()))
    }

    override suspend fun setTheme(theme: Theme) = lock.withLock {
        persist(state.value.copy(theme = theme), keepInMemory = true)
        Unit
    }

    override suspend fun remember(recent: Recent) = lock.withLock {
        if (recent.query.isBlank() || Directory.search(recent.query, recent.filter).isEmpty()) return@withLock
        val updated = state.value.recent.withSelection(recent)
        persist(state.value.copy(recent = updated), keepInMemory = true)
        Unit
    }

    // Never publish a change of authentication until the store confirms the transaction.
    private suspend fun persist(profile: Preferences, keepInMemory: Boolean = false): Problem? {
        try {
            store.edit { disk ->
                disk.remove(unreadableKey)
                disk[signedInKey] = profile.signedIn
                disk[themeKey] = profile.theme.name
                if (!profile.signedIn || profile.recent.isEmpty()) disk.remove(historyKey)
                else disk[historyKey] = Json.encodeToString(profile.recent.map { Entry(it.query, it.filter) })
            }
        } catch (_: IOException) {
            if (keepInMemory) state.value = profile
            return Problem.Save
        }
        state.value = profile
        return null
    }
}
