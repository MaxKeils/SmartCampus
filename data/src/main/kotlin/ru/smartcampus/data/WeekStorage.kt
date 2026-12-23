package ru.smartcampus.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

internal val snapshotKey = stringPreferencesKey("snapshot")
internal val seenKey = stringSetPreferencesKey("seen")
internal val staleKey = booleanPreferencesKey("stale")

// Keep a damaged copy distinct from a valid empty week and a first launch with no data.
internal const val DAMAGED_SNAPSHOT = ""

internal val Context.weekStore by preferencesDataStore(
    name = "campus_week",
    corruptionHandler = ReplaceFileCorruptionHandler { mutablePreferencesOf(snapshotKey to DAMAGED_SNAPSHOT) },
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration<Preferences>(
                context, "smartcampus_demo", setOf("schedule"),
                shouldRunMigration = { !it.contains(snapshotKey) },
                migrate = { old, current -> importSnapshot(current, old.getAll()["schedule"] as? String) },
            ),
        )
    },
)

/** DataStore runs SharedPreferencesMigration cleanup only after its transaction succeeds. */
internal fun importSnapshot(current: Preferences, old: String?): Preferences {
    if (current.contains(snapshotKey)) return current
    val schedule = old?.let { WeekCodec.decode(it, legacy = true) }
    return current.toMutablePreferences().apply {
        this[snapshotKey] = schedule?.let(WeekCodec::encode) ?: DAMAGED_SNAPSHOT
        this[staleKey] = true
    }
}
