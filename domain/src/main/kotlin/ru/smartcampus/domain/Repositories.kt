package ru.smartcampus.domain

import kotlinx.coroutines.flow.StateFlow

interface ScheduleRepository {
    val week: StateFlow<WeekState>
    suspend fun restore()
    suspend fun refresh(demo: Demo)
    suspend fun retrySave(demo: Demo)
    suspend fun markRead(lessons: List<Lesson>)
    suspend fun clearMemory()
    suspend fun seed(sample: Sample?, corrupted: Boolean, demo: Demo)
}

interface SessionRepository {
    val preferences: StateFlow<Preferences>
    suspend fun restore(demo: Demo): Problem?
    suspend fun login(login: String, password: String, demo: Demo): Problem?
    suspend fun logout(demo: Demo): Problem?
    suspend fun setTheme(theme: Theme)
    suspend fun remember(recent: Recent)
}

interface CampusRepository {
    val places: List<Place>
    suspend fun search(query: String, filter: String, demo: Demo): Pair<List<Place>, Problem?>
    suspend fun route(id: String, demo: Demo): Problem?
}
