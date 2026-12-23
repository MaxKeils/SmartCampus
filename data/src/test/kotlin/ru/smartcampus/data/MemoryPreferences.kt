package ru.smartcampus.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class MemoryPreferences(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    private val lock = Mutex()
    override val data = MutableStateFlow(initial)
    var writable = true
    var afterCommit: suspend () -> Unit = {}

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = lock.withLock {
        if (!writable) throw IOException("Disk full")
        transform(data.value).also {
            data.value = it
            afterCommit()
        }
    }
}

internal val immediate = DemoRequests { }
