package ru.smartcampus.ui

import ru.smartcampus.domain.*
import java.time.LocalDate

// Older saved routes and the bundled text directions refer to this single classroom.
internal const val LEGACY_ROOM_ID = "1-312"

data class PineState(
    val demo: Demo, val week: WeekState, val prefs: Preferences, val moment: Moment,
    val day: LocalDate, val weekly: Boolean, val temporary: Boolean,
    val places: List<Place>,
) {
    val today get() = demo.now.toLocalDate()
    val schedule get() = week.schedule
    val changes get() = schedule?.changes(today).orEmpty()
    val unread get() = changes.unread(week.seen)
}

interface PineActions {
    fun back()
    fun session()
    fun changes()
    fun schedule(day: LocalDate, week: Boolean = false)
    fun lesson(id: String)
    fun campus(poi: Int = 0)
    fun place(id: String, lessonId: String? = null)
    fun floor(id: String = "none")
    fun search()
    fun arrival(lessonId: String?, id: String = LEGACY_ROOM_ID)
    fun refresh()
    fun retrySave()
    fun markAll()
    fun remember(recent: Recent)
    fun immersive(on: Boolean)
}
